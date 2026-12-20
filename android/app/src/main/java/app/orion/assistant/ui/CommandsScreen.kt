package app.orion.assistant.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.orion.assistant.AppRoutingStore
import app.orion.assistant.AppSelection
import app.orion.assistant.OrionApi
import app.orion.assistant.VoiceCommand
import kotlinx.coroutines.launch

@Composable
fun CommandsScreen(api: OrionApi) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val appRouting = remember { AppRoutingStore(context) }
    var commandApps by remember { mutableStateOf<Map<String, AppSelection>>(emptyMap()) }
    var commands by remember { mutableStateOf<List<VoiceCommand>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var editorVisible by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<VoiceCommand?>(null) }
    var editingApp by remember { mutableStateOf<AppSelection?>(null) }
    var saving by remember { mutableStateOf(false) }
    var editorError by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<VoiceCommand?>(null) }
    var deleting by remember { mutableStateOf(false) }

    fun refresh(showLoader: Boolean = false) {
        scope.launch {
            if (showLoader) loading = true
            try {
                commands = api.getCommands()
                commandApps = commands.mapNotNull { command ->
                    appRouting.commandSelection(command.id)?.let { command.id to it }
                }.toMap()
                error = null
            } catch (exception: Exception) {
                error = exception.message ?: "Не удалось загрузить команды"
            } finally {
                loading = false
            }
        }
    }

    fun openEditor(command: VoiceCommand?) {
        editing = command
        editingApp = command?.let { appRouting.commandSelection(it.id) }
        editorError = null
        editorVisible = true
    }

    fun save(command: VoiceCommand, selectedApp: AppSelection?) {
        scope.launch {
            saving = true
            editorError = null
            try {
                val saved = api.saveCommand(command)
                appRouting.setCommandSelection(saved, selectedApp)
                commandApps = if (selectedApp == null) {
                    commandApps - saved.id
                } else {
                    commandApps + (saved.id to selectedApp)
                }
                editorVisible = false
                editing = null
                editingApp = null
                refresh()
            } catch (exception: Exception) {
                editorError = exception.message ?: "Не удалось сохранить команду"
            } finally {
                saving = false
            }
        }
    }

    fun toggle(command: VoiceCommand, checked: Boolean) {
        scope.launch {
            try {
                val updated = api.saveCommand(command.copy(isActive = checked))
                commands = commands.map { if (it.id == updated.id) updated else it }
            } catch (exception: Exception) {
                error = exception.message ?: "Не удалось изменить команду"
                refresh()
            }
        }
    }

    fun remove() {
        val target = deleteTarget ?: return
        scope.launch {
            deleting = true
            try {
                api.deleteCommand(target.id)
                appRouting.removeCommandSelection(target.id)
                commandApps = commandApps - target.id
                deleteTarget = null
                refresh()
            } catch (exception: Exception) {
                error = exception.message ?: "Не удалось удалить команду"
                deleteTarget = null
            } finally {
                deleting = false
            }
        }
    }

    LaunchedEffect(api) { refresh(showLoader = true) }

    OrionBackground {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Голосовые команды", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "${commands.size} всего · ${commands.count { it.isActive }} активны",
                            color = Mist,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(onClick = { refresh(showLoader = true) }, enabled = !loading) {
                        Icon(Icons.Default.Refresh, "Обновить", tint = Mist)
                    }
                }

                if (error != null) {
                    ErrorBanner(error!!, Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                }

                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Violet)
                    }
                    commands.isEmpty() -> Column(Modifier.padding(20.dp)) {
                        EmptyState(
                            title = "Пока нет команд",
                            description = "Создайте фразу пробуждения и ответ — помощник сразу начнёт её распознавать.",
                            icon = { Icon(Icons.Default.Mic, null, tint = Violet) },
                        )
                    }
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 100.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(commands, key = { it.id }) { command ->
                            CommandCard(
                                command = command,
                                selectedApp = commandApps[command.id],
                                onToggle = { checked -> toggle(command, checked) },
                                onEdit = { openEditor(command) },
                                onDelete = { deleteTarget = command },
                            )
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = { openEditor(null) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
                containerColor = Violet,
                contentColor = Color.White,
            ) {
                Icon(Icons.Default.Add, "Новая команда")
            }
        }
    }

    if (editorVisible) {
        CommandEditorDialog(
            command = editing,
            selectedApp = editingApp,
            saving = saving,
            error = editorError,
            onDismiss = { if (!saving) editorVisible = false },
            onSave = ::save,
        )
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "Удалить команду?",
            text = "«${target.name}» исчезнет из телефона, веб‑панели и открытого API.",
            loading = deleting,
            onConfirm = ::remove,
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun CommandCard(
    command: VoiceCommand,
    selectedApp: AppSelection?,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(if (command.isActive) "активна" else "выключена", command.isActive)
                Spacer(Modifier.width(8.dp))
                Text(
                    command.category,
                    color = Mist,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = command.isActive,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Emerald.copy(alpha = 0.55f),
                        uncheckedThumbColor = Mist,
                        uncheckedTrackColor = Color.White.copy(alpha = 0.08f),
                    ),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(command.name, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Surface(color = Violet.copy(alpha = 0.10f), shape = MaterialTheme.shapes.small) {
                Text(
                    "«${command.wakeWord}»",
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    color = Violet,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            if (selectedApp != null) {
                Spacer(Modifier.height(7.dp))
                Surface(color = Cyan.copy(alpha = 0.09f), shape = MaterialTheme.shapes.small) {
                    Text(
                        "Откроет: ${selectedApp.label}",
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        color = Cyan,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            if (command.keywords.isNotEmpty()) {
                Spacer(Modifier.height(7.dp))
                Text(
                    command.keywords.joinToString(" · "),
                    color = Mist.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "«${command.response}»",
                color = Mist,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            HorizontalDivider(Modifier.padding(top = 12.dp), color = Color.White.copy(alpha = 0.06f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Default.Edit, null, Modifier.size(16.dp), tint = Mist)
                    Spacer(Modifier.width(5.dp))
                    Text("Изменить", color = Mist, style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = onDelete, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Default.Delete, null, Modifier.size(16.dp), tint = Rose)
                    Spacer(Modifier.width(5.dp))
                    Text("Удалить", color = Rose, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun CommandEditorDialog(
    command: VoiceCommand?,
    selectedApp: AppSelection?,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (VoiceCommand, AppSelection?) -> Unit,
) {
    var name by remember(command?.id) { mutableStateOf(command?.name.orEmpty()) }
    var assignedApp by remember(command?.id) { mutableStateOf(selectedApp) }
    var showAppPicker by remember(command?.id) { mutableStateOf(false) }
    var wakeWord by remember(command?.id) { mutableStateOf(command?.wakeWord.orEmpty()) }
    var keywords by remember(command?.id) { mutableStateOf(command?.keywords?.joinToString(", ").orEmpty()) }
    var category by remember(command?.id) { mutableStateOf(command?.category ?: "Другое") }
    var response by remember(command?.id) { mutableStateOf(command?.response.orEmpty()) }
    var active by remember(command?.id) { mutableStateOf(command?.isActive ?: true) }

    val valid = name.trim().length >= 2 && wakeWord.trim().length >= 2 && response.trim().length >= 3

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Mist,
        title = { Text(if (command == null) "Новая команда" else "Изменить команду", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OrionTextField(name, { name = it }, "Название", enabled = !saving)
                Spacer(Modifier.height(9.dp))
                OrionTextField(wakeWord, { wakeWord = it }, "Фраза пробуждения", enabled = !saving)
                Spacer(Modifier.height(9.dp))
                OrionTextField(keywords, { keywords = it }, "Ключевые слова через запятую", enabled = !saving)
                Spacer(Modifier.height(9.dp))
                OrionTextField(category, { category = it }, "Категория", enabled = !saving)
                Spacer(Modifier.height(12.dp))
                Text("Приложение для выполнения (необязательно)", color = Mist, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { showAppPicker = true },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                ) {
                    Icon(Icons.Default.Android, null, tint = assignedApp?.let { Cyan } ?: Mist, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(assignedApp?.label ?: "Системный выбор")
                    Spacer(Modifier.weight(1f))
                    Text("Изменить", color = Violet, style = MaterialTheme.typography.labelMedium)
                }
                Text(
                    "Когда распознается эта команда, Орион откроет выбранное приложение вместо обычного ответа.",
                    color = Mist.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelSmall,
                )
                Spacer(Modifier.height(9.dp))
                OrionTextField(
                    value = response,
                    onValueChange = { response = it },
                    label = "Ответ ассистента",
                    singleLine = false,
                    minLines = 3,
                    enabled = !saving,
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Команда активна", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = active, onCheckedChange = { active = it }, enabled = !saving)
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    ErrorBanner(error)
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Сохранить",
                loading = saving,
                enabled = valid,
                onClick = {
                    onSave(
                        VoiceCommand(
                            id = command?.id.orEmpty(),
                            name = name.trim(),
                            wakeWord = wakeWord.trim(),
                            keywords = keywords.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                            category = category.trim().ifBlank { "Другое" },
                            response = response.trim(),
                            isActive = active,
                        ),
                        assignedApp,
                    )
                },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Отмена", color = Mist) }
        },
    )

    if (showAppPicker) {
        InstalledAppPickerDialog(
            title = "Приложение для «${name.ifBlank { "команды" }}»",
            selected = assignedApp,
            onSelect = {
                assignedApp = it
                showAppPicker = false
            },
            onDismiss = { showAppPicker = false },
        )
    }
}
