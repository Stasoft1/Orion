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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Observable service state, read by the UI without extra dependencies. */
object OrionBackgroundState {
    @Volatile
    var isRunning: Boolean = false
        private set

    /** True while the app's own screen is using the microphone; the service yields. */
    @Volatile
    var foregroundMicActive: Boolean = false

    /** Standby restarts inside the current window, surfaced in the notification. */
    @Volatile
    var restartsPerWindow: Int = 0
        private set

    fun mark(running: Boolean) {
        isRunning = running
    }

    fun reportRestarts(count: Int) {
        restartsPerWindow = count
    }
}

/**
 * Foreground microphone service: stands by for «эй, Орион», captures one command
 * utterance afterwards and executes it without any button press.
 *
 * Ordering rules that prevent the microphone feedback loop:
 *  - the recognizer is destroyed before the assistant starts speaking;
 *  - listening resumes only after TTS finished plus a settle delay;
 *  - recognized text matching the assistant's own speech is discarded;
 *  - restarts are paced, with a circuit breaker on runaway error loops.
 */
class WakeWordService : Service() {

    private enum class Phase { IDLE, STANDBY, CAPTURING, SPEAKING, EXECUTING, SUSPENDED }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var speechOutput: SpeechOutput? = null
    private val pacing = WakeWordPacing()
    private var feedback = FeedbackPreferences(this)

    @Volatile
    private var shouldListen = false

    @Volatile
    private var phase = Phase.IDLE

    private var resumeTask: Runnable? = null
    private var captureTimeoutTask: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        OrionBackgroundState.mark(true)
        createNotificationChannel()
        feedback = FeedbackPreferences(this)
        speechOutput = SpeechOutput(this)
        OrionRuntime.refreshSession(this)
        OrionRuntime.startServer(this)
        updateNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_LISTENING) {
            shouldListen = false
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        if (!hasMicrophonePermission()) {
            announce("Нужен доступ к микрофону", thenStop = true)
            return START_NOT_STICKY
        }
        shouldListen = true
        enterStandby(STANDBY_START_DELAY)
        return START_STICKY
    }

    override fun onDestroy() {
        shouldListen = false
        OrionBackgroundState.mark(false)
        OrionBackgroundState.reportRestarts(0)
        cancelResume()
        cancelCaptureTimeout()
        destroyRecognizer()
        speechOutput?.shutdown()
        speechOutput = null
        super.onDestroy()
    }

    // ---------- Recognition loop ----------

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            if (!shouldListen) return
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull() ?: return

            // The assistant's own voice must never count as a wake word.
            if (pacing.isEcho(text)) return

            val detected = WakeWordDetector.detect(text) ?: return
            if (phase == Phase.CAPTURING) return

            if (detected.command != null) {
                executeCommand(detected.command)
            } else {
                phase = Phase.CAPTURING
                armCaptureTimeout()
                // Silent by default: speaking here re-enters the microphone.
                announce("Слушаю")
            }
        }

        override fun onResults(results: Bundle?) {
            if (!shouldListen) return
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()?.trim().orEmpty()

            if (phase == Phase.CAPTURING) {
                phase = Phase.IDLE
                cancelCaptureTimeout()
                when {
                    pacing.isEcho(text) -> enterStandby(STANDBY_SETTLE_DELAY)
                    text.isNotBlank() -> executeCommand(text)
                    else -> {
                        announce("Не услышал команду")
                        enterStandby(STANDBY_SETTLE_DELAY)
                    }
                }
                return
            }

            if (pacing.isEcho(text)) {
                enterStandby(STANDBY_SETTLE_DELAY)
                return
            }

            val detected = WakeWordDetector.detect(text)
            when {
                detected?.command != null -> executeCommand(detected.command)
                detected != null -> {
                    phase = Phase.CAPTURING
                    armCaptureTimeout()
                    announce("Слушаю")
                }
                else -> enterStandby(STANDBY_IDLE_DELAY)
            }
        }

        override fun onError(error: Int) {
            if (!shouldListen) return
            val base = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) BUSY_DELAY else ERROR_DELAY
            enterStandby(base)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun beginUtterance() {
        if (!shouldListen) return
        if (OrionBackgroundState.foregroundMicActive) {
            // The app screen owns the microphone; try again shortly instead of
            // fighting over it (that contention also produced rapid beeps).
            scheduleResume(YIELD_DELAY)
            return
        }
        if (pacing.circuitOpen()) {
            scheduleResume(pacing.circuitRemaining())
            return
        }

        destroyRecognizer()
        phase = Phase.STANDBY

        val instance = try {
            SpeechRecognizer.createSpeechRecognizer(this)
        } catch (_: Exception) {
            enterStandby(BUSY_DELAY)
            return
        }
        recognizer = instance
        instance.setRecognitionListener(listener)
        try {
            instance.startListening(orchestrationIntent())
        } catch (_: Exception) {
            enterStandby(BUSY_DELAY)
        }
    }

    // ---------- Command execution ----------

    private fun executeCommand(phrase: String) {
        cancelCaptureTimeout()
        phase = Phase.EXECUTING
        stopRecognizer()
        CoroutineScope(Dispatchers.IO).launch {
            val response = resolveResponse(this@WakeWordService, phrase)
            withContext(Dispatchers.Main) {
                phase = Phase.SPEAKING
                announce(response)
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
                val currentId = OrionRuntime.userId(context)
                if (currentId == null) {
                    "Сначала войдите в Орион."
                } else {
                    try {
                        OrionRuntime.database(context).respondJson(currentId, phrase)
                            .optString("response")
                            .ifBlank { "Готово." }
                    } catch (_: Exception) {
                        "Команда не выполнена."
                    }
                }
            }
        }
    }

    // ---------- Speaking and resuming ----------

    /**
     * Speaks the text (if voice confirmation is on) and resumes listening only
     * after the engine stopped. The microphone is never active during speech,
     * which is what previously caused the assistant to hear itself.
     */
    private fun announce(text: String, thenStop: Boolean = false) {
        cancelResume()
        stopRecognizer()

        if (!feedback.voiceConfirmationEnabled() || text.isBlank()) {
            pacing.clearSpoken()
            if (thenStop) {
                stopSelf()
            } else {
                scheduleResume(POST_SPEECH_SETTLE)
            }
            return
        }

        pacing.recordSpoken(text)
        phase = Phase.SPEAKING
        val engine = speechOutput ?: run {
            pacing.clearSpoken()
            if (thenStop) stopSelf() else scheduleResume(POST_SPEECH_SETTLE)
            return
        }

        engine.speak(text) {
            if (!shouldListen) return@speak
            pacing.clearSpoken()
            if (thenStop) {
                stopSelf()
            } else {
                scheduleResume(POST_SPEECH_SETTLE)
            }
        }
    }

    // ---------- Scheduling ----------

    private fun enterStandby(baseDelay: Long) {
        if (!shouldListen) return
        phase = Phase.STANDBY
        val delay = pacing.registerRestart(baseDelay)
        OrionBackgroundState.reportRestarts(if (pacing.circuitOpen()) WakeWordPacing.MAX_RESTARTS_PER_WINDOW else -1)
        updateNotification()
        scheduleResume(delay)
    }

    private fun scheduleResume(delayMillis: Long) {
        cancelResume()
        val task = Runnable { beginUtterance() }
        resumeTask = task
        mainHandler.postDelayed(task, delayMillis)
    }

    private fun cancelResume() {
        resumeTask?.let(mainHandler::removeCallbacks)
        resumeTask = null
    }

    private fun armCaptureTimeout() {
        cancelCaptureTimeout()
        val task = Runnable {
            if (!shouldListen || phase != Phase.CAPTURING) return@Runnable
            phase = Phase.IDLE
            announce("Не услышал команду")
            enterStandby(STANDBY_SETTLE_DELAY)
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

    // ---------- Foreground notification ----------

    private fun startInForeground() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceCompat.startForeground(
                    this, NOTIFICATION_ID, buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NOTIFICATION_ID, buildNotification())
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

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification())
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
        val status = when {
            pacing.circuitOpen() -> "Пауза ${pacing.circuitRemaining() / 1000} с (много перезапусков)"
            OrionBackgroundState.foregroundMicActive -> "Микрофон занят экраном"
            else -> "Скажите «$DISPLAY_PHRASE» и команду"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Орион слушает")
            .setContentText(status)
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

        // Pacing tuned so the recognizer's own audio cue is rare and the loop
        // can never run away, even if the recognition service misbehaves.
        const val STANDBY_START_DELAY = 800L
        const val STANDBY_IDLE_DELAY = 1_500L
        const val STANDBY_SETTLE_DELAY = 1_400L
        const val POST_SPEECH_SETTLE = 900L
        const val YIELD_DELAY = 1_200L
        const val BUSY_DELAY = 2_000L
        const val ERROR_DELAY = 1_400L

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeWordService::class.java))
        }
    }
}
