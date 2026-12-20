package app.golos.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import app.golos.assistant.ui.GolosApp
import app.golos.assistant.ui.GolosTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        OrionRuntime.refreshSession(this)
        val api = GolosApi(OrionRuntime.database(this), OrionRuntime.server(this))
        val store = SessionStore(this)
        resumeBackgroundListeningIfEnabled()

        setContent {
            GolosTheme {
                GolosApp(api = api, store = store)
            }
        }
    }

    /**
     * Background start of a microphone foreground service is blocked on Android 14+,
     * so listening resumes here, while the app is in the foreground.
     */
    private fun resumeBackgroundListeningIfEnabled() {
        if (!BackgroundListeningPreferences(this).load()) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        WakeWordService.start(this)
    }
}
