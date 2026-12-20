package app.golos.assistant

import android.content.Context
import androidx.core.content.edit

/**
 * Voice confirmation for the background service. Off by default: spoken prompts
 * were one of the causes of the microphone feedback loop, and they also interrupt
 * whatever the user is listening to.
 */
class FeedbackPreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "orion_feedback",
        Context.MODE_PRIVATE,
    )

    fun voiceConfirmationEnabled(): Boolean = preferences.getBoolean(KEY_VOICE_CONFIRMATION, false)

    fun setVoiceConfirmationEnabled(enabled: Boolean) {
        preferences.edit { putBoolean(KEY_VOICE_CONFIRMATION, enabled) }
    }

    private companion object {
        const val KEY_VOICE_CONFIRMATION = "voice_confirmation"
    }
}
