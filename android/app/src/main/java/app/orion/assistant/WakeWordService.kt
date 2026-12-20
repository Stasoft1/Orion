package app.orion.assistant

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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.orion.assistant.MainActivity
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Явно включаемый foreground microphone service. Слушает системным SpeechRecognizer,
 * чтобы экран приложения можно было свернуть/погасить. Уведомление остаётся видимым,
 * а остановить сервис можно из приложения или прямо из notification.
 *
 * SpeechRecognizer может передавать аудио системному recognition provider. Запрашиваем
 * prefer-offline, но окончательное поведение зависит от установленного на телефоне сервиса.
 */
class WakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val isActive = AtomicBoolean(false)
    private var recognizer: SpeechRecognizer? = null
    private var notificationManager: NotificationManager? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var awaitingCommandUntil = 0L
    private var retryDelayMs = INITIAL_RETRY_MS
    private var explicitlyStopped = false

    private val returnToWakeWord = Runnable {
        if (isActive.get() && System.currentTimeMillis() >= awaitingCommandUntil) {
            awaitingCommandUntil = 0L
            updateNotification("Слушаю «Эй, Орион»")
        }
    }

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                explicitlyStopped = true
                AssistantSettings(applicationContext).updateWakeWordEnabled(false)
                stopListening()
                stopSelf(startId)
                return START_NOT_STICKY
            }
            ACTION_START, null -> startListeningService()
            else -> startListeningService()
        }
        return START_STICKY
    }

    private fun startListeningService() {
        if (isActive.get()) {
            AssistantSettings(applicationContext).updateWakeWordEnabled(true)
            updateNotification(if (awaitingCommandUntil > System.currentTimeMillis()) "Орион ждёт команду…" else "Слушаю «Эй, Орион»")
            return
        }

        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            stopWithError("Нет разрешения на микрофон. Включите режим заново в настройках Ориона.")
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && !hasPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            stopWithError("Разрешите уведомления, чтобы видеть индикатор работающего микрофона.")
            return
        }

        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification("Слушаю «Эй, Орион»"),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    0
                },
            )
        } catch (exception: Exception) {
            stopWithError("Android не разрешил фоновый микрофон: ${exception.message ?: "проверьте разрешения"}")
            return
        }

        isActive.set(true)
        isRunning = true
        explicitlyStopped = false
        AssistantSettings(applicationContext).updateWakeWordEnabled(true)
        try {
            val localDb = MainActivity.getOrCreateDb(applicationContext)
            MainActivity.getOrStartServer(localDb)
        } catch (exception: Exception) {
            android.util.Log.w(TAG, "Не удалось восстановить локальный API", exception)
        }
        acquireWakeLock()
        updateNotification("Слушаю «Эй, Орион»")
        startRecognition()
    }

    private fun startRecognition() {
        if (!isActive.get()) return
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            stopWithError("Доступ к микрофону отключён в настройках Android.")
            return
        }

        disposeRecognizer()
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            updateNotification("Распознавание речи недоступно — повторю попытку")
            scheduleRecognitionRetry(5000)
            return
        }

        try {
            val nextRecognizer = createRecognizer()
            recognizer = nextRecognizer
            nextRecognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {
                    retryDelayMs = INITIAL_RETRY_MS
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onResults(results: android.os.Bundle?) {
                    if (recognizer !== nextRecognizer || !isActive.get()) return
                    val phrases = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val confidence = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                    val phrase = chooseBestPhrase(phrases, confidence)
                    disposeRecognizer(nextRecognizer)
                    if (phrase.isNullOrBlank()) {
                        scheduleRecognitionRetry(SHORT_RETRY_MS)
                    } else {
                        processSpeech(phrase)
                    }
                }

                override fun onPartialResults(partialResults: android.os.Bundle?) = Unit

                override fun onError(error: Int) {
                    if (recognizer !== nextRecognizer || !isActive.get()) return
                    disposeRecognizer(nextRecognizer)
                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            stopWithError("Android отозвал доступ к микрофону.")
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            retryDelayMs = INITIAL_RETRY_MS
                            scheduleRecognitionRetry(SHORT_RETRY_MS)
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> scheduleRecognitionRetry(1000L)
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                        SpeechRecognizer.ERROR_SERVER,
                        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> {
                            updateNotification("Сервис распознавания временно недоступен — переподключаюсь")
                            scheduleRecognitionRetry(retryDelayMs)
                            retryDelayMs = (retryDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
                        }
                        else -> {
                            scheduleRecognitionRetry(retryDelayMs)
                            retryDelayMs = (retryDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
                        }
                    }
                }

                override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
            })

            val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 650L)
            }
            nextRecognizer.startListening(request)
        } catch (exception: Exception) {
            disposeRecognizer()
            updateNotification("Не удалось запустить распознавание — повторяю")
            scheduleRecognitionRetry(3000)
        }
    }

    private fun createRecognizer(): SpeechRecognizer {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            try {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } catch (_: Exception) {
                SpeechRecognizer.createSpeechRecognizer(this)
            }
        } else {
            SpeechRecognizer.createSpeechRecognizer(this)
        }
    }

    private fun chooseBestPhrase(phrases: ArrayList<String>?, confidence: FloatArray?): String? {
        if (phrases.isNullOrEmpty()) return null
        if (confidence == null || confidence.size != phrases.size) return phrases.firstOrNull()
        val index = confidence.indices.maxByOrNull { confidence[it] } ?: 0
        return phrases.getOrNull(index) ?: phrases.firstOrNull()
    }

    private fun processSpeech(rawPhrase: String) {
        val phrase = normalize(rawPhrase)
        if (phrase.isBlank()) {
            scheduleRecognitionRetry(SHORT_RETRY_MS)
            return
        }

        val wakeCommand = splitWakeWord(phrase)
        if (wakeCommand != null) {
            val command = wakeCommand.trim()
            if (command.isBlank()) {
                awaitingCommandUntil = System.currentTimeMillis() + COMMAND_WINDOW_MS
                mainHandler.removeCallbacks(returnToWakeWord)
                mainHandler.postDelayed(returnToWakeWord, COMMAND_WINDOW_MS)
                updateNotification("Орион проснулся — говорите команду")
                scheduleRecognitionRetry(SHORT_RETRY_MS)
            } else {
                awaitingCommandUntil = 0L
                mainHandler.removeCallbacks(returnToWakeWord)
                runCommand(command)
            }
            return
        }

        if (System.currentTimeMillis() < awaitingCommandUntil) {
            awaitingCommandUntil = 0L
            mainHandler.removeCallbacks(returnToWakeWord)
            runCommand(phrase)
        } else {
            // Игнорируем окружающие разговоры, в которых нет ключевой фразы.
            scheduleRecognitionRetry(SHORT_RETRY_MS)
        }
    }

    /** Вернёт текст после «эй орион», иначе null. */
    private fun splitWakeWord(text: String): String? {
        val prefixes = listOf("эй орион", "хей орион", "хэй орион", "hey orion", "окей орион", "ок орион")
        for (prefix in prefixes) {
            if (text == prefix) return ""
            if (text.startsWith("$prefix ")) return text.removePrefix(prefix).trim()
            if (text.startsWith("$prefix,")) return text.removePrefix(prefix).trimStart(',', ' ')
        }
        return null
    }

    private fun runCommand(command: String) {
        updateNotification("Выполняю: ${command.take(MAX_NOTIFICATION_COMMAND_CHARS)}")
        try {
            val selectedApp = AppRoutingStore(applicationContext).resolve(command)
            val result = if (selectedApp != null) {
                DeviceActions.openInstalledApp(this, selectedApp.packageName, selectedApp.label)
            } else {
                DeviceActions.execute(
                    this,
                    command,
                    allowPermissionRequest = false,
                    fromBackgroundService = true,
                )
            }
            when (result) {
                is DeviceActions.Outcome.Done -> {
                    updateNotification("Готово: ${result.response.take(MAX_NOTIFICATION_RESULT_CHARS)}")
                    scheduleRecognitionRetry(AFTER_ACTION_RETRY_MS)
                }
                is DeviceActions.Outcome.Failed -> {
                    updateNotification(result.response.take(MAX_NOTIFICATION_RESULT_CHARS))
                    scheduleRecognitionRetry(AFTER_ACTION_RETRY_MS)
                }
                is DeviceActions.Outcome.NeedPermissions -> {
                    updateNotification("Разрешите Ориону контакты/телефон в приложении и повторите команду")
                    scheduleRecognitionRetry(AFTER_ACTION_RETRY_MS)
                }
                null -> handleLocalAssistantCommand(command)
            }
        } catch (exception: Exception) {
            updateNotification("Не удалось выполнить команду: ${exception.message ?: "ошибка"}")
            scheduleRecognitionRetry(AFTER_ACTION_RETRY_MS)
        }
    }

    private fun handleLocalAssistantCommand(command: String) {
        val stored = SessionStore(applicationContext).load(BuildConfig.DEFAULT_BASE_URL)
        val userId = stored?.let { LocalAssistantDb(applicationContext).resolveUserIdByApiKey(it.apiKey) }
        if (userId == null) {
            updateNotification("Не удалось найти локальный профиль. Откройте Орион и войдите снова.")
            scheduleRecognitionRetry(AFTER_ACTION_RETRY_MS)
            return
        }
        try {
            val response = LocalAssistantDb(applicationContext).respondJson(userId, command)
                .optString("response", "Команда обработана.")
            updateNotification(response.take(MAX_NOTIFICATION_RESULT_CHARS))
        } catch (exception: Exception) {
            updateNotification(exception.message ?: "Не удалось обработать команду")
        }
        scheduleRecognitionRetry(AFTER_ACTION_RETRY_MS)
    }

    private fun scheduleRecognitionRetry(delayMs: Long) {
        if (!isActive.get()) return
        mainHandler.removeCallbacks(restartRecognition)
        mainHandler.postDelayed(restartRecognition, delayMs)
    }

    private val restartRecognition = Runnable {
        if (isActive.get()) startRecognition()
    }

    private fun disposeRecognizer(expected: SpeechRecognizer? = null) {
        val current = recognizer ?: return
        if (expected != null && current !== expected) return
        recognizer = null
        try {
            current.cancel()
        } catch (_: Exception) {
            // It may already be idle.
        }
        try {
            current.destroy()
        } catch (_: Exception) {
            // It may already be destroyed by the provider.
        }
    }

    private fun scheduleRecognitionRetry(delayMs: Int) = scheduleRecognitionRetry(delayMs.toLong())

    private fun buildNotification(status: String): Notification {
        val channelId = NOTIFICATION_CHANNEL
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            OPEN_REQUEST_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(this, WakeWordService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            STOP_REQUEST_CODE,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Орион · фоновое прослушивание")
            .setContentText(status)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$status. Скажите «Эй, Орион». Нажмите «Остановить», чтобы выключить микрофон."))
            .setContentIntent(openPendingIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(R.drawable.ic_launcher_foreground, "Остановить", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL,
                "Фоновое прослушивание Ориона",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Постоянный индикатор, когда Орион слушает фразу «Эй, Орион»"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            notificationManager?.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(status: String) {
        if (!isActive.get()) return
        try {
            notificationManager?.notify(NOTIFICATION_ID, buildNotification(status))
        } catch (_: Exception) {
            // The foreground notification remains visible with its previous status.
        }
    }

    private fun acquireWakeLock() {
        try {
            val power = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (wakeLock?.isHeld != true) {
                wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Orion:WakeWord").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (_: Exception) {
            // Foreground service can still listen; some OEMs restrict wake locks.
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
            // Ignore a lock already released by the platform.
        } finally {
            wakeLock = null
        }
    }

    private fun stopWithError(message: String) {
        AssistantSettings(applicationContext).updateWakeWordEnabled(false)
        isActive.set(false)
        isRunning = false
        releaseWakeLock()
        disposeRecognizer()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
        // The app Settings UI can see the persisted state; Android keeps errors in Logcat.
        android.util.Log.w(TAG, message)
    }

    private fun stopListening() {
        isActive.set(false)
        isRunning = false
        mainHandler.removeCallbacks(restartRecognition)
        mainHandler.removeCallbacks(returnToWakeWord)
        disposeRecognizer()
        releaseWakeLock()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun normalize(value: String): String = value
        .lowercase(Locale("ru"))
        .replace('ё', 'е')
        .replace(',', ' ')
        .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    override fun onDestroy() {
        mainHandler.removeCallbacks(restartRecognition)
        mainHandler.removeCallbacks(returnToWakeWord)
        isActive.set(false)
        isRunning = false
        disposeRecognizer()
        releaseWakeLock()
        if (explicitlyStopped) AssistantSettings(applicationContext).updateWakeWordEnabled(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val ACTION_START = "app.orion.assistant.action.START_WAKE_WORD"
        private const val ACTION_STOP = "app.orion.assistant.action.STOP_WAKE_WORD"
        private const val NOTIFICATION_CHANNEL = "orion_wake_word_service"
        private const val NOTIFICATION_ID = 2301
        private const val OPEN_REQUEST_CODE = 2302
        private const val STOP_REQUEST_CODE = 2303
        private const val COMMAND_WINDOW_MS = 10_000L
        private const val SHORT_RETRY_MS = 350L
        private const val AFTER_ACTION_RETRY_MS = 1200L
        private const val INITIAL_RETRY_MS = 600L
        private const val MAX_RETRY_MS = 10_000L
        private const val MAX_NOTIFICATION_COMMAND_CHARS = 50
        private const val MAX_NOTIFICATION_RESULT_CHARS = 95
        private const val TAG = "OrionWakeWord"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
