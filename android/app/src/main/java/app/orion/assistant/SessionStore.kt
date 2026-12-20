package app.orion.assistant

import android.content.Context
import androidx.core.content.edit

class SessionStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "orion_private_session",
        Context.MODE_PRIVATE,
    )

    fun save(session: AuthSession, baseUrl: String) {
        preferences.edit {
            putString(KEY_BASE_URL, baseUrl.trim().trimEnd('/'))
            putString(KEY_API_KEY, session.apiKey)
            putString(KEY_USER_ID, session.user.id)
            putString(KEY_USER_NAME, session.user.name)
            putString(KEY_USER_EMAIL, session.user.email)
        }
    }

    fun load(defaultBaseUrl: String): StoredSession? {
        val apiKey = preferences.getString(KEY_API_KEY, "").orEmpty()
        val userId = preferences.getString(KEY_USER_ID, "").orEmpty()
        if (apiKey.isBlank() || userId.isBlank()) return null
        return StoredSession(
            baseUrl = preferences.getString(KEY_BASE_URL, defaultBaseUrl) ?: defaultBaseUrl,
            apiKey = apiKey,
            user = User(
                id = userId,
                name = preferences.getString(KEY_USER_NAME, "") ?: "",
                email = preferences.getString(KEY_USER_EMAIL, "") ?: "",
            ),
        )
    }

    fun savedBaseUrl(defaultBaseUrl: String): String =
        preferences.getString(KEY_BASE_URL, defaultBaseUrl) ?: defaultBaseUrl

    fun updateBaseUrl(baseUrl: String) {
        preferences.edit { putString(KEY_BASE_URL, baseUrl.trim().trimEnd('/')) }
    }

    fun clear() {
        preferences.edit { clear() }
    }

    private companion object {
        const val KEY_BASE_URL = "base_url"
        const val KEY_API_KEY = "api_key"
        const val KEY_USER_ID = "user_id"
        const val KEY_USER_NAME = "user_name"
        const val KEY_USER_EMAIL = "user_email"
    }
}
