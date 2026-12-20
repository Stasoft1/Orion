package app.golos.assistant.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun GolosBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Ink, InkSoft, Ink))),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val grid = 56.dp.toPx()
            val gridColor = Color.White.copy(alpha = 0.025f)
            var x = 0f
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f)
                x += grid
            }
            var y = 0f
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f)
                y += grid
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(VioletDeep.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.12f),
                    radius = size.width * 0.8f,
                ),
                radius = size.width * 0.8f,
                center = Offset(size.width * 0.12f, size.height * 0.12f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Cyan.copy(alpha = 0.08f), Color.Transparent),
                    center = Offset(size.width * 0.95f, size.height * 0.65f),
                    radius = size.width * 0.7f,
                ),
                radius = size.width * 0.7f,
                center = Offset(size.width * 0.95f, size.height * 0.65f),
            )
        }
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.045f)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
        content = content,
    )
}

@Composable
fun AppLogo(size: Dp = 52.dp, showName: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.size(size)) {
            val radius = this.size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFFE9D5FF), Violet, VioletDeep),
                    center = Offset(this.size.width * 0.34f, this.size.height * 0.28f),
                    radius = radius * 1.25f,
                ),
                radius = radius,
                center = center,
            )
            drawCircle(Color.White.copy(alpha = 0.22f), radius * 0.78f, center, style = Stroke(1.5f))
            val barWidth = radius * 0.12f
            val heights = listOf(0.42f, 0.72f, 1f, 0.58f)
            heights.forEachIndexed { index, fraction ->
                val barHeight = radius * fraction
                val left = center.x - radius * 0.42f + index * radius * 0.28f
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(left, center.y - barHeight / 2f),
                    size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f),
                )
            }
        }
        if (showName) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = "орион.",
                color = Color.White,
                fontSize = 23.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

@Composable
fun StatusPill(text: String, active: Boolean = true, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (active) Emerald.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.06f))
            .border(1.dp, if (active) Emerald.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (active) Emerald else Mist),
        )
        Spacer(Modifier.width(6.dp))
        Text(text, color = if (active) Emerald else Mist, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun VoiceOrbButton(
    listening: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(if (listening) 650 else 1800), RepeatMode.Reverse),
        label = "pulse",
    )
    val float by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Reverse),
        label = "float",
    )

    Box(modifier = modifier.size(176.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = Violet.copy(alpha = if (listening) 0.24f else 0.10f),
                radius = size.minDimension * 0.47f * pulse,
                style = Stroke(2.dp.toPx()),
            )
            drawCircle(
                color = Cyan.copy(alpha = 0.10f),
                radius = size.minDimension * 0.40f * (2f - pulse),
                style = Stroke(1.dp.toPx()),
            )
        }
        Box(
            modifier = Modifier
                .size(112.dp)
                .scale(if (listening) pulse else 1f + float * 0.025f)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color.White, Color(0xFFE9D5FF), Violet, VioletDeep, Color(0xFF2E1065)),
                        center = Offset(70f, 55f),
                        radius = 150f,
                    ),
                )
                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = if (listening) "Остановить запись" else "Говорить",
                tint = Color.White,
                modifier = Modifier.size(38.dp),
            )
        }
    }
}

@Composable
fun GolosTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = singleLine,
        minLines = minLines,
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = Violet,
            unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
            focusedLabelColor = Violet,
            unfocusedLabelColor = Mist,
            cursorColor = Violet,
        ),
    )
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(50.dp),
        enabled = enabled && !loading,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Violet,
            contentColor = Color.White,
            disabledContainerColor = Violet.copy(alpha = 0.35f),
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            Spacer(Modifier.width(9.dp))
        } else if (icon != null) {
            icon()
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(13.dp),
        color = Rose.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, Rose.copy(alpha = 0.28f)),
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(12.dp),
            color = Rose,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
fun EmptyState(title: String, description: String, icon: @Composable () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Violet.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) { icon() }
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(5.dp))
            Text(description, color = Mist, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String = "Удалить",
    loading: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Mist,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !loading) {
                if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Text(confirmText, color = Rose, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !loading) { Text("Отмена", color = Mist) }
        },
    )
}
