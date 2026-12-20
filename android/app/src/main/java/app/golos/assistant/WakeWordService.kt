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

    /** True while the app screen uses the microphone; the service yields. */
    @Volatile
    var foregroundMicActive: Boolean = false

    fun mark(running: Boolean) {
        isRunning = running
    }
}

/**
 * Foreground microphone service: stands by for «эй, Орион» and executes the
 * following command without any button press.
 *
 * Startup order matters. `startForeground()` must run before any heavy work,
 * otherwise Android kills the process with
 * `ForegroundServiceDidNotStartInTimeException` — that was the crash on toggle
 * and on app start. Heavy initialisation (database, HTTP server, TTS) is
 * deferred until the service is already in the foreground.
 *
 * Feedback-loop protections from 3.2.0 are unchanged: paced restarts with a
 * circuit breaker, echo suppression, microphone released while TTS talks, and
 * yielding the microphone to the app screen.
 */
class WakeWordService : Service() {

    private enum class Phase { IDLE, STANDBY, CAPTURING, SPEAKING, EXECUTING, SUSPENDED }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var speechOutput: SpeechOutput? = null
    private val pacing = WakeWordPacing()

    private var feedback: FeedbackPreferences? = null

    @Volatile
    private var shouldListen = false

    @Volatile
    private var phase = Phase.IDLE

    @Volatile
    private var runtimeReady = false

    private var resumeTask: Runnable? = null
    private var captureTimeoutTask: Runnable? = null
    private var notificationReady = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        OrionBackgroundState.mark(true)

        // Foreground first. Everything else happens afterwards.
        createNotificationChannel()
        if (!startInForeground()) {
            // startForeground failed (usually a notification problem). Bail out
            // without crashing the process.
            OrionBackgroundState.mark(false)
            stopSelf()
            return
        }

        try {
            speechOutput = SpeechOutput(this)
        } catch (error: Exception) {
            speechOutput = null
        }

        // Heavy work runs after we are already foreground.
        mainHandler.post { initializeRuntime() }
    }

    private fun initializeRuntime() {
        try {
            feedback = FeedbackPreferences(this)
            OrionRuntime.refreshSession(this)
            OrionRuntime.startServer(this)
            runtimeReady = true
            if (shouldListen) enterStandby(STANDBY_START_DELAY)
        } catch (error: Exception) {
            runtimeReady = false
            shouldListen = false
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_LISTENING) {
            shouldListen = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (!notificationReady) {
            // onCreate is still finishing; retry shortly instead of racing it.
            mainHandler.postDelayed({ onStartCommand(intent, flags, startId) }, 120)
            return START_STICKY
        }
        if (!hasMicrophonePermission()) {
            shouldListen = false
            stopSelf()
            return START_NOT_STICKY
        }
        shouldListen = true
        phase = Phase.STANDBY
        if (runtimeReady) enterStandby(STANDBY_START_DELAY)
        return START_STICKY
    }

    override fun onDestroy() {
        shouldListen = false
        OrionBackgroundState.mark(false)
        cancelResume()
        cancelCaptureTimeout()
        destroyRecognizer()
        try {
            speechOutput?.shutdown()
        } catch (_: Exception) {
        }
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
            if (pacing.isEcho(text)) return

            val detected = try {
                WakeWordDetector.detect(text)
            } catch (_: Exception) {
                null
            } ?: return
            if (phase == Phase.CAPTURING) return

            if (detected.command != null) {
                executeCommand(detected.command)
            } else {
                phase = Phase.CAPTURING
                armCaptureTimeout()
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

            val detected = try {
                WakeWordDetector.detect(text)
            } catch (_: Exception) {
                null
            }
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
            enterStandby(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) BUSY_DELAY else ERROR_DELAY)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun beginUtterance() {
        if (!shouldListen || phase == Phase.EXECUTING || phase == Phase.SPEAKING) return
        if (OrionBackgroundState.foregroundMicActive) {
            scheduleResume(YIELD_DELAY)
            return
        }
        if (pacing.circuitOpen()) {
            scheduleResume(pacing.circuitRemaining())
            return
        }

        phase = Phase.STANDBY
        val instance = ensureRecognizer()
        if (instance == null) {
            enterStandby(BUSY_DELAY)
            return
        }
        try {
            instance.startListening(orchestrationIntent())
        } catch (_: Exception) {
            destroyRecognizer()
            enterStandby(BUSY_DELAY)
        }
    }

    // ---------- Command execution ----------

    private fun executeCommand(phrase: String) {
        cancelCaptureTimeout()
        phase = Phase.EXECUTING
        stopRecognizer()
        CoroutineScope(Dispatchers.IO).launch {
            val response = try {
                resolveResponse(this@WakeWordService, phrase)
            } catch (error: Exception) {
                "Команда не выполнена."
            }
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

    // ---------- Speaking ----------

    /**
     * Speaks the text when voice confirmation is enabled and resumes listening
     * only afterwards. The microphone is never active during speech.
     */
    private fun announce(text: String, thenStop: Boolean = false) {
        cancelResume()
        stopRecognizer()

        val voiceEnabled = try {
            feedback?.voiceConfirmationEnabled() ?: false
        } catch (_: Exception) {
            false
        }

        if (!voiceEnabled || text.isBlank()) {
            pacing.clearSpoken()
            finishAnnouncement(thenStop)
            return
        }

        pacing.recordSpoken(text)
        phase = Phase.SPEAKING
        val engine = speechOutput
        if (engine == null) {
            pacing.clearSpoken()
            finishAnnouncement(thenStop)
            return
        }
        engine.speak(text) {
            if (!shouldListen) return@speak
            pacing.clearSpoken()
            finishAnnouncement(thenStop)
        }
    }

    private fun finishAnnouncement(thenStop: Boolean) {
        if (thenStop) {
            shouldListen = false
            stopSelf()
        } else {
            scheduleResume(POST_SPEECH_SETTLE)
        }
    }

    // ---------- Scheduling ----------

    private fun enterStandby(baseDelay: Long) {
        if (!shouldListen) return
        phase = Phase.STANDBY
        val delay = pacing.registerRestart(baseDelay)
        // No notification update here: re-posting an ongoing notification on every
        // cycle makes many devices play the notification sound each time, which was
        // heard as constant beeping. The notification is posted once, unchanged.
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

    /**
     * Reuses one recognizer across utterances. Destroying and re-creating it on
     * every cycle made the system play its start cue far more often; the platform
     * allows startListening again once onResults/onError arrived.
     */
    private fun ensureRecognizer(): SpeechRecognizer? {
        recognizer?.let { return it }
        val instance = try {
            SpeechRecognizer.createSpeechRecognizer(this)
        } catch (_: Exception) {
            return null
        }
        recognizer = instance
        instance.setRecognitionListener(listener)
        return instance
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

    private fun startInForeground(): Boolean {
        return try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceCompat.startForeground(
                    this, NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            notificationReady = true
            true
        } catch (error: Exception) {
            notificationReady = false
            ServiceCrashGuard(this).recordCrash()
            false
        }
    }

    private fun createNotificationChannel() {
        try {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(CHANNEL_ID, "Орион в фоне", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Отклик на «$DISPLAY_PHRASE»"
            channel.setShowBadge(false)
            manager.createNotificationChannel(channel)
        } catch (_: Exception) {
        }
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
        // Static text on purpose: changing it would require re-posting the
        // notification, which plays a sound on many devices.
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_orion)
            .setContentTitle("Орион слушает")
            .setContentText("Скажите «$DISPLAY_PHRASE» и команду")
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
        // Downtime between recognition sessions. Longer pauses mean fewer system
        // start cues; a 3-4 s duty cycle keeps the wake word usable and quiet.
        const val STANDBY_START_DELAY = 1_800L
        const val STANDBY_IDLE_DELAY = 3_600L
        const val STANDBY_SETTLE_DELAY = 3_200L
        const val POST_SPEECH_SETTLE = 900L
        const val YIELD_DELAY = 1_200L
        const val BUSY_DELAY = 2_000L
        const val ERROR_DELAY = 1_400L

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java))
            } catch (error: Exception) {
                // startForegroundService from the background is rejected on
                // Android 12+; the feature simply stays off until the app is open.
                ServiceCrashGuard(context).recordCrash()
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, WakeWordService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
