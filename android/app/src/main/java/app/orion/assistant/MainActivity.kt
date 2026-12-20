package app.orion.assistant

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.orion.assistant.ui.OrionApp
import app.orion.assistant.ui.OrionTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        val appDb = getOrCreateDb(applicationContext)
        val appServer = getOrStartServer(appDb)
        val api = OrionApi(appDb, appServer)
        val store = SessionStore(this)

        setContent {
            OrionTheme {
                OrionApp(api = api, store = store)
            }
        }
    }

    companion object {
        @Volatile
        private var sharedDb: LocalAssistantDb? = null

        @Volatile
        private var sharedServer: LocalApiServer? = null

        @Synchronized
        fun getOrCreateDb(context: android.content.Context): LocalAssistantDb {
            return sharedDb ?: LocalAssistantDb(context).also { sharedDb = it }
        }

        @Synchronized
        fun getOrStartServer(db: LocalAssistantDb): LocalApiServer {
            val server = sharedServer ?: LocalApiServer(db).also { sharedServer = it }
            server.start()
            return server
        }
    }
}
