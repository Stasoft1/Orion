package app.orion.assistant.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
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
import app.orion.assistant.BuildConfig
import app.orion.assistant.OrionApi
import app.orion.assistant.SessionStore
import app.orion.assistant.StoredSession
import kotlinx.coroutines.launch

private enum class AppTab(val label: String, val icon: ImageVector) {
    ASSISTANT("Ассистент", Icons.Default.GraphicEq),
    COMMANDS("Команды", Icons.Default.Mic),
    MEMORY("Память", Icons.Default.Psychology),
    SETTINGS("Настройки", Icons.Default.Settings),
}

@Composable
fun OrionApp(api: OrionApi, store: SessionStore) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val settings = remember { app.orion.assistant.AssistantSettings(context) }
    val scope = rememberCoroutineScope()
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
                api.configure(OrionApi.LOCAL_DEVICE_URL, auth.apiKey)
                store.save(auth, OrionApi.LOCAL_DEVICE_URL)
                baseUrl = OrionApi.LOCAL_DEVICE_URL
                hasUsers = true
                session = StoredSession(OrionApi.LOCAL_DEVICE_URL, auth.apiKey, auth.user)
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

    OrionBackground {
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
                    AppTab.ASSISTANT -> AssistantScreen(api, currentSession.user.name, settings)
                    AppTab.COMMANDS -> CommandsScreen(api)
                    AppTab.MEMORY -> MemoryScreen(api)
                    AppTab.SETTINGS -> SettingsScreen(
                        api = api,
                        session = currentSession,
                        settings = settings,
                        onBaseUrlChange = ::changeBaseUrl,
                        onLogout = ::logout,
                    )
                }
            }
        }
    }
}
