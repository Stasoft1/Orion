package app.golos.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Main-thread, one-utterance recognizer. Cancellation invalidates all queued callbacks. */
class VoiceController(
    context: Context,
    private val onText: (String) -> Unit,
    private val onListeningChange: (Boolean) -> Unit,
    private val onError: (String) -> Unit,
    private val onSessionStarted: (Long) -> Unit = {},
    private val onFinalResult: (Long, String) -> Unit = { _, _ -> },
    private val onSpeechEnded: () -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var generation = 0L

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun start() {
        stop()
        if (!isAvailable) {
            onError("Распознавание речи недоступно на этом устройстве")
            return
        }

        val instance = try {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        } catch (error: Exception) {
            onError(error.message ?: "Не удалось запустить распознавание")
            return
        }
        val sessionId = ++generation
        recognizer = instance
        var terminal = false
        fun current() = recognizer === instance && generation == sessionId && !terminal
        fun releaseLater() {
            mainHandler.post {
                if (recognizer === instance) {
                    recognizer = null
                    try { instance.destroy() } catch (_: Exception) { }
                }
            }
        }

        instance.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (current()) onListeningChange(true)
            }
            override fun onBeginningOfSpeech() {
                if (current()) onListeningChange(true)
            }
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                // Silence is NOT a final transcript. Wait for onResults before scheduling execution.
                if (current()) onSpeechEnded()
            }

            override fun onError(error: Int) {
                if (!current()) return
                terminal = true
                onListeningChange(false)
                val message = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Ошибка записи аудио"
                    SpeechRecognizer.ERROR_CLIENT -> "Ошибка клиента распознавания"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Разрешите доступ к микрофону"
                    SpeechRecognizer.ERROR_NETWORK -> "Проверьте подключение к интернету"
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Время ожидания сети истекло"
                    SpeechRecognizer.ERROR_NO_MATCH -> "Речь не распознана. Попробуйте ещё раз"
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Распознаватель занят"
                    SpeechRecognizer.ERROR_SERVER -> "Ошибка сервиса распознавания"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Речь не услышана"
                    else -> "Не удалось распознать речь ($error)"
                }
                onError(message)
                releaseLater()
            }

            override fun onResults(results: Bundle?) {
                if (!current()) return
                terminal = true
                onListeningChange(false)
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                if (text.isBlank()) {
                    onError("Речь не распознана. Команда не выполнена.")
                } else {
                    onText(text)
                    onFinalResult(sessionId, text)
                }
                releaseLater()
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (!current()) return
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(onText)
                // Preview only. Never call onFinalResult from a partial hypothesis.
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        onSessionStarted(sessionId)
        onListeningChange(true)
        try {
            instance.startListening(intent)
        } catch (error: Exception) {
            stop()
            onError(error.message ?: "Не удалось запустить микрофон")
        }
    }

    /** Explicit cancel, not stopListening(): a cancelled recording must never execute a late result. */
    fun stop() {
        generation += 1
        val previous = recognizer
        recognizer = null
        try { previous?.cancel() } catch (_: Exception) { }
        try { previous?.destroy() } catch (_: Exception) { }
        onListeningChange(false)
    }
}

class SpeechOutput(context: Context) {
    private var engine: TextToSpeech? = null
    private var ready = false
    private var pendingText: String? = null

    init {
        engine = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                engine?.language = Locale("ru", "RU")
                pendingText?.let { speak(it) }
                pendingText = null
            }
        }
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        if (!ready) {
            pendingText = text
            return
        }
        engine?.language = Locale("ru", "RU")
        engine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "golos-answer")
    }

    fun stop() {
        pendingText = null
        engine?.stop()
    }

    fun shutdown() {
        pendingText = null
        engine?.stop()
        engine?.shutdown()
        engine = null
        ready = false
    }
}
