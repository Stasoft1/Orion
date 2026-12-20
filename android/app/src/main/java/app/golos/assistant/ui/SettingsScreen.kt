package app.golos.assistant.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.golos.assistant.BuildConfig
import app.golos.assistant.GolosApi
import app.golos.assistant.StoredSession
import app.golos.assistant.VoiceExecutionSettings
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    api: GolosApi,
    session: StoredSession,
    voiceSettings: VoiceExecutionSettings,
    onVoiceSettingsChange: (VoiceExecutionSettings) -> Unit,
    backgroundEnabled: Boolean,
    backgroundRunning: Boolean,
    backgroundNotice: String?,
    voiceConfirmation: Boolean,
    onVoiceConfirmationChange: (Boolean) -> Unit,
    onBackgroundListeningChange: (Boolean) -> Unit,
    onBaseUrlChange: (String) -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    val isCurrentlyLocal = GolosApi.isLocalUrl(session.baseUrl)
    var useExternal by remember(session.baseUrl) { mutableStateOf(!isCurrentlyLocal) }
    var serverUrl by remember(session.baseUrl) {
        mutableStateOf(if (isCurrentlyLocal) "https://" else session.baseUrl)
    }
    var showKey by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var copiedKey by remember { mutableStateOf(false) }
    var copiedApiCode by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }

    val localEndpoint = api.localApiEndpoint
    val kotlinSnippet = remember(localEndpoint, session.apiKey) {
        """
        val req = Request.Builder()
          .url("$localEndpoint")
          .header("Authorization", "Bearer ${session.apiKey}")
          .post("{\"text\":\"какая погода\"}".toRequestBody())
          .build()
        """.trimIndent()
    }

    var pendingBackgroundEnable by remember { mutableStateOf(false) }
    val backgroundPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val microphone = grants[Manifest.permission.RECORD_AUDIO] == true
        val pending = pendingBackgroundEnable
        pendingBackgroundEnable = false
        if (pending && microphone) onBackgroundListeningChange(true)
    }

    fun toggleBackgroundListening(desired: Boolean) {
        if (!desired) {
            onBackgroundListeningChange(false)
            return
        }
        val microphoneGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        val notificationsGranted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, "android.permission.POST_NOTIFICATIONS",
        ) == PackageManager.PERMISSION_GRANTED
        if (microphoneGranted && notificationsGranted) {
            onBackgroundListeningChange(true)
        } else {
            pendingBackgroundEnable = true
            backgroundPermissionLauncher.launch(
                buildList {
                    add(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= 33) add("android.permission.POST_NOTIFICATIONS")
                }.toTypedArray(),
            )
        }
    }

    fun applyMode(targetUrl: String): Boolean {
        return try {
            onBaseUrlChange(targetUrl)
            error = null
            true
        } catch (exception: Exception) {
            error = exception.message ?: "Проверьте адрес сервера"
            false
        }
    }

    fun testConnection() {
        val target = if (useExternal) serverUrl.trim() else GolosApi.LOCAL_DEVICE_URL
        if (!applyMode(target)) return
        scope.launch {
            testing = true
            message = null
            try {
                val health = api.checkHealth()
                message = if (api.isLocalMode) {
                    "Встроенный API на телефоне активен · порт ${health.optInt("localApiPort", 8765)}"
                } else {
                    "Внешний сервер доступен · ${health.optString("service", "Орион")}"
                }
            } catch (exception: Exception) {
                error = exception.message ?: "Сервер недоступен"
            } finally {
                testing = false
            }
        }
    }

    GolosBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Настройки", style = MaterialTheme.typography.headlineSmall)
            Text("Профиль, открытый API на телефоне и режим работы", color = Mist, style = MaterialTheme.typography.bodyMedium)

            GlassCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(52.dp)
                            .background(Violet.copy(alpha = 0.18f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            session.user.name.firstOrNull()?.uppercase() ?: "Г",
                            color = Violet,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(session.user.name, style = MaterialTheme.typography.titleMedium)
                        Text(session.user.email, color = Mist, style = MaterialTheme.typography.bodySmall)
                    }
                    StatusPill(if (isCurrentlyLocal) "на телефоне" else "сервер")
                }
            }

            BackgroundListeningCard(
                enabled = backgroundEnabled,
                running = backgroundRunning,
                backgroundNotice = backgroundNotice,
                voiceConfirmation = voiceConfirmation,
                onVoiceConfirmationChange = onVoiceConfirmationChange,
                onToggle = ::toggleBackgroundListening,
            )

            VoiceExecutionSettingsCard(
                settings = voiceSettings,
                onChange = onVoiceSettingsChange,
            )

            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Code, null, tint = Cyan, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Открытый API для других приложений", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Любое другое Android-приложение на этом телефоне может обращаться к вашему помощнику по локальному HTTP или через Android Intent:",
                        color = Mist,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(10.dp))
                    Surface(color = Color.Black.copy(alpha = 0.35f), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("POST $localEndpoint", color = Emerald, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(4.dp))
                            Text("Intent: app.golos.assistant.ACTION_RESPOND", color = Cyan, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(kotlinSnippet))
                            copiedApiCode = true
                        },
                    ) {
                        Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp), tint = Violet)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (copiedApiCode) "Пример Kotlin скопирован" else "Скопировать пример вызова для Android",
                            color = Violet,
                        )
                    }
                }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Text("API-ключ", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text("Передавайте в заголовке Authorization: Bearer …", color = Mist, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(12.dp))
                    Surface(color = Color.Black.copy(alpha = 0.30f), shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (showKey) session.apiKey else session.apiKey.take(12) + "••••••" + session.apiKey.takeLast(4),
                            modifier = Modifier.padding(12.dp),
                            color = Color.White.copy(alpha = 0.8f),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row {
                        TextButton(onClick = { showKey = !showKey }) {
                            Icon(if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility, null, Modifier.size(17.dp), tint = Mist)
                            Spacer(Modifier.width(6.dp))
                            Text(if (showKey) "Скрыть" else "Показать", color = Mist)
                        }
                        TextButton(onClick = {
                            clipboard.setText(AnnotatedString(session.apiKey))
                            copiedKey = true
                        }) {
                            Icon(Icons.Default.ContentCopy, null, Modifier.size(17.dp), tint = Mist)
                            Spacer(Modifier.width(6.dp))
                            Text(if (copiedKey) "Скопировано" else "Копировать", color = Mist)
                        }
                    }
                }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Text("Хранилище и сервер", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                            .padding(4.dp),
                    ) {
                        listOf(false to "На телефоне", true to "Свой сервер").forEach { (ext, label) ->
                            val selected = useExternal == ext
                            TextButton(
                                onClick = {
                                    useExternal = ext
                                    message = null
                                    error = null
                                    if (!ext) applyMode(GolosApi.LOCAL_DEVICE_URL)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .background(
                                        if (selected) Violet.copy(alpha = 0.22f) else Color.Transparent,
                                        RoundedCornerShape(9.dp),
                                    ),
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = if (selected) Color.White else Mist,
                                ),
                            ) {
                                Icon(
                                    if (ext) Icons.Default.Language else Icons.Default.PhoneAndroid,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(label, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (useExternal) {
                        Spacer(Modifier.height(12.dp))
                        GolosTextField(
                            value = serverUrl,
                            onValueChange = { serverUrl = it; message = null },
                            label = "Адрес внешнего сервера",
                            leadingIcon = { Icon(Icons.Default.Language, null, tint = Mist) },
                        )
                    } else {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Автономный режим включён: все команды и память хранятся локально в SQLite на вашем телефоне, внешний сервер не нужен.",
                            color = Mist,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    PrimaryButton(
                        text = if (useExternal) "Сохранить и проверить сервер" else "Проверить локальный API",
                        loading = testing,
                        onClick = ::testConnection,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (message != null) {
                        Spacer(Modifier.height(10.dp))
                        Surface(color = Emerald.copy(alpha = 0.09f), shape = MaterialTheme.shapes.small) {
                            Text(message!!, Modifier.padding(10.dp), color = Emerald, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (error != null) {
                        Spacer(Modifier.height(10.dp))
                        ErrorBanner(error!!)
                    }
                }
            }

            if (!isCurrentlyLocal) {
                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(session.baseUrl)))
                        } catch (_: Exception) {
                            error = "Не удалось открыть браузер"
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Открыть веб‑панель")
                }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    AppLogo(size = 34.dp)
                    Spacer(Modifier.height(10.dp))
                    Text("Версия ${BuildConfig.VERSION_NAME} · Автовыполнение после паузы", color = Mist, style = MaterialTheme.typography.bodySmall)
                    Text("Kotlin · Jetpack Compose · SQLite · Local REST API", color = Mist.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
                }
            }

            OutlinedButton(
                onClick = { confirmLogout = true },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Rose),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Выйти из аккаунта")
            }
        }
    }

    if (confirmLogout) {
        ConfirmDialog(
            title = "Выйти из аккаунта?",
            text = "Текущая сессия будет закрыта, но ваши локальные команды и память останутся на телефоне.",
            confirmText = "Выйти",
            onConfirm = onLogout,
            onDismiss = { confirmLogout = false },
        )
    }
}
