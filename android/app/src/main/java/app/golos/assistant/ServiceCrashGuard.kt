package app.golos.assistant

import android.content.Context
import androidx.core.content.edit

/**
 * Crash guard for the background listening service.
 *
 * If the service crashes, the app must still start: a persisted flag keeps the
 * feature off and the user can re-enable it in Settings. This turns "the app
 * crashes on launch" into "the optional feature switched itself off".
 */
class ServiceCrashGuard(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "orion_service_crash_guard",
        Context.MODE_PRIVATE,
    )

    /** Feature is suspended after a crash; the user must re-enable it manually. */
    fun isSuspended(): Boolean = preferences.getBoolean(KEY_SUSPENDED, false)

    fun suspendFeature() {
        preferences.edit { putBoolean(KEY_SUSPENDED, true) }
    }

    fun clear() {
        preferences.edit { putBoolean(KEY_SUSPENDED, false) }
    }

    fun recordCrash(): Int {
        val count = preferences.getInt(KEY_CRASH_COUNT, 0) + 1
        preferences.edit {
            putInt(KEY_CRASH_COUNT, count)
            putBoolean(KEY_SUSPENDED, true)
        }
        return count
    }

    private companion object {
        const val KEY_SUSPENDED = "suspended"
        const val KEY_CRASH_COUNT = "crash_count"
    }
}
