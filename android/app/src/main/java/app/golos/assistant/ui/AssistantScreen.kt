package app.golos.assistant.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Timer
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.golos.assistant.AppBindingsStore
import app.golos.assistant.AssistantAnswer
import app.golos.assistant.DeviceActions
import app.golos.assistant.GolosApi
import app.golos.assistant.OrionBackgroundState
import app.golos.assistant.PendingVoiceExecution
import app.golos.assistant.SpeechOutput
import app.golos.assistant.VoiceController
import app.golos.assistant.VoiceExecutionGate
import app.golos.assistant.VoiceExecutionSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

import java.util.Locale

private val ACTION_PHRASES = listOf(
    "открой телефонную книгу", "позвони маме", "включи фонарик",
    "который час", "поставь будильник на 7:30", "найди погода москва",
)

@Composable
fun AssistantScreen(api: GolosApi, userName: String, voiceSettings: VoiceExecutionSettings) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val latestSettings by rememberUpdatedState(voiceSettings)
    val executionGate = remember { VoiceExecutionGate() }

    var text by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<AssistantAnswer?>(null) }
    var suggestions by remember { mutableStateOf(ACTION_PHRASES) }
    var loading by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var recognizing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    var pendingActionPhrase by remember { mutableStateOf<String?>(null) }
    var permissionResultReceived by remember { mutableStateOf(false) }
    var pendingExecution by remember { mutableStateOf<PendingVoiceExecution?>(null) }
    var remainingMillis by remember { mutableStateOf(0L) }
    var resumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var backgroundListening by remember { mutableStateOf(OrionBackgroundState.isRunning) }

    // The background service yields the microphone while this screen records,
    // so the two recognizers never contend (contention caused rapid beeping).
    DisposableEffect(Unit) {
        OrionBackgroundState.foregroundMicActive = false
        onDispose { OrionBackgroundState.foregroundMicActive = false }
    }

    LaunchedEffect(Unit) {
        while (true) {
            backgroundListening = OrionBackgroundState.isRunning
            delay(900)
        }
    }

    fun cancelAutoExecution() {
        executionGate.cancel()
        pendingExecution = null
        remainingMillis = 0L
    }

    val voice = remember(context, executionGate) {
        VoiceController(
            context = context,
            onText = { text = it },
            onListeningChange = { active ->
                listening = active
                recognizing = false
            },
            onError = {
                cancelAutoExecution()
                recognizing = false
                error = it
            },
            onSessionStarted = { sessionId ->
                executionGate.beginSession(sessionId)
                pendingExecution = null
                remainingMillis = 0L
                text = ""
                error = null
                recognizing = false
            },
            onSpeechEnded = { recognizing = true },
            onFinalResult = { sessionId, phrase ->
                recognizing = false
                if (resumed && !loading && pendingActionPhrase == null) {
                    executionGate.onFinalResult(
                        sessionId = sessionId,
                        text = phrase,
                        settings = latestSettings,
                        nowMillis = SystemClock.elapsedRealtime(),
                    )?.let {
                        remainingMillis = latestSettings.validated().pauseMillis
                        pendingExecution = it
                    }
                } else {
                    cancelAutoExecution()
                }
            },
        )
    }
    val speech = remember(context) { SpeechOutput(context) }

    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            speech.stop()
            OrionBackgroundState.foregroundMicActive = true
            voice.start()
        } else if (!granted) {
            error = "Без доступа к микрофону можно вводить команды текстом"
        }
    }
    val actionPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionResultReceived = true
    }

    fun launchBoundIfAny(phrase: String, commandId: String?): Boolean {
        if (commandId == null) return false
        val entry = AppBindingsStore(context).forCommand(commandId) ?: return false
        when (val outcome = DeviceActions.launchApp(context, entry)) {
            is DeviceActions.Outcome.Done -> {
                answer = AssistantAnswer(phrase, outcome.response, entry.label, 97, null, null, emptyList(), commandId)
                speech.speak(outcome.response)
            }
            is DeviceActions.Outcome.Failed -> {
                answer = AssistantAnswer(phrase, outcome.response, entry.label, 0, null, null, emptyList(), commandId)
            }
            else -> return false
        }
        return true
    }

    fun handlePhrase(phrase: String, afterPermission: Boolean = false) {
        if (phrase.isBlank() || loading || !resumed) return
        cancelAutoExecution()
        OrionBackgroundState.foregroundMicActive = false
        voice.stop()
        speech.stop()
        error = null
        copied = false

        if (launchBoundIfAny(phrase, api.matchedCommandIdOrNull(phrase))) return

        when (val outcome = DeviceActions.execute(context, phrase, allowPermissionRequest = !afterPermission)) {
            is DeviceActions.Outcome.Done -> {
                answer = AssistantAnswer(phrase, outcome.response, outcome.label, outcome.confidence, null, null, emptyList())
                speech.speak(outcome.response)
            }
            is DeviceActions.Outcome.Failed -> {
                answer = AssistantAnswer(phrase, outcome.response, "Действие не выполнено", 0, null, null, emptyList())
            }
            is DeviceActions.Outcome.NeedPermissions -> {
                pendingActionPhrase = phrase
                permissionResultReceived = false
                actionPermissionLauncher.launch(outcome.permissions.toTypedArray())
            }
            null -> scope.launch {
                loading = true
                try {
                    val result = api.sendPhrase(phrase)
                    answer = result
                    launchBoundIfAny(phrase, result.commandId)
                } catch (exception: Exception) {
                    error = exception.message ?: "Не удалось связаться с помощником"
                } finally {
                    loading = false
                }
            }
        }
    }

    LaunchedEffect(permissionResultReceived, resumed) {
        if (permissionResultReceived && resumed) {
            permissionResultReceived = false
            val phrase = pendingActionPhrase
            pendingActionPhrase = null
            if (phrase != null) handlePhrase(phrase, afterPermission = true)
        }
    }

    DisposableEffect(lifecycleOwner, voice, speech) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE -> {
                    resumed = false
                    cancelAutoExecution()
                    OrionBackgroundState.foregroundMicActive = false
                    voice.stop()
                    speech.stop()
                }
                Lifecycle.Event.ON_STOP -> {
                    pendingActionPhrase = null
                    permissionResultReceived = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            executionGate.cancel()
            voice.stop()
            speech.shutdown()
        }
    }

    LaunchedEffect(pendingExecution, voiceSettings.executeAfterPause, resumed) {
        val candidate = pendingExecution ?: return@LaunchedEffect
        if (!voiceSettings.executeAfterPause || !resumed) {
            cancelAutoExecution()
            return@LaunchedEffect
        }
        while (true) {
            val remaining = candidate.dueAtMillis - SystemClock.elapsedRealtime()
            remainingMillis = remaining.coerceAtLeast(0L)
            if (remaining <= 0) break
            delay(minOf(remaining, 100L))
        }
        if (!resumed || !latestSettings.executeAfterPause) {
            cancelAutoExecution()
            return@LaunchedEffect
        }
        val phrase = executionGate.consume(candidate.sessionId, SystemClock.elapsedRealtime())
        pendingExecution = null
        if (phrase != null) handlePhrase(phrase)
    }

    LaunchedEffect(api) {
        try {
            suggestions = (ACTION_PHRASES + api.getCommands().filter { it.isActive }.map { it.wakeWord }).distinct().take(8)
        } catch (_: Exception) { }
    }

    fun startVoice() {
        if (loading || pendingActionPhrase != null) return
        cancelAutoExecution()
        speech.stop()
        error = null
        if (listening || recognizing) {
            OrionBackgroundState.foregroundMicActive = false
            voice.stop()
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            // Tell the background service to stand down before grabbing the mic.
            OrionBackgroundState.foregroundMicActive = true
            voice.start()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun editText(value: String) {
        cancelAutoExecution()
        OrionBackgroundState.foregroundMicActive = false
        voice.stop()
        text = value
    }

    GolosBackground {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Привет, $userName", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                    Text("Чем помочь?", color = Mist, style = MaterialTheme.typography.bodyMedium)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusPill(if (api.isLocalMode) "на телефоне" else "онлайн")
                    if (backgroundListening) StatusPill("слушает в фоне")
                }
            }
            VoiceOrbButton(
                listening = listening && !recognizing,
                enabled = !loading && pendingActionPhrase == null,
                onClick = ::startVoice,
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
            )
            Text(
                when {
                    recognizing -> "Завершаю распознавание…"
                    listening -> "Слушаю… Нажмите ещё раз для отмены"
                    pendingExecution != null -> "Фраза распознана — готовлю действие"
                    else -> "Нажмите микрофон и скажите команду"
                },
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (voiceSettings.executeAfterPause) {
                    Icon(Icons.Default.Timer, null, tint = Emerald, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    if (voiceSettings.executeAfterPause) "Автовыполнение · пауза ${formatVoicePause(voiceSettings.pauseMillis)}"
                    else "Ручная отправка · автовыполнение доступно в «Настройках»",
                    color = if (voiceSettings.executeAfterPause) Emerald else Mist,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(18.dp))
            GolosTextField(
                value = text,
                onValueChange = ::editText,
                label = "Распознанная фраза или текст команды",
                singleLine = false,
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            pendingExecution?.let { candidate ->
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = Violet.copy(alpha = 0.16f), contentColor = Color.White,
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                val seconds = ((remainingMillis + 99L) / 100L) / 10.0
                                Text(
                                    "Выполню через ${String.format(Locale("ru"), "%.1f", seconds)} с",
                                    color = Color.White, fontWeight = FontWeight.Bold,
                                )
                                Text("«${candidate.text}»", color = Mist, maxLines = 2, style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { cancelAutoExecution(); voice.stop() }) {
                                Text("Отмена", color = Rose, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        LinearProgressIndicator(
                            progress = { (remainingMillis.toFloat() / voiceSettings.pauseMillis).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(), color = Violet, trackColor = Color.White.copy(alpha = 0.1f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            PrimaryButton(
                text = when {
                    loading -> "Помощник думает…"
                    pendingActionPhrase != null -> "Ожидаю разрешение Android…"
                    pendingExecution != null -> "Выполнить сейчас"
                    else -> "Отправить помощнику"
                },
                onClick = { handlePhrase(text.trim()) },
                loading = loading,
                enabled = text.isNotBlank() && pendingActionPhrase == null,
                icon = { Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(18.dp)) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (error != null) {
                Spacer(Modifier.height(10.dp))
                ErrorBanner(error!!)
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "БЫСТРЫЕ ФРАЗЫ · ОТПРАВЛЯЮТСЯ ВРУЧНУЮ",
                modifier = Modifier.align(Alignment.Start), color = Mist,
                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(suggestions) { phrase ->
                    AssistChip(
                        onClick = { editText(phrase) },
                        label = { Text(phrase, maxLines = 1) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = Color.White.copy(alpha = 0.045f), labelColor = Mist),
                        border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = Color.White.copy(alpha = 0.10f)),
                    )
                }
            }
            answer?.let { result ->
                Spacer(Modifier.height(20.dp))
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(if (result.confidence == 0) "ответ помощника" else "результат команды")
                            Spacer(Modifier.weight(1f))
                            Text("${result.confidence}%", color = Violet, style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("ВЫ СКАЗАЛИ", color = Mist, style = MaterialTheme.typography.labelSmall)
                        Text("«${result.input}»", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = Violet.copy(alpha = 0.10f), contentColor = Color.White,
                            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text("ОТВЕТ АССИСТЕНТА", color = Violet, style = MaterialTheme.typography.labelSmall)
                                Spacer(Modifier.height(5.dp))
                                Text(result.response, color = Color.White, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (result.commandName != null || result.memoryKey != null) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                result.commandName?.let { "Команда: $it" } ?: "Память: ${result.memoryKey} — ${result.memoryValue}",
                                color = Mist, style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { cancelAutoExecution(); voice.stop(); speech.speak(result.response) },
                                modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Озвучить")
                            }
                            OutlinedButton(
                                onClick = { clipboard.setText(AnnotatedString(result.response)); copied = true },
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
                    "Скажите «открой …», «позвони …», «поставь будильник …». При включённом автовыполнении кнопка «Отправить» не нужна.",
                    color = Mist, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                )
            }
        }
    }
}
