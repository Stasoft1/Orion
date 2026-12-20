package app.golos.assistant

import android.content.Context

/** Shared, process-wide runtime so the activity and the background service use one database and API server. */
object OrionRuntime {

    @Volatile
    private var database: LocalAssistantDb? = null

    @Volatile
    private var apiServer: LocalApiServer? = null

    @Volatile
    private var apiKey: String? = null

    @Synchronized
    fun database(context: Context): LocalAssistantDb {
        return database ?: LocalAssistantDb(context.applicationContext).also { database = it }
    }

    @Synchronized
    fun server(context: Context): LocalApiServer {
        apiServer?.let { return it }
        return LocalApiServer(database(context)).also { created -> apiServer = created; created.start() }
    }

    fun startServer(context: Context) {
        server(context)
    }

    fun setApiKey(value: String?) {
        apiKey = value?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun refreshSession(context: Context) {
        setApiKey(SessionStore(context).load(BuildConfig.DEFAULT_BASE_URL)?.apiKey)
    }

    fun userId(context: Context): String? = database(context).resolveUserIdByApiKey(apiKey)

    fun hasSession(context: Context): Boolean = userId(context) != null
}
