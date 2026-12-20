package app.golos.assistant.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.golos.assistant.AppBindingsStore
import app.golos.assistant.AppEntry
import app.golos.assistant.AppShortcuts
import app.golos.assistant.GolosApi
import app.golos.assistant.InstalledApps
import app.golos.assistant.VoiceCommand
import kotlinx.coroutines.launch

@Composable
fun AppPickerDialog(
    title: String,
    current: AppEntry?,
    onPick: (AppEntry) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val apps = remember(context) { InstalledApps.launchable(context) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, apps) {
        val needle = AppShortcuts.normalize(query)
        if (needle.isEmpty()) apps else apps.filter { AppShortcuts.normalize(it.label).contains(needle) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Mist,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text("Поиск приложения") },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = Mist) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Violet,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                        focusedLabelColor = Violet,
                        unfocusedLabelColor = Mist,
                        cursorColor = Violet,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                if (current != null) {
                    TextButton(onClick = { onClear(); onDismiss() }) {
                        Icon(Icons.Default.Close, null, Modifier.size(16.dp), tint = Rose)
                        Spacer(Modifier.width(6.dp))
                        Text("Сбросить «${current.label}»", color = Rose)
                    }
                }
                if (filtered.isEmpty()) {
                    Text("Ничего не найдено", color = Mist, style = MaterialTheme.typography.bodySmall)
                }
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                    items(filtered, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = { onPick(app); onDismiss() },
                                modifier = Modifier.weight(1f),
                            ) {
                                Column(horizontalAlignment = Alignment.Start, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        app.label,
                                        color = if (current?.packageName == app.packageName) Violet else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        app.packageName,
                                        color = Mist.copy(alpha = 0.6f),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть", color = Mist) }
        },
    )
}

@Composable
fun AppBindingsScreen(api: GolosApi) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { AppBindingsStore(context) }

    var bindings by remember { mutableStateOf<Map<String, AppEntry>>(emptyMap()) }
    var commandBindings by remember { mutableStateOf<Map<String, AppEntry>>(emptyMap()) }
    var commands by remember { mutableStateOf<List<VoiceCommand>>(emptyList()) }
    var pickSlot by remember { mutableStateOf<String?>(null) }
    var pickCommand by remember { mutableStateOf<VoiceCommand?>(null) }

    suspend fun reload() {
        bindings = AppShortcuts.ALL.mapNotNull { slot -> store.global(slot.key)?.let { slot.key to it } }.toMap()
        commands = api.getCommands()
        commandBindings = commands.mapNotNull { command ->
            store.forCommand(command.id)?.let { command.id to it }
        }.toMap()
    }

    LaunchedEffect(api) { reload() }

    GolosBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Text("Приложения для команд", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            Text(
                "Выберите, чем выполнять частые команды: «открой карты» запустит выбранный навигатор, «включи музыку» — выбранный плеер. Название приложения больше не нужно.",
                color = Mist,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(16.dp))

            AppShortcuts.ALL.forEach { slot ->
                val bound = bindings[slot.key]
                GlassCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Apps, null, tint = Cyan, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(slot.title, color = Color.White, style = MaterialTheme.typography.titleMedium)
                            Text(slot.hint, color = Mist, style = MaterialTheme.typography.bodySmall)
                            Text(
                                bound?.let { "Открывать: ${it.label}" } ?: "Не выбрано — системное приложение",
                                color = if (bound == null) Mist else Emerald,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        TextButton(onClick = { pickSlot = slot.key }) {
                            Text(if (bound == null) "Выбрать" else "Изменить", color = Violet)
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("Привязки к вашим командам", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Text(
                "Когда команда распознана, Орион открывает привязанное приложение вместо ответа текстом.",
                color = Mist,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(10.dp))
            if (commands.isEmpty()) {
                Text("Команд нет — создайте их во вкладке «Команды».", color = Mist, style = MaterialTheme.typography.bodySmall)
            } else {
                commands.forEach { command ->
                    val bound = commandBindings[command.id]
                    GlassCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(command.name, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("«${command.wakeWord}»", color = Mist, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    bound?.let { "Открывать: ${it.label}" } ?: "Без привязки — обычный ответ",
                                    color = if (bound == null) Mist else Emerald,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                            TextButton(onClick = { pickCommand = command }) {
                                Text(if (bound == null) "Привязать" else "Изменить", color = Violet)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                "Если привязанное приложение удалено, Орион предложит выбрать другое. Список приложений берётся с телефона и не покидает устройство.",
                color = Mist,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    pickSlot?.let { key ->
        val slot = AppShortcuts.byKey(key) ?: return@let
        AppPickerDialog(
            title = "Приложение для «${slot.title}»",
            current = bindings[key],
            onPick = { entry ->
                store.setGlobal(key, entry)
                scope.launch { reload() }
            },
            onClear = {
                store.setGlobal(key, null)
                scope.launch { reload() }
            },
            onDismiss = { pickSlot = null },
        )
    }

    pickCommand?.let { command ->
        AppPickerDialog(
            title = "Приложение для «${command.name}»",
            current = commandBindings[command.id],
            onPick = { entry ->
                store.setForCommand(command.id, entry)
                scope.launch { reload() }
            },
            onClear = {
                store.setForCommand(command.id, null)
                scope.launch { reload() }
            },
            onDismiss = { pickCommand = null },
        )
    }
}
