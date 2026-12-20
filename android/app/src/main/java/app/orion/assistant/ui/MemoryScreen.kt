package app.orion.assistant.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.orion.assistant.OrionApi
import app.orion.assistant.MemoryEntry
import kotlinx.coroutines.launch

@Composable
fun MemoryScreen(api: OrionApi) {
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<MemoryEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var editorVisible by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MemoryEntry?>(null) }
    var saving by remember { mutableStateOf(false) }
    var editorError by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<MemoryEntry?>(null) }
    var deleting by remember { mutableStateOf(false) }

    fun refresh(showLoader: Boolean = false) {
        scope.launch {
            if (showLoader) loading = true
            try {
                entries = api.getMemories()
                error = null
            } catch (exception: Exception) {
                error = exception.message ?: "Не удалось загрузить память"
            } finally {
                loading = false
            }
        }
    }

    fun openEditor(entry: MemoryEntry?) {
        editing = entry
        editorError = null
        editorVisible = true
    }

    fun save(entry: MemoryEntry) {
        scope.launch {
            saving = true
            editorError = null
            try {
                api.saveMemory(entry)
                editorVisible = false
                editing = null
                refresh()
            } catch (exception: Exception) {
                editorError = exception.message ?: "Не удалось сохранить запись"
            } finally {
                saving = false
            }
        }
    }

    fun remove() {
        val target = deleteTarget ?: return
        scope.launch {
            deleting = true
            try {
                api.deleteMemory(target.id)
                deleteTarget = null
                refresh()
            } catch (exception: Exception) {
                error = exception.message ?: "Не удалось удалить запись"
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
                        Text("Память помощника", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "${entries.size} записей · " + if (api.isLocalMode) "хранится на телефоне (SQLite)" else "синхронизировано с сервером",
                            color = Mist,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(onClick = { refresh(showLoader = true) }, enabled = !loading) {
                        Icon(Icons.Default.Refresh, "Обновить", tint = Mist)
                    }
                }

                GlassCard(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                    Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Psychology, null, tint = Cyan)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Скажите «какой мой …», и помощник вспомнит сохранённый факт.",
                            color = Mist,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                if (error != null) {
                    ErrorBanner(error!!, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }

                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Violet)
                    }
                    entries.isEmpty() -> Column(Modifier.padding(20.dp)) {
                        EmptyState(
                            title = "Память пуста",
                            description = "Сохраните город, имя или любимый трек — ассистент будет помнить их.",
                            icon = { Icon(Icons.Default.Psychology, null, tint = Violet) },
                        )
                    }
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 100.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(entries, key = { it.id }) { entry ->
                            MemoryCard(
                                entry = entry,
                                onEdit = { openEditor(entry) },
                                onDelete = { deleteTarget = entry },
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
                Icon(Icons.Default.Add, "Новая запись")
            }
        }
    }

    if (editorVisible) {
        MemoryEditorDialog(
            entry = editing,
            saving = saving,
            error = editorError,
            onDismiss = { if (!saving) editorVisible = false },
            onSave = ::save,
        )
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "Удалить запись?",
            text = "«${target.key}» — ${target.value}. Помощник перестанет вспоминать этот факт.",
            loading = deleting,
            onConfirm = ::remove,
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun MemoryCard(entry: MemoryEntry, onEdit: () -> Unit, onDelete: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = Violet.copy(alpha = 0.10f), shape = MaterialTheme.shapes.small) {
                    Text(
                        entry.key,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        color = Violet,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, "Изменить", tint = Mist, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, "Удалить", tint = Rose, modifier = Modifier.size(19.dp))
                }
            }
            Text(entry.value, style = MaterialTheme.typography.titleLarge)
            if (entry.note.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(entry.note, color = Mist, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun MemoryEditorDialog(
    entry: MemoryEntry?,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (MemoryEntry) -> Unit,
) {
    var key by remember(entry?.id) { mutableStateOf(entry?.key.orEmpty()) }
    var value by remember(entry?.id) { mutableStateOf(entry?.value.orEmpty()) }
    var note by remember(entry?.id) { mutableStateOf(entry?.note.orEmpty()) }
    val valid = key.isNotBlank() && value.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Mist,
        title = { Text(if (entry == null) "Новая запись" else "Изменить запись", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OrionTextField(key, { key = it }, "Ключ, например «город»", enabled = !saving)
                Spacer(Modifier.height(10.dp))
                OrionTextField(value, { value = it }, "Значение", enabled = !saving)
                Spacer(Modifier.height(10.dp))
                OrionTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = "Заметка (необязательно)",
                    singleLine = false,
                    minLines = 2,
                    enabled = !saving,
                )
                if (error != null) {
                    Spacer(Modifier.height(10.dp))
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
                        MemoryEntry(
                            id = entry?.id.orEmpty(),
                            key = key.trim().lowercase(),
                            value = value.trim(),
                            note = note.trim(),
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
