package app.golos.assistant

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.golos.assistant.AppBindingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Observable service state, read by the UI without extra dependencies. */
object OrionBackgroundState {
    @Volatile
    var isRunning: Boolean = false
        private set

    fun mark(running: Boolean) {
        isRunning = running
    }
}

/**
 * Foreground microphone service: stands by for «эй, Орион», captures one command
 * utterance afterwards and executes it without any button press.
 *
 * The microphone stays open only while this service runs, and the system shows the
 * mic indicator plus this notification. Android 14+ may suspend microphone access
 * while the app is fully backgrounded; that limitation belongs to the platform.
 */
class WakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var speechOutput: SpeechOutput? = null

    @Volatile
    private var shouldListen = false

    @Volatile
    private var captureMode = false

    @Volatile
    private var executing = false

    private var backoffMillis = 1_000L
    private var captureTimeoutTask: Runnable? = null
    private var nextUtteranceTask: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        OrionBackgroundState.mark(true)
        createNotificationChannel()
        speechOutput = SpeechOutput(this)
        OrionRuntime.refreshSession(this)
        OrionRuntime.startServer(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_LISTENING) {
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        if (!hasMicrophonePermission()) {
            speechOutput?.speak("Нужен доступ к микрофону")
            stopSelf()
            return START_NOT_STICKY
        }
        shouldListen = true
        backoffMillis = 1_000L
        beginUtterance()
        return START_STICKY
    }

    override fun onDestroy() {
        shouldListen = false
        OrionBackgroundState.mark(false)
        cancelScheduled()
        cancelCaptureTimeout()
        destroyRecognizer()
        speechOutput?.shutdown()
        speechOutput = null
        super.onDestroy()
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            backoffMillis = 1_000L
        }

        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            if (!shouldListen || captureMode || executing) return
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
            val detected = WakeWordDetector.detect(text) ?: return
            if (detected.command != null) {
                executing = true
                stopRecognizer()
                executeCommand(detected.command)
            } else {
                captureMode = true
                armCaptureTimeout()
                speechOutput?.speak("Слушаю")
            }
        }

        override fun onResults(results: Bundle?) {
            if (!shouldListen) return
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()?.trim().orEmpty()

            if (captureMode) {
                captureMode = false
                cancelCaptureTimeout()
                if (executing) return
                if (text.isNotBlank()) {
                    executing = true
                    stopRecognizer()
                    executeCommand(text)
                } else {
                    speechOutput?.speak("Не услышал команду")
                    scheduleNextUtterance(500)
                }
                return
            }

            val detected = WakeWordDetector.detect(text)
            when {
                detected?.command != null -> {
                    executing = true
                    stopRecognizer()
                    executeCommand(detected.command)
                }
                detected != null -> {
                    captureMode = true
                    armCaptureTimeout()
                    speechOutput?.speak("Слушаю")
                    scheduleNextUtterance(600)
                }
                else -> scheduleNextUtterance(300)
            }
        }

        override fun onError(error: Int) {
            if (!shouldListen) return
            val delay = when (error) {
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                SpeechRecognizer.ERROR_SERVER,
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                SpeechRecognizer.ERROR_AUDIO -> backoffMillis
                else -> 600L
            }
            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                backoffMillis = (backoffMillis * 2).coerceAtMost(15_000L)
            }
            scheduleNextUtterance(delay)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun beginUtterance() {
        if (!shouldListen || executing) return
        destroyRecognizer()
        val instance = try {
            SpeechRecognizer.createSpeechRecognizer(this)
        } catch (_: Exception) {
            scheduleNextUtterance(backoffMillis)
            return
        }
        recognizer = instance
        instance.setRecognitionListener(listener)
        try {
            instance.startListening(orchestrationIntent())
        } catch (_: Exception) {
            scheduleNextUtterance(1_000L)
        }
    }

    private fun executeCommand(phrase: String) {
        cancelCaptureTimeout()
        CoroutineScope(Dispatchers.IO).launch {
            val response = resolveResponse(this@WakeWordService, phrase)
            withContext(Dispatchers.Main) {
                speechOutput?.speak(response)
                val resumeDelay = (1_000L + response.length * 55L).coerceAtMost(6_000L)
                executing = false
                scheduleNextUtterance(resumeDelay)
            }
        }
    }

    private fun resolveResponse(context: Context, phrase: String): String {
        val userId = OrionRuntime.userId(context)
        if (userId != null) {
            val commandId = OrionRuntime.database(context).findMatchedCommandId(userId, phrase)
            if (commandId != null) {
                val bound = AppBindingsStore(context).forCommand(commandId)
                if (bound != null) {
                    return when (val outcome = DeviceActions.launchApp(context, bound)) {
                        is DeviceActions.Outcome.Done -> outcome.response
                        is DeviceActions.Outcome.Failed -> outcome.response
                        else -> "Открой Орион, чтобы продолжить."
                    }
                }
            }
        }
        return when (val outcome = DeviceActions.execute(context, phrase, allowPermissionRequest = false)) {
            is DeviceActions.Outcome.Done -> outcome.response
            is DeviceActions.Outcome.Failed -> outcome.response
            is DeviceActions.Outcome.NeedPermissions ->
                "Нужно разрешение Android. Откройте Орион, разрешите доступ и повторите."
            null -> {
                val userId = OrionRuntime.userId(context)
                if (userId == null) {
                    "Сначала войдите в Орион."
                } else {
                    try {
                        OrionRuntime.database(context).respondJson(userId, phrase)
                            .optString("response")
                            .ifBlank { "Готово." }
                    } catch (_: Exception) {
                        "Команда не выполнена."
                    }
                }
            }
        }
    }

    private fun scheduleNextUtterance(delayMillis: Long) {
        if (!shouldListen) return
        cancelScheduled()
        val task = Runnable { beginUtterance() }
        nextUtteranceTask = task
        mainHandler.postDelayed(task, delayMillis)
    }

    private fun cancelScheduled() {
        nextUtteranceTask?.let(mainHandler::removeCallbacks)
        nextUtteranceTask = null
    }

    private fun armCaptureTimeout() {
        cancelCaptureTimeout()
        val task = Runnable {
            if (!shouldListen || !captureMode) return@Runnable
            captureMode = false
            speechOutput?.speak("Не услышал команду")
            stopRecognizer()
            scheduleNextUtterance(500)
        }
        captureTimeoutTask = task
        mainHandler.postDelayed(task, CAPTURE_TIMEOUT_MILLIS)
    }

    private fun cancelCaptureTimeout() {
        captureTimeoutTask?.let(mainHandler::removeCallbacks)
        captureTimeoutTask = null
    }

    private fun stopRecognizer() {
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
        }
    }

    private fun destroyRecognizer() {
        val previous = recognizer
        recognizer = null
        try {
            previous?.cancel()
        } catch (_: Exception) {
        }
        try {
            previous?.destroy()
        } catch (_: Exception) {
        }
    }

    private fun orchestrationIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    }

    private fun startInForeground() {
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            shouldListen = false
            stopSelf()
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(CHANNEL_ID, "Орион в фоне", NotificationManager.IMPORTANCE_LOW)
        channel.description = "Отклик на «$DISPLAY_PHRASE»"
        channel.setShowBadge(false)
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, WakeWordService::class.java).setAction(ACTION_STOP_LISTENING),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Орион слушает")
            .setContentText("Скажите «$DISPLAY_PHRASE» и команду. Нажмите, чтобы открыть приложение.")
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setContentIntent(openApp)
            .addAction(0, "Остановить", stop)
            .build()
    }

    private fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val CHANNEL_ID = "orion_background_listening"
        const val NOTIFICATION_ID = 4212
        const val ACTION_STOP_LISTENING = "app.orion.assistant.ACTION_STOP_LISTENING"
        const val DISPLAY_PHRASE = "эй, Орион"
        const val CAPTURE_TIMEOUT_MILLIS = 9_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeWordService::class.java))
        }
    }
}
