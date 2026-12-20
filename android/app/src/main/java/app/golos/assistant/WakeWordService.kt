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
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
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

    /** True when the quiet streaming path is active (no recognition sessions while idle). */
    @Volatile
    var streamingStandby: Boolean = false

    fun mark(running: Boolean) {
        isRunning = running
    }
}

/**
 * Foreground microphone service: stands by for «эй, Орион» and executes the
 * following command without any button press.
 *
 * Quiet standby (Android 13+): the service owns the microphone through
 * [MicAudioSource] and only runs voice-activity detection. No SpeechRecognizer
 * session is open while idle, so the recognition service never starts a session
 * and never plays the audio cue that was heard as beeping. A recognition session
 * is opened only once the user actually starts speaking, and the pre-speech audio
 * (including the wake word) is streamed in from a ring buffer.
 *
 * Legacy standby (Android < 13 or a recognizer that rejects caller audio): the
 * paced loop from 3.4.0, where the system cue is unavoidable.
 */
class WakeWordService : Service() {

    private enum class Phase { IDLE, STANDBY, CAPTURING, EXECUTING }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var speechOutput: SpeechOutput? = null
    private var feedback: FeedbackPreferences? = null
    private val pacing = WakeWordPacing()

    @Volatile
    private var shouldListen = false

    @Volatile
    private var phase = Phase.STANDBY

    @Volatile
    private var streamingSession = false

    @Volatile
    private var quietModeSupported = false

    @Volatile
    private var quietSessionFailures = 0

    private var micSource: MicAudioSource? = null
    private var resumeTask: Runnable? = null
    private var captureTimeoutTask: Runnable? = null
    private var notificationReady = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        OrionBackgroundState.mark(true)

        createNotificationChannel()
        if (!startInForeground()) {
            OrionBackgroundState.mark(false)
            stopSelf()
            return
        }
        try {
            speechOutput = SpeechOutput(this)
        } catch (_: Exception) {
            speechOutput = null
        }

        quietModeSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        OrionBackgroundState.streamingStandby = quietModeSupported

        mainHandler.post { initializeRuntime() }
    }

    private fun initializeRuntime() {
        try {
            feedback = FeedbackPreferences(this)
            OrionRuntime.refreshSession(this)
            OrionRuntime.startServer(this)
        } catch (_: Exception) {
        }
        if (shouldListen && quietModeSupported) startMicStandby()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_LISTENING) {
            shouldListen = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (!notificationReady) {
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
        if (quietModeSupported) startMicStandby()
        return START_STICKY
    }

    override fun onDestroy() {
        shouldListen = false
        OrionBackgroundState.mark(false)
        OrionBackgroundState.streamingStandby = false
        cancelResume()
        cancelCaptureTimeout()
        destroyRecognizer()
        try {
            micSource?.stop()
        } catch (_: Exception) {
        }
        micSource = null
        try {
            speechOutput?.shutdown()
        } catch (_: Exception) {
        }
        speechOutput = null
        super.onDestroy()
    }

    // ---------- Quiet standby: VAD + caller-fed recognition session ----------

    private val micListener = object : MicAudioSource.Listener {
        override fun onSpeechStart(readEnd: ParcelFileDescriptor) {
            openStreamingSession(readEnd)
        }

        override fun onSpeechEnd() {
            // The pipe is closed by the source; the recognizer delivers results.
            cancelCaptureTimeout()
            armCaptureTimeout(CAPTURE_FINALIZE_MILLIS)
        }
    }

    private fun startMicStandby() {
        if (micSource == null) {
            micSource = MicAudioSource(this)
        }
        micSource?.start(micListener)
    }

    private fun openStreamingSession(readEnd: ParcelFileDescriptor) {
        if (!shouldListen || OrionBackgroundState.foregroundMicActive) {
            try {
                readEnd.close()
            } catch (_: Exception) {
            }
            return
        }
        destroyRecognizer()
        phase = Phase.CAPTURING

        val instance = try {
            SpeechRecognizer.createSpeechRecognizer(this)
        } catch (_: Exception) {
            enterLegacyMode()
            try {
                readEnd.close()
            } catch (_: Exception) {
            }
            return
        }
        recognizer = instance
        instance.setRecognitionListener(streamingListener)

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readEnd)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, AudioFormatSpec.SAMPLE_RATE)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, AudioFormatSpec.CHANNELS)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        }
        try {
            instance.startListening(intent)
            armCaptureTimeout(CAPTURE_FINALIZE_MILLIS)
        } catch (_: Exception) {
            destroyRecognizer()
            enterLegacyMode()
            try {
                readEnd.close()
            } catch (_: Exception) {
            }
        }
    }

    private val streamingListener = object : RecognitionListener {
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
            }
            // A wake word plus command heard mid-stream lets us stop capturing early.
            if (detected?.command != null && phase == Phase.CAPTURING) {
                micSource?.endUtterance()
            }
        }

        override fun onResults(results: Bundle?) {
            if (!shouldListen) return
            quietSessionFailures = 0
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()?.trim().orEmpty()
            phase = Phase.STANDBY
            when {
                pacing.isEcho(text) -> Unit
                text.isNotBlank() -> executeCommand(text)
                else -> Unit
            }
        }

        override fun onError(error: Int) {
            if (!shouldListen) return
            // A recognizer that ignores caller audio ends the session on its own
            // (one-shot behaviour) or reports a client error; fall back to the
            // legacy paced loop, where the system cue is unavoidable.
            if (error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ||
                error == SpeechRecognizer.ERROR_AUDIO
            ) {
                enterLegacyMode()
                return
            }
            quietSessionFailures += 1
            if (quietSessionFailures >= QUIET_MODE_FAILURE_LIMIT) enterLegacyMode()
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun enterLegacyMode() {
        if (!quietModeSupported) return
        quietModeSupported = false
        OrionBackgroundState.streamingStandby = false
        destroyRecognizer()
        try {
            micSource?.stop()
        } catch (_: Exception) {
        }
        phase = Phase.STANDBY
        if (shouldListen) beginLegacyUtterance()
    }

    // ---------- Legacy standby: paced recognition loop ----------

    private val legacyListener = object : RecognitionListener {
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
            if (detected.command != null) executeCommand(detected.command) else {
                phase = Phase.CAPTURING
                armCaptureTimeout(CAPTURE_TIMEOUT_MILLIS)
                announce("Слушаю")
            }
        }

        override fun onResults(results: Bundle?) {
            if (!shouldListen) return
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()?.trim().orEmpty()
            if (phase == Phase.CAPTURING) {
                phase = Phase.STANDBY
                cancelCaptureTimeout()
                when {
                    pacing.isEcho(text) -> scheduleLegacyResume(STANDBY_SETTLE_DELAY)
                    text.isNotBlank() -> executeCommand(text)
                    else -> {
                        announce("Не услышал команду")
                        scheduleLegacyResume(STANDBY_SETTLE_DELAY)
                    }
                }
                return
            }
            if (pacing.isEcho(text)) return scheduleLegacyResume(STANDBY_SETTLE_DELAY)

            val detected = try {
                WakeWordDetector.detect(text)
            } catch (_: Exception) {
                null
            }
            when {
                detected?.command != null -> executeCommand(detected.command)
                detected != null -> {
                    phase = Phase.CAPTURING
                    armCaptureTimeout(CAPTURE_TIMEOUT_MILLIS)
                    announce("Слушаю")
                }
                else -> scheduleLegacyResume(STANDBY_IDLE_DELAY)
            }
        }

        override fun onError(error: Int) {
            if (!shouldListen) return
            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
                destroyRecognizer()
            }
            scheduleLegacyResume(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) BUSY_DELAY else ERROR_DELAY)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun beginLegacyUtterance() {
        if (!shouldListen || phase == Phase.EXECUTING) return
        if (OrionBackgroundState.foregroundMicActive) {
            scheduleLegacyResume(YIELD_DELAY)
            return
        }
        if (pacing.circuitOpen()) {
            scheduleLegacyResume(pacing.circuitRemaining())
            return
        }
        val instance = ensureRecognizer() ?: run {
            scheduleLegacyResume(BUSY_DELAY)
            return@run null
        } ?: return
        phase = Phase.STANDBY
        try {
            instance.startListening(legacyIntent())
        } catch (_: Exception) {
            destroyRecognizer()
            scheduleLegacyResume(BUSY_DELAY)
        }
    }

    private fun scheduleLegacyResume(delay: Long) {
        if (!shouldListen) return
        cancelResume()
        val task = Runnable { beginLegacyUtterance() }
        resumeTask = task
        mainHandler.postDelayed(task, pacing.registerRestart(delay))
    }

    // ---------- Command execution ----------

    private fun executeCommand(phrase: String) {
        cancelCaptureTimeout()
        phase = Phase.EXECUTING
        stopRecognizer()
        CoroutineScope(Dispatchers.IO).launch {
            val response = try {
                resolveResponse(this@WakeWordService, phrase)
            } catch (_: Exception) {
                "Команда не выполнена."
            }
            withContext(Dispatchers.Main) {
                announce(response)
                phase = Phase.STANDBY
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
        } else if (quietModeSupported) {
            startMicStandby()
        } else {
            scheduleLegacyResume(POST_SPEECH_SETTLE)
        }
    }

    // ---------- Scheduling and recognizer helpers ----------

    private fun armCaptureTimeout(millis: Long) {
        cancelCaptureTimeout()
        val task = Runnable {
            if (!shouldListen) return@Runnable
            when (phase) {
                Phase.CAPTURING -> {
                    phase = Phase.STANDBY
                    announce("Не услышал команду")
                    if (quietModeSupported) startMicStandby() else scheduleLegacyResume(STANDBY_SETTLE_DELAY)
                }
                else -> Unit
            }
        }
        captureTimeoutTask = task
        mainHandler.postDelayed(task, millis)
    }

    private fun cancelCaptureTimeout() {
        captureTimeoutTask?.let(mainHandler::removeCallbacks)
        captureTimeoutTask = null
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        recognizer?.let { return it }
        val instance = try {
            SpeechRecognizer.createSpeechRecognizer(this)
        } catch (_: Exception) {
            return null
        }
        recognizer = instance
        instance.setRecognitionListener(legacyListener)
        return instance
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

    private fun cancelResume() {
        resumeTask?.let(mainHandler::removeCallbacks)
        resumeTask = null
    }

    private fun legacyIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    }

    // ---------- Foreground notification ----------

    private fun startInForeground(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceCompat.startForeground(
                    this, NOTIFICATION_ID, buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NOTIFICATION_ID, buildNotification())
            }
            notificationReady = true
            true
        } catch (_: Exception) {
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

        /** Streamed sessions finalize after the source closes; keep a generous cap. */
        const val CAPTURE_FINALIZE_MILLIS = 20_000L
        const val CAPTURE_TIMEOUT_MILLIS = 9_000L
        const val QUIET_MODE_FAILURE_LIMIT = 2

        const val STANDBY_IDLE_DELAY = 3_600L
        const val STANDBY_SETTLE_DELAY = 3_200L
        const val POST_SPEECH_SETTLE = 900L
        const val YIELD_DELAY = 1_200L
        const val BUSY_DELAY = 2_000L
        const val ERROR_DELAY = 1_400L

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java))
            } catch (_: Exception) {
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
