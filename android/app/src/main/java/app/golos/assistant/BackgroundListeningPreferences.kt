package app.golos.assistant

import android.content.Context
import androidx.core.content.edit

/** Remembers that the user asked for background listening across app restarts. */
class BackgroundListeningPreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "orion_background_listening",
        Context.MODE_PRIVATE,
    )

    fun load(): Boolean = preferences.getBoolean(PREF_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        preferences.edit { putBoolean(PREF_ENABLED, enabled) }
    }

    private companion object {
        const val PREF_ENABLED = "enabled"
    }
}
