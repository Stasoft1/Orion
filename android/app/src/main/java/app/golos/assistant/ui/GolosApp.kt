package app.golos.assistant.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import app.golos.assistant.BackgroundListeningPreferences
import app.golos.assistant.FeedbackPreferences
import app.golos.assistant.OrionBackgroundState
import app.golos.assistant.OrionRuntime
import app.golos.assistant.ServiceCrashGuard
import app.golos.assistant.VoiceExecutionPreferences
import app.golos.assistant.VoiceExecutionSettings
import app.golos.assistant.WakeWordService
import app.golos.assistant.BuildConfig
import app.golos.assistant.GolosApi
import app.golos.assistant.SessionStore
import app.golos.assistant.StoredSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AppTab(val label: String, val icon: ImageVector) {
    ASSISTANT("Ассистент", Icons.Default.GraphicEq),
    COMMANDS("Команды", Icons.Default.Mic),
    APPS("Приложения", Icons.Default.Apps),
    MEMORY("Память", Icons.Default.Psychology),
    SETTINGS("Настройки", Icons.Default.Settings),
}

@Composable
fun GolosApp(api: GolosApi, store: SessionStore, crashGuard: ServiceCrashGuard) {
    val scope = rememberCoroutineScope()
    val appContext = LocalContext.current.applicationContext
    val voicePreferences = remember(appContext) { VoiceExecutionPreferences(appContext) }
    var voiceSettings by remember { mutableStateOf(voicePreferences.load()) }

    fun updateVoiceSettings(updated: VoiceExecutionSettings) {
        val checked = updated.validated()
        voicePreferences.save(checked)
        voiceSettings = checked
    }

    val backgroundPreferences = remember(appContext) { BackgroundListeningPreferences(appContext) }
    // A previous service crash suspends the feature; the user re-enables it manually.
    var backgroundEnabled by remember { mutableStateOf(backgroundPreferences.load() && !crashGuard.isSuspended()) }
    val feedbackPreferences = remember(appContext) { FeedbackPreferences(appContext) }
    var voiceConfirmation by remember { mutableStateOf(feedbackPreferences.voiceConfirmationEnabled()) }
    var backgroundRunning by remember { mutableStateOf(OrionBackgroundState.isRunning) }
    var backgroundNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            backgroundRunning = OrionBackgroundState.isRunning
            // If the service died after being enabled, turn the feature off and
            // explain it, instead of leaving a broken switch behind.
            if (backgroundEnabled && !backgroundRunning && !OrionBackgroundState.foregroundMicActive) {
                if (crashGuard.isSuspended()) {
                    backgroundPreferences.setEnabled(false)
                    backgroundEnabled = false
                    backgroundNotice = "Служба прослушивания остановилась из-за ошибки и была выключена. Попробуйте включить снова."
                }
            }
            delay(700)
        }
    }

    fun setBackgroundListening(enabled: Boolean) {
        backgroundPreferences.setEnabled(enabled)
        if (enabled) {
            crashGuard.clear()
            backgroundNotice = null
        }
        backgroundEnabled = enabled
        if (enabled) {
            OrionRuntime.refreshSession(appContext)
            OrionRuntime.startServer(appContext)
            WakeWordService.start(appContext)
        } else {
            WakeWordService.stop(appContext)
            backgroundNotice = null
        }
    }

    var session by remember { mutableStateOf(store.load(BuildConfig.DEFAULT_BASE_URL)) }
    var baseUrl by remember { mutableStateOf(store.savedBaseUrl(BuildConfig.DEFAULT_BASE_URL)) }
    var hasUsers by remember { mutableStateOf(api.hasLocalUsers()) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var authLoading by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    fun authenticate(request: AuthRequest) {
        scope.launch {
            authLoading = true
            authError = null
            try {
                val auth = api.authenticate(
                    serverUrl = request.serverUrl,
                    mode = request.mode,
                    name = request.name,
                    email = request.email,
                    password = request.password,
                )
                api.configure(api.baseUrl, auth.apiKey)
                store.save(auth, api.baseUrl)
                OrionRuntime.setApiKey(auth.apiKey)
                baseUrl = api.baseUrl
                hasUsers = api.hasLocalUsers()
                session = StoredSession(api.baseUrl, auth.apiKey, auth.user)
                selectedTab = 0
            } catch (exception: Exception) {
                authError = exception.message ?: "Не удалось войти"
            } finally {
                authLoading = false
            }
        }
    }

    fun quickStart() {
        scope.launch {
            authLoading = true
            authError = null
            try {
                val auth = api.authenticateQuickStart()
                api.configure(GolosApi.LOCAL_DEVICE_URL, auth.apiKey)
                store.save(auth, GolosApi.LOCAL_DEVICE_URL)
                OrionRuntime.setApiKey(auth.apiKey)
                baseUrl = GolosApi.LOCAL_DEVICE_URL
                hasUsers = true
                session = StoredSession(GolosApi.LOCAL_DEVICE_URL, auth.apiKey, auth.user)
                selectedTab = 0
            } catch (exception: Exception) {
                authError = exception.message ?: "Не удалось запустить помощника"
            } finally {
                authLoading = false
            }
        }
    }

    fun changeBaseUrl(url: String) {
        api.configure(url, session?.apiKey.orEmpty())
        val normalized = api.baseUrl
        store.updateBaseUrl(normalized)
        baseUrl = normalized
        session = session?.copy(baseUrl = normalized)
    }

    fun logout() {
        store.clear()
        api.configure(baseUrl, "")
        OrionRuntime.setApiKey(null)
        hasUsers = api.hasLocalUsers()
        session = null
        authError = null
        selectedTab = 0
    }

    val currentSession = session
    if (currentSession == null) {
        AuthScreen(
            initialBaseUrl = baseUrl,
            hasLocalUsers = hasUsers,
            loading = authLoading,
            error = authError,
            onAuthenticate = ::authenticate,
            onQuickStart = ::quickStart,
        )
        return
    }

    remember(currentSession.baseUrl, currentSession.apiKey) {
        api.configure(currentSession.baseUrl, currentSession.apiKey)
    }

    GolosBackground {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                NavigationBar(containerColor = Panel.copy(alpha = 0.97f)) {
                    AppTab.entries.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = { Icon(tab.icon, tab.label) },
                            label = { Text(tab.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Violet,
                                selectedTextColor = Violet,
                                unselectedIconColor = Mist,
                                unselectedTextColor = Mist,
                                indicatorColor = Violet.copy(alpha = 0.13f),
                            ),
                        )
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
            ) {
                when (AppTab.entries[selectedTab.coerceIn(0, AppTab.entries.lastIndex)]) {
                    AppTab.ASSISTANT -> AssistantScreen(api, currentSession.user.name, voiceSettings)
                    AppTab.COMMANDS -> CommandsScreen(api)
                    AppTab.APPS -> AppBindingsScreen(api)
                    AppTab.MEMORY -> MemoryScreen(api)
                    AppTab.SETTINGS -> SettingsScreen(
                        api = api,
                        session = currentSession,
                        voiceSettings = voiceSettings,
                        onVoiceSettingsChange = ::updateVoiceSettings,
                        backgroundEnabled = backgroundEnabled,
                        backgroundRunning = backgroundRunning,
                        backgroundNotice = backgroundNotice,
                        voiceConfirmation = voiceConfirmation,
                        onVoiceConfirmationChange = { enabled ->
                            feedbackPreferences.setVoiceConfirmationEnabled(enabled)
                            voiceConfirmation = enabled
                        },
                        onBackgroundListeningChange = ::setBackgroundListening,
                        onBaseUrlChange = ::changeBaseUrl,
                        onLogout = ::logout,
                    )
                }
            }
        }
    }
}
