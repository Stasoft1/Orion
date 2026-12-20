package app.orion.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

class VoiceController(
    context: Context,
    private val onText: (String) -> Unit,
    private val onListeningChange: (Boolean) -> Unit,
    private val onError: (String) -> Unit,
    private val onFinalText: (String) -> Unit = onText,
) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun start() {
        if (!isAvailable) {
            onError("Распознавание речи недоступно на этом устройстве")
            return
        }
        stop()
        val instance = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer = instance
        instance.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = onListeningChange(true)
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = onListeningChange(false)

            override fun onError(error: Int) {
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
            }

            override fun onResults(results: Bundle?) {
                onListeningChange(false)
                results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.let(onFinalText)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.let(onText)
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
        try {
            instance.startListening(intent)
        } catch (error: Exception) {
            onListeningChange(false)
            onError(error.message ?: "Не удалось запустить микрофон")
        }
    }

    fun stop() {
        recognizer?.let {
            try {
                it.stopListening()
                it.destroy()
            } catch (_: Exception) {
                // Recognizer may already be destroyed by the system.
            }
        }
        recognizer = null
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
        engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = Unit
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = Unit
            override fun onError(utteranceId: String?, errorCode: Int) = Unit
        })
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        if (!ready) {
            pendingText = text
            return
        }
        engine?.language = Locale("ru", "RU")
        engine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "orion-answer")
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
