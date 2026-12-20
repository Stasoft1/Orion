package app.golos.assistant

import android.content.Context
import androidx.core.content.edit

/** Independent of login/session storage: changing tabs or signing out does not reset the switch. */
class VoiceExecutionPreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "golos_voice_execution",
        Context.MODE_PRIVATE,
    )

    fun load(): VoiceExecutionSettings = VoiceExecutionSettings(
        executeAfterPause = preferences.getBoolean("execute_after_pause", false),
        pauseMillis = preferences.getLong("pause_millis", VoiceExecutionSettings.DEFAULT_PAUSE_MILLIS),
    ).validated()

    fun save(settings: VoiceExecutionSettings) {
        val checked = settings.validated()
        preferences.edit {
            putBoolean("execute_after_pause", checked.executeAfterPause)
            putLong("pause_millis", checked.pauseMillis)
        }
    }
}
