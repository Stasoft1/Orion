package app.golos.assistant.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.golos.assistant.AppBindingsStore
import app.golos.assistant.AppEntry
import app.golos.assistant.GolosApi
import app.golos.assistant.VoiceCommand
import kotlinx.coroutines.launch

@Composable
fun CommandsScreen(api: GolosApi) {
    val scope = rememberCoroutineScope()
    var commands by remember { mutableStateOf<List<VoiceCommand>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var editorVisible by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<VoiceCommand?>(null) }
    var saving by remember { mutableStateOf(false) }
    var editorError by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<VoiceCommand?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val bindingContext = LocalContext.current
    val bindingStore = remember(bindingContext) { AppBindingsStore(bindingContext) }
    var bindings by remember { mutableStateOf<Map<String, AppEntry>>(emptyMap()) }
    var pickBindingFor by remember { mutableStateOf<VoiceCommand?>(null) }

    fun refreshBindings(list: List<VoiceCommand>) {
        bindings = list.mapNotNull { command -> bindingStore.forCommand(command.id)?.let { command.id to it } }.toMap()
    }

    fun refresh(showLoader: Boolean = false) {
        scope.launch {
            if (showLoader) loading = true
            try {
                commands = api.getCommands()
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
        editorError = null
        editorVisible = true
    }

    fun save(command: VoiceCommand) {
        scope.launch {
            saving = true
            editorError = null
            try {
                api.saveCommand(command)
                editorVisible = false
                editing = null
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

    LaunchedEffect(api, commands) { refreshBindings(commands) }
    LaunchedEffect(api) { refresh(showLoader = true) }

    GolosBackground {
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
                                boundApp = bindings[command.id],
                                onPickApp = { pickBindingFor = command },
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

    pickBindingFor?.let { command ->
        AppPickerDialog(
            title = "Приложение для «${command.name}»",
            current = bindings[command.id],
            onPick = { entry ->
                bindingStore.setForCommand(command.id, entry)
                refreshBindings(commands)
            },
            onClear = {
                bindingStore.setForCommand(command.id, null)
                refreshBindings(commands)
            },
            onDismiss = { pickBindingFor = null },
        )
    }
}

@Composable
private fun CommandCard(
    command: VoiceCommand,
    boundApp: AppEntry?,
    onPickApp: () -> Unit,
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
            Spacer(Modifier.height(9.dp))
            OutlinedButton(
                onClick = onPickApp,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = if (boundApp == null) Mist else Emerald),
            ) {
                Icon(Icons.Default.Apps, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    boundApp?.let { "Открывать: ${it.label}" } ?: "Привязать приложение",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (VoiceCommand) -> Unit,
) {
    var name by remember(command?.id) { mutableStateOf(command?.name.orEmpty()) }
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
                GolosTextField(name, { name = it }, "Название", enabled = !saving)
                Spacer(Modifier.height(9.dp))
                GolosTextField(wakeWord, { wakeWord = it }, "Фраза пробуждения", enabled = !saving)
                Spacer(Modifier.height(9.dp))
                GolosTextField(keywords, { keywords = it }, "Ключевые слова через запятую", enabled = !saving)
                Spacer(Modifier.height(9.dp))
                GolosTextField(category, { category = it }, "Категория", enabled = !saving)
                Spacer(Modifier.height(9.dp))
                GolosTextField(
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
                    )
                },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Отмена", color = Mist) }
        },
    )
}
