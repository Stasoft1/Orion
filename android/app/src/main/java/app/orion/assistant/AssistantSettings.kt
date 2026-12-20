package app.orion.assistant

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/**
 * Настройки голосового управления. Хранятся отдельно от сессии, чтобы не сбрасываться при выходе.
 * Поля — Compose state, поэтому экраны мгновенно реагируют на переключатели в настройках.
 */
class AssistantSettings(context: Context) {

    private val preferences = context.applicationContext.getSharedPreferences(
        "orion_assistant_settings",
        Context.MODE_PRIVATE,
    )

    /** Выполнять распознанную команду автоматически, без нажатия кнопки. */
    var autoRun by mutableStateOf(preferences.getBoolean(KEY_AUTO_RUN, true))
        private set

    /** Пауза перед выполнением, миллисекунды. */
    var autoRunDelayMs by mutableStateOf(preferences.getInt(KEY_AUTO_RUN_DELAY, DEFAULT_DELAY_MS))
        private set

    /** Озвучивать ответ помощника. */
    var speakAnswers by mutableStateOf(preferences.getBoolean(KEY_SPEAK_ANSWERS, true))
        private set

    /** Фоновый сервис «Эй, Орион». Запускается только после явного действия пользователя. */
    var wakeWordEnabled by mutableStateOf(preferences.getBoolean(KEY_WAKE_WORD_ENABLED, false))
        private set

    fun updateWakeWordEnabled(enabled: Boolean) {
        wakeWordEnabled = enabled
        preferences.edit { putBoolean(KEY_WAKE_WORD_ENABLED, enabled) }
    }

    /** Синхронизация с состоянием сервиса, например после остановки из уведомления. */
    fun refreshWakeWordEnabled() {
        val stored = preferences.getBoolean(KEY_WAKE_WORD_ENABLED, false)
        if (wakeWordEnabled != stored) wakeWordEnabled = stored
    }

    fun updateAutoRun(enabled: Boolean) {
        autoRun = enabled
        preferences.edit { putBoolean(KEY_AUTO_RUN, enabled) }
    }

    fun updateAutoRunDelay(delayMs: Int) {
        autoRunDelayMs = delayMs.coerceIn(MIN_DELAY_MS, MAX_DELAY_MS)
        preferences.edit { putInt(KEY_AUTO_RUN_DELAY, autoRunDelayMs) }
    }

    fun updateSpeakAnswers(enabled: Boolean) {
        speakAnswers = enabled
        preferences.edit { putBoolean(KEY_SPEAK_ANSWERS, enabled) }
    }

    companion object {
        const val DEFAULT_DELAY_MS = 1200
        const val MIN_DELAY_MS = 500
        const val MAX_DELAY_MS = 5000

        private const val KEY_AUTO_RUN = "auto_run"
        private const val KEY_AUTO_RUN_DELAY = "auto_run_delay_ms"
        private const val KEY_SPEAK_ANSWERS = "speak_answers"
        private const val KEY_WAKE_WORD_ENABLED = "wake_word_enabled"

        val DELAY_OPTIONS_MS = listOf(500, 1000, 1200, 2000, 3000)

        fun delayLabel(delayMs: Int): String = when (delayMs) {
            in 0..999 -> "${delayMs / 1000.0} сек".replace(".", ",")
            else -> "${delayMs / 1000} сек"
        }
    }
}
