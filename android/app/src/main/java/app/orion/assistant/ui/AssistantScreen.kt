package app.orion.assistant.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.orion.assistant.AssistantAnswer
import app.orion.assistant.AppRoutingStore
import app.orion.assistant.AssistantSettings
import app.orion.assistant.DeviceActions
import app.orion.assistant.OrionApi
import app.orion.assistant.SpeechOutput
import app.orion.assistant.VoiceController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ACTION_PHRASES = listOf(
    "позвони маме",
    "открой телефонную книгу",
    "включи фонарик",
    "который час",
    "поставь будильник на 7:30",
    "найди погода москва",
)

@Composable
fun AssistantScreen(
    api: OrionApi,
    userName: String,
    settings: AssistantSettings,
) {
    val context = LocalContext.current
    val appRouting = remember { AppRoutingStore(context) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var text by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<AssistantAnswer?>(null) }
    var suggestions by remember { mutableStateOf(ACTION_PHRASES) }
    var loading by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    var pendingActionPhrase by remember { mutableStateOf<String?>(null) }

    // --- Автоматическое выполнение без кнопки ---
    var autoRunJob by remember { mutableStateOf<Job?>(null) }
    var autoRunCountdown by remember { mutableIntStateOf(-1) }
    var autoRunPhrase by remember { mutableStateOf("") }
    var onFinalSpeech by remember { mutableStateOf<(String) -> Unit>({}) }

    val voice = remember {
        VoiceController(
            context = context,
            onText = { value -> text = value },
            onListeningChange = { value -> listening = value },
            onError = { value -> error = value },
            onFinalText = { value -> onFinalSpeech(value) },
        )
    }
    val speech = remember { SpeechOutput(context) }

    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) voice.start() else error = "Без доступа к микрофону можно вводить команды текстом"
    }

    var permissionResultTick by remember { mutableStateOf(0) }
    val actionPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        permissionResultTick += 1
    }

    fun cancelAutoRun() {
        autoRunJob?.cancel()
        autoRunJob = null
        autoRunCountdown = -1
        autoRunPhrase = ""
    }

    fun handlePhrase(phrase: String, afterPermission: Boolean = false) {
        if (phrase.isBlank() || loading) return
        error = null
        copied = false

        val selectedApp = appRouting.resolve(phrase)
        val outcome = if (selectedApp != null) {
            DeviceActions.openInstalledApp(context, selectedApp.packageName, selectedApp.label)
        } else {
            DeviceActions.execute(context, phrase, allowPermissionRequest = !afterPermission)
        }
        when (outcome) {
            is DeviceActions.Outcome.Done -> {
                answer = AssistantAnswer(
                    input = phrase,
                    response = outcome.response,
                    commandName = outcome.label,
                    confidence = outcome.confidence,
                    memoryKey = null,
                    memoryValue = null,
                    suggestions = emptyList(),
                )
                if (settings.speakAnswers) speech.speak(outcome.response)
            }
            is DeviceActions.Outcome.Failed -> {
                answer = AssistantAnswer(
                    input = phrase,
                    response = outcome.response,
                    commandName = "Действие на телефоне",
                    confidence = 40,
                    memoryKey = null,
                    memoryValue = null,
                    suggestions = emptyList(),
                )
                if (settings.speakAnswers) speech.speak(outcome.response)
            }
            is DeviceActions.Outcome.NeedPermissions -> {
                pendingActionPhrase = phrase
                actionPermissionLauncher.launch(outcome.permissions.toTypedArray())
            }
            null -> {
                scope.launch {
                    loading = true
                    try {
                        val result = api.sendPhrase(phrase)
                        answer = result
                        if (settings.speakAnswers) speech.speak(result.response)
                    } catch (exception: Exception) {
                        error = exception.message ?: "Не удалось связаться с помощником"
                    } finally {
                        loading = false
                    }
                }
            }
        }
    }

    fun scheduleAutoRun(phrase: String) {
        if (phrase.isBlank()) return
        if (!settings.autoRun || loading || listening) return
        cancelAutoRun()
        autoRunPhrase = phrase
        autoRunJob = scope.launch {
            var remaining = settings.autoRunDelayMs
            autoRunCountdown = ((remaining + 999) / 1000)
            while (remaining > 0) {
                val step = minOf(1000, remaining)
                delay(step.toLong())
                remaining -= step
                autoRunCountdown = ((remaining + 999) / 1000)
            }
            autoRunCountdown = -1
            autoRunJob = null
            handlePhrase(phrase)
        }
    }

    onFinalSpeech = { phrase ->
        text = phrase
        scheduleAutoRun(phrase.trim())
    }

    LaunchedEffect(permissionResultTick) {
        if (permissionResultTick > 0) {
            val phrase = pendingActionPhrase
            pendingActionPhrase = null
            if (phrase != null) handlePhrase(phrase, afterPermission = true)
        }
    }

    DisposableEffect(voice, speech) {
        onDispose {
            autoRunJob?.cancel()
            voice.stop()
            speech.shutdown()
        }
    }

    LaunchedEffect(api) {
        try {
            val commands = api.getCommands().filter { it.isActive }.map { it.wakeWord }
            suggestions = (ACTION_PHRASES + commands).distinct().take(8)
        } catch (_: Exception) {
            // Keep default action phrases.
        }
    }

    fun startVoice() {
        error = null
        cancelAutoRun()
        if (listening) {
            voice.stop()
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) voice.start() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun send() {
        cancelAutoRun()
        handlePhrase(text.trim())
    }

    OrionBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Привет, $userName", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                    Text("Чем помочь?", color = Mist, style = MaterialTheme.typography.bodyMedium)
                }
                StatusPill(if (settings.autoRun) "авто-режим" else "онлайн")
            }

            VoiceOrbButton(
                listening = listening,
                enabled = !loading,
                onClick = ::startVoice,
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
            )
            Text(
                text = when {
                    listening -> "Слушаю…"
                    autoRunCountdown >= 0 -> "Скажите команду — выполню сама"
                    else -> "Нажмите и скажите команду"
                },
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = if (settings.autoRun) {
                    "Без кнопки: пауза ${AssistantSettings.delayLabel(settings.autoRunDelayMs)} после речи"
                } else {
                    "Выполняю: открыть приложение, позвонить, будильник, фонарик…"
                },
                color = Mist,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
            )

            if (autoRunCountdown >= 0 && autoRunPhrase.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = Emerald.copy(alpha = 0.10f),
                    contentColor = Color.White,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Emerald.copy(alpha = 0.30f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Bolt, null, Modifier.size(17.dp), tint = Emerald)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Выполню через $autoRunCountdown сек.",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                "«$autoRunPhrase»",
                                color = Mist,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = ::cancelAutoRun) {
                            Icon(Icons.Default.Close, null, Modifier.size(14.dp), tint = Mist)
                            Spacer(Modifier.width(4.dp))
                            Text("Отмена", color = Mist)
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            OrionTextField(
                value = text,
                onValueChange = { text = it },
                label = "Или введите фразу",
                singleLine = false,
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            PrimaryButton(
                text = if (loading) "Помощник думает…" else if (settings.autoRun) "Выполнить сейчас" else "Отправить помощнику",
                onClick = ::send,
                loading = loading,
                enabled = text.isNotBlank(),
                icon = { Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(18.dp)) },
                modifier = Modifier.fillMaxWidth(),
            )

            if (error != null) {
                Spacer(Modifier.height(10.dp))
                ErrorBanner(error!!)
            }

            Spacer(Modifier.height(18.dp))
            Text(
                "БЫСТРЫЕ ФРАЗЫ",
                modifier = Modifier.align(Alignment.Start),
                color = Mist.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(suggestions) { phrase ->
                    AssistChip(
                        onClick = {
                            cancelAutoRun()
                            text = phrase
                            scheduleAutoRun(phrase)
                        },
                        label = { Text(phrase, maxLines = 1) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = Color.White.copy(alpha = 0.045f),
                            labelColor = Mist,
                        ),
                        border = AssistChipDefaults.assistChipBorder(
                            enabled = true,
                            borderColor = Color.White.copy(alpha = 0.10f),
                        ),
                    )
                }
            }

            answer?.let { result ->
                Spacer(Modifier.height(20.dp))
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(
                                when {
                                    result.confidence >= 90 && result.commandName != null -> "выполнено на телефоне"
                                    result.commandName != null -> "команда найдена"
                                    else -> "ответ помощника"
                                },
                            )
                            Spacer(Modifier.weight(1f))
                            Text("${result.confidence}%", color = Violet, style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("ВЫ СКАЗАЛИ", color = Mist.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
                        Text("«${result.input}»", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = Violet.copy(alpha = 0.10f),
                            contentColor = Color.White,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text("ОТВЕТ АССИСТЕНТА", color = Violet, style = MaterialTheme.typography.labelSmall)
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    result.response,
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { (result.confidence.coerceIn(0, 100)) / 100f },
                            modifier = Modifier.fillMaxWidth().height(5.dp),
                            color = Violet,
                            trackColor = Color.White.copy(alpha = 0.08f),
                        )
                        if (result.commandName != null || result.memoryKey != null) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                result.commandName?.let { "Команда: $it" }
                                    ?: "Память: ${result.memoryKey} — ${result.memoryValue}",
                                color = Mist,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { speech.speak(result.response) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            ) {
                                Icon(Icons.Default.VolumeUp, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Озвучить")
                            }
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(result.response))
                                    copied = true
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            ) {
                                Icon(Icons.Default.ContentCopy, null, Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (copied) "Готово" else "Копировать")
                            }
                        }
                    }
                }
            } ?: run {
                Spacer(Modifier.height(22.dp))
                Text(
                    "Нажмите микрофон и скажите «позвони маме» — помощник выполнит действие сам, без кнопки.",
                    color = Mist.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
