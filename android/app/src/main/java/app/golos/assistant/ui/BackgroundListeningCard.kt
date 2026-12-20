package app.golos.assistant.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.golos.assistant.WakeWordService

@Composable
fun BackgroundListeningCard(
    enabled: Boolean,
    running: Boolean,
    backgroundNotice: String?,
    voiceConfirmation: Boolean,
    onVoiceConfirmationChange: (Boolean) -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            if (backgroundNotice != null) {
                Surface(
                    color = Color(0xFFFDA4AF).copy(alpha = 0.12f),
                    contentColor = Color(0xFFFDA4AF),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(backgroundNotice, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(10.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Hearing, null, tint = Violet, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Слушать «${WakeWordService.DISPLAY_PHRASE}» в фоне", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text(
                        when {
                            enabled && running -> "Служба работает · ждёт активацию"
                            enabled -> "Включено · служба запускается при открытии Ориона"
                            else -> "Выключено · микрофон только по нажатию"
                        },
                        color = if (enabled) Emerald else Mist,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = VioletDeep,
                    ),
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "Произнесите «${WakeWordService.DISPLAY_PHRASE}», затем команду — или одной фразой: «${WakeWordService.DISPLAY_PHRASE}, позвони маме».",
                color = Mist,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Пока служба включена, в панели уведомлений отображается «Орион слушает» с кнопкой «Остановить».",
                color = Mist,
                style = MaterialTheme.typography.bodySmall,
            )

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Голосовые подтверждения", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Выключено — служба молчит. Рекомендуем: фраза «Слушаю» слышалась микрофоном и создавала звуковые циклы.",
                        color = Mist,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = voiceConfirmation,
                    onCheckedChange = onVoiceConfirmationChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = VioletDeep,
                    ),
                )
            }

            Spacer(Modifier.height(12.dp))
            Surface(
                color = Color(0xFFFFBE76).copy(alpha = 0.10f),
                contentColor = Color(0xFFFFD6A5),
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        "Что важно знать",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "• Активация распознаётся системным сервисом речи (у многих устройств это онлайн-сервис), поэтому нужен интернет и он может ошибаться.\n" +
                            "• Сам распознаватель Android издаёт короткий сигнал при каждом запуске — это нормально; служба делает перезапуски редко.\n" +
                            "• Микрофон активен всё время работы службы; батарея расходуется быстрее.\n" +
                            "• На Android 14+ система может приостановить микрофон, когда Орион свёрнут. Откройте приложение — служба продолжит работу.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}
