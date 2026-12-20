package app.golos.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.golos.assistant.GolosApi

data class AuthRequest(
    val serverUrl: String,
    val mode: String,
    val name: String,
    val email: String,
    val password: String,
)

@Composable
fun AuthScreen(
    initialBaseUrl: String,
    hasLocalUsers: Boolean,
    loading: Boolean,
    error: String?,
    onAuthenticate: (AuthRequest) -> Unit,
    onQuickStart: () -> Unit,
) {
    val initiallyLocal = GolosApi.isLocalUrl(initialBaseUrl)
    var useExternalServer by remember { mutableStateOf(!initiallyLocal) }
    var serverUrl by remember {
        mutableStateOf(if (initiallyLocal) "https://" else initialBaseUrl)
    }
    var mode by remember { mutableStateOf(if (hasLocalUsers) "login" else "signup") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val effectiveUrl = if (useExternalServer) serverUrl.trim() else GolosApi.LOCAL_DEVICE_URL
    val canSubmit = (!useExternalServer || serverUrl.length > 8) &&
        email.isNotBlank() &&
        password.length >= 6 &&
        (mode == "login" || name.trim().length >= 2)

    GolosBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(10.dp))
            AppLogo(size = 58.dp)
            Spacer(Modifier.height(16.dp))
            StatusPill(if (useExternalServer) "ПОДКЛЮЧЕНИЕ К СЕРВЕРУ" else "АВТОНОМНО НА ТЕЛЕФОНЕ · ОТКРЫТЫЙ API")
            Spacer(Modifier.height(14.dp))
            Text(
                text = if (mode == "login") "Вход в Орион" else "Создайте своего помощника",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (useExternalServer) {
                    "Подключите свой развёрнутый сервер «Орион»."
                } else {
                    "Работает прямо на телефоне — внешний адрес сервера не требуется."
                },
                color = Mist,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(18.dp))

            if (!useExternalServer) {
                PrimaryButton(
                    text = "Быстрый старт в 1 нажатие",
                    loading = loading,
                    onClick = onQuickStart,
                    icon = { Icon(Icons.Default.Bolt, null, Modifier.size(19.dp)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Мгновенно создаст локальный профиль с готовыми командами, памятью и API-ключом",
                    color = Mist.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        "РЕЖИМ РАБОТЫ",
                        color = Mist.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(13.dp))
                            .padding(4.dp),
                    ) {
                        listOf(false to "На телефоне", true to "Свой сервер").forEach { (external, label) ->
                            val selected = useExternalServer == external
                            TextButton(
                                onClick = { useExternalServer = external },
                                enabled = !loading,
                                modifier = Modifier
                                    .weight(1f)
                                    .background(
                                        if (selected) Violet.copy(alpha = 0.22f) else Color.Transparent,
                                        RoundedCornerShape(10.dp),
                                    ),
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = if (selected) Color.White else Mist,
                                ),
                            ) {
                                Icon(
                                    if (external) Icons.Default.Language else Icons.Default.PhoneAndroid,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(label, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (!useExternalServer) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Emerald.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .border(1.dp, Emerald.copy(alpha = 0.24f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "База SQLite и открытый API (127.0.0.1:8765) запускаются прямо на вашем телефоне.",
                                color = Emerald,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    } else {
                        Spacer(Modifier.height(12.dp))
                        GolosTextField(
                            value = serverUrl,
                            onValueChange = { serverUrl = it },
                            label = "Адрес вашего сервера (https://...)",
                            leadingIcon = { Icon(Icons.Default.Language, null, tint = Mist) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            enabled = !loading,
                        )
                        Text(
                            "Например: http://192.168.1.10:3000 (ПК в одной Wi‑Fi сети) или ваш HTTPS-домен",
                            modifier = Modifier.padding(top = 5.dp),
                            color = Mist.copy(alpha = 0.65f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(13.dp))
                            .padding(4.dp),
                    ) {
                        listOf("signup" to "Регистрация", "login" to "Вход").forEach { (value, label) ->
                            val selected = mode == value
                            TextButton(
                                onClick = { mode = value },
                                enabled = !loading,
                                modifier = Modifier
                                    .weight(1f)
                                    .background(
                                        if (selected) Color.White.copy(alpha = 0.09f) else Color.Transparent,
                                        RoundedCornerShape(10.dp),
                                    ),
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = if (selected) Color.White else Mist,
                                ),
                            ) {
                                Text(label, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (mode == "signup") {
                        Spacer(Modifier.height(12.dp))
                        GolosTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = "Как к вам обращаться",
                            leadingIcon = { Icon(Icons.Default.Person, null, tint = Mist) },
                            enabled = !loading,
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    GolosTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = "Email",
                        leadingIcon = { Icon(Icons.Default.Email, null, tint = Mist) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        enabled = !loading,
                    )
                    Spacer(Modifier.height(10.dp))
                    GolosTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Пароль (минимум 6 символов)",
                        leadingIcon = { Icon(Icons.Default.Lock, null, tint = Mist) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Показать пароль",
                                    tint = Mist,
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        enabled = !loading,
                    )

                    if (error != null) {
                        Spacer(Modifier.height(12.dp))
                        ErrorBanner(error)
                    }

                    Spacer(Modifier.height(18.dp))
                    OutlinedButton(
                        onClick = {
                            onAuthenticate(AuthRequest(effectiveUrl, mode, name.trim(), email.trim(), password))
                        },
                        enabled = !loading && canSubmit,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (useExternalServer) Violet else Color.White.copy(alpha = 0.06f),
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Text(
                            if (loading) "Подождите…" else if (mode == "login") "Войти по email" else "Создать аккаунт",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "Все данные и API-ключ хранятся приватно на вашем устройстве. Другие приложения на телефоне могут обращаться к помощнику по открытому API.",
                color = Mist.copy(alpha = 0.65f),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}
