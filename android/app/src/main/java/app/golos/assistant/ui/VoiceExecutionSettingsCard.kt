package app.golos.assistant.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.golos.assistant.VoiceExecutionSettings

fun formatVoicePause(millis: Long): String =
    if (millis % 1000L == 0L) "${millis / 1000} с" else "${millis / 1000},${(millis % 1000) / 100} с"

@Composable
fun VoiceExecutionSettingsCard(
    settings: VoiceExecutionSettings,
    onChange: (VoiceExecutionSettings) -> Unit,
) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Timer, null, tint = Violet, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Выполнять после паузы", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (settings.executeAfterPause) "Включено · без кнопки «Отправить»" else "Выключено · отправка вручную",
                        color = if (settings.executeAfterPause) Emerald else Mist,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = settings.executeAfterPause,
                    onCheckedChange = { onChange(settings.copy(executeAfterPause = it)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = VioletDeep,
                    ),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Нажмите микрофон, скажите «позвони маме» и закончите фразу. После окончательного распознавания начнётся обратный отсчёт — команда выполнится сама. До запуска её можно отменить.",
                color = Mist,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(14.dp))
            Text("Пауза перед выполнением", color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VoiceExecutionSettings.PAUSE_OPTIONS.forEach { millis ->
                    FilterChip(
                        selected = settings.pauseMillis == millis,
                        enabled = settings.executeAfterPause,
                        onClick = { onChange(settings.copy(pauseMillis = millis)) },
                        label = { Text(formatVoicePause(millis)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Violet.copy(alpha = 0.25f),
                            selectedLabelColor = Color.White,
                            labelColor = Mist,
                            disabledLabelColor = Mist.copy(alpha = 0.6f),
                        ),
                    )
                }
            }
            Text(
                "Только голосовой ввод на открытом экране ассистента. Ввод с клавиатуры и быстрые фразы не запускаются автоматически. Фонового прослушивания нет.",
                color = Mist,
                style = MaterialTheme.typography.bodySmall,
            )
            if (settings.executeAfterPause) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = Color(0xFFFFBE76).copy(alpha = 0.10f),
                    contentColor = Color(0xFFFFD6A5),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(
                        "Внимание: звонки тоже выполняются после паузы, если дано разрешение «Телефон». Для отмены нажмите «Отмена» во время отсчёта. Выключенный переключатель возвращает ручную отправку.",
                        Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}
