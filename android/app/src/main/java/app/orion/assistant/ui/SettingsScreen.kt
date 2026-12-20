package app.orion.assistant.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.VolumeUp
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
import androidx.core.content.ContextCompat
import app.orion.assistant.AppRoutingStore
import app.orion.assistant.AppSelection
import app.orion.assistant.AppShortcutSlot
import app.orion.assistant.AssistantSettings
import app.orion.assistant.OrionApi
import app.orion.assistant.StoredSession
import app.orion.assistant.WakeWordService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    api: OrionApi,
    session: StoredSession,
    settings: AssistantSettings,
    onBaseUrlChange: (String) -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val appRouting = remember { AppRoutingStore(context) }
    var shortcutSelections by remember { mutableStateOf(appRouting.allShortcutSelections()) }
    var editingShortcut by remember { mutableStateOf<AppShortcutSlot?>(null) }

    val isCurrentlyLocal = OrionApi.isLocalUrl(session.baseUrl)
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
    var wakeWordError by remember { mutableStateOf<String?>(null) }
    var startingWakeWord by remember { mutableStateOf(false) }
    var wakeServiceRunning by remember { mutableStateOf(WakeWordService.isRunning) }

    val wakeWordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        val notificationsGranted = Build.VERSION.SDK_INT < 33 ||
            (results[Manifest.permission.POST_NOTIFICATIONS]
                ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED))

        if (!micGranted) {
            wakeWordError = "Для фразы «Эй, Орион» нужен доступ к микрофону. Разрешите его и попробуйте снова."
        } else if (!notificationsGranted) {
            wakeWordError = "Разрешите уведомления Ориона: Android показывает в них постоянный индикатор работающего микрофона."
        } else {
            try {
                settings.updateWakeWordEnabled(true)
                startingWakeWord = true
                wakeWordError = null
                WakeWordService.start(context)
            } catch (exception: Exception) {
                startingWakeWord = false
                settings.updateWakeWordEnabled(false)
                wakeWordError = exception.message ?: "Android не разрешил запустить фоновое прослушивание. Откройте Орион и попробуйте ещё раз."
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            settings.refreshWakeWordEnabled()
            wakeServiceRunning = WakeWordService.isRunning
            if (wakeServiceRunning) {
                startingWakeWord = false
            } else if (settings.wakeWordEnabled && !startingWakeWord) {
                // The system may stop a microphone FGS (battery policy, force-stop, or reboot).
                // Never show the switch as active when no listener is actually running.
                settings.updateWakeWordEnabled(false)
            }
            delay(700)
        }
    }

    LaunchedEffect(startingWakeWord) {
        if (!startingWakeWord) return@LaunchedEffect
        repeat(12) {
            delay(500)
            if (WakeWordService.isRunning) {
                wakeServiceRunning = true
                startingWakeWord = false
                return@LaunchedEffect
            }
        }
        startingWakeWord = false
        if (!WakeWordService.isRunning) {
            settings.updateWakeWordEnabled(false)
            wakeWordError = "Фоновый сервис не запустился. Проверьте разрешение на микрофон и уведомления."
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        wakeWordError = null
        if (enabled) {
            val permissions = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                // These are requested at activation so named-contact calls can work hands-free.
                add(Manifest.permission.READ_CONTACTS)
                add(Manifest.permission.CALL_PHONE)
            }.filter { permission ->
                ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
            }
            if (permissions.isEmpty()) {
                try {
                    settings.updateWakeWordEnabled(true)
                    startingWakeWord = true
                    WakeWordService.start(context)
                } catch (exception: Exception) {
                    startingWakeWord = false
                    settings.updateWakeWordEnabled(false)
                    wakeWordError = exception.message ?: "Не удалось включить фоновое прослушивание."
                }
            } else {
                wakeWordPermissionLauncher.launch(permissions.toTypedArray())
            }
        } else {
            startingWakeWord = false
            settings.updateWakeWordEnabled(false)
            try {
                WakeWordService.stop(context)
            } catch (exception: Exception) {
                wakeWordError = exception.message ?: "Не удалось остановить фоновое прослушивание."
            }
        }
    }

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
        val target = if (useExternal) serverUrl.trim() else OrionApi.LOCAL_DEVICE_URL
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

    OrionBackground {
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

            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Mic, null, tint = Cyan, modifier = Modifier.size(21.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Фоновое пробуждение", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.wakeWordEnabled,
                            onCheckedChange = { setWakeWordEnabled(it) },
                            enabled = !startingWakeWord,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Cyan.copy(alpha = 0.55f),
                                uncheckedThumbColor = Mist,
                                uncheckedTrackColor = Color.White.copy(alpha = 0.10f),
                            ),
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "Включите один раз: пока сервис работает, можно сказать «Эй, Орион» даже со свёрнутым приложением или погашенным экраном. После фразы скажите команду — кнопка не нужна.",
                        color = Mist,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(
                            when {
                                wakeServiceRunning -> "слушает «Эй, Орион»"
                                startingWakeWord -> "запускается…"
                                else -> "выключено"
                            },
                            active = wakeServiceRunning,
                        )
                        if (startingWakeWord) {
                            Spacer(Modifier.width(10.dp))
                            CircularProgressIndicator(Modifier.size(16.dp), color = Cyan, strokeWidth = 2.dp)
                        }
                    }
                    if (settings.wakeWordEnabled || startingWakeWord) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Android постоянно показывает уведомление Ориона, пока микрофон активен. Это расходует батарею; распознаёт системный SpeechRecognizer (мы просим offline, но телефон может использовать сеть). После перезагрузки включите режим снова. Запускайте переключатель из открытого Ориона — Android запрещает старт микрофона из фона.",
                            color = Mist.copy(alpha = 0.76f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (wakeWordError != null) {
                        Spacer(Modifier.height(10.dp))
                        ErrorBanner(wakeWordError!!)
                    }
                }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Bolt, null, tint = Emerald, modifier = Modifier.size(21.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Выполнять без кнопки", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.autoRun,
                            onCheckedChange = { settings.updateAutoRun(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Emerald.copy(alpha = 0.55f),
                                uncheckedThumbColor = Mist,
                                uncheckedTrackColor = Color.White.copy(alpha = 0.10f),
                            ),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Скажите «позвони маме» — помощник распознает речь, подождёт паузу и выполнит действие сам, без нажатия «Отправить».",
                        color = Mist,
                        style = MaterialTheme.typography.bodySmall,
                    )

                    if (settings.autoRun) {
                        Spacer(Modifier.height(14.dp))
                        Text("Пауза перед выполнением", color = Mist, style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                                .padding(4.dp),
                        ) {
                            AssistantSettings.DELAY_OPTIONS_MS.forEach { option ->
                                val selected = settings.autoRunDelayMs == option
                                TextButton(
                                    onClick = { settings.updateAutoRunDelay(option) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(
                                            if (selected) Violet.copy(alpha = 0.25f) else Color.Transparent,
                                            RoundedCornerShape(9.dp),
                                        ),
                                    contentPadding = PaddingValues(0.dp),
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = if (selected) Color.White else Mist,
                                    ),
                                ) {
                                    Text(AssistantSettings.delayLabel(option), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Text(
                            "Пауза нужна, чтобы передумать: в течение неё можно нажать «Отмена».",
                            color = Mist.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VolumeUp, null, tint = Violet, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(9.dp))
                        Text("Озвучивать ответы", color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.speakAnswers,
                            onCheckedChange = { settings.updateSpeakAnswers(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Violet.copy(alpha = 0.55f),
                                uncheckedThumbColor = Mist,
                                uncheckedTrackColor = Color.White.copy(alpha = 0.10f),
                            ),
                        )
                    }
                }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Android, null, tint = Cyan, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Избранные приложения", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "Выберите приложения один раз. Потом говорите «Открой карты» или «Включи музыку» — Орион запустит ваш выбор.",
                        color = Mist,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(10.dp))
                    AppRoutingStore.SHORTCUT_SLOTS.forEach { slot ->
                        val selected = shortcutSelections[slot.id]
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(slot.title, color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(slot.examples, color = Mist.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick = { editingShortcut = slot }) {
                                Text(selected?.label ?: "Выбрать", color = if (selected == null) Violet else Cyan, maxLines = 1)
                            }
                        }
                    }
                    Text(
                        "Назначения хранятся только на этом телефоне. Команда, назначенная отдельному пункту в списке команд, имеет приоритет над этими ярлыками.",
                        color = Mist.copy(alpha = 0.68f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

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
                            Text("Intent: app.orion.assistant.ACTION_RESPOND", color = Cyan, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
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
                                    if (!ext) applyMode(OrionApi.LOCAL_DEVICE_URL)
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
                        OrionTextField(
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
                    Text("Версия 2.5.0 · приложения для каждой команды + aliases", color = Mist, style = MaterialTheme.typography.bodySmall)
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

    editingShortcut?.let { slot ->
        InstalledAppPickerDialog(
            title = slot.title,
            selected = shortcutSelections[slot.id],
            onSelect = { selection ->
                appRouting.setShortcutSelection(slot.id, selection)
                shortcutSelections = if (selection == null) {
                    shortcutSelections - slot.id
                } else {
                    shortcutSelections + (slot.id to selection)
                }
                editingShortcut = null
            },
            onDismiss = { editingShortcut = null },
        )
    }
}
