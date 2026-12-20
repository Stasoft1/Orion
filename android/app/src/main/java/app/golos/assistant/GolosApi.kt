package app.golos.assistant

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GolosApi(
    private val localDb: LocalAssistantDb,
    private val localServer: LocalApiServer,
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    @Volatile
    var baseUrl: String = LOCAL_DEVICE_URL
        private set

    @Volatile
    var apiKey: String = ""
        private set

    val isLocalMode: Boolean
        get() = isLocalUrl(baseUrl)

    val localApiEndpoint: String
        get() = "http://127.0.0.1:${localServer.boundPort}/api/v1/respond"

    val isLocalServerRunning: Boolean
        get() = localServer.isRunning

    fun hasLocalUsers(): Boolean = localDb.hasAnyUsers()

    fun configure(url: String, key: String) {
        baseUrl = normalizeBaseUrl(url)
        apiKey = key.trim()
    }

    private fun normalizeBaseUrl(value: String): String {
        val url = value.trim()
        if (isLocalUrl(url)) return LOCAL_DEVICE_URL
        val withScheme = if (!url.startsWith("http://") && !url.startsWith("https://")) {
            "https://$url"
        } else {
            url
        }
        return withScheme.trimEnd('/')
    }

    private fun requireLocalUserId(): String {
        return localDb.resolveUserIdByApiKey(apiKey)
            ?: throw ApiException("Сессия на телефоне устарела. Войдите снова.", 401)
    }

    private suspend fun request(
        method: String,
        path: String,
        payload: JSONObject? = null,
        authorized: Boolean = true,
    ): JSONObject = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) throw ApiException("Сначала укажите адрес сервера")
        if (authorized && apiKey.isBlank()) throw ApiException("API-ключ не найден. Войдите заново.", 401)

        val builder = Request.Builder()
            .url(baseUrl + path)
            .header("Accept", "application/json")

        if (authorized) builder.header("Authorization", "Bearer $apiKey")

        if (payload == null) {
            builder.method(method, null)
        } else {
            builder.method(method, payload.toString().toRequestBody(jsonMediaType))
        }

        client.newCall(builder.build()).execute().use { response ->
            val responseText = response.body?.string().orEmpty()
            val json = try {
                if (responseText.isBlank()) JSONObject() else JSONObject(responseText)
            } catch (_: Exception) {
                JSONObject()
            }

            if (!response.isSuccessful) {
                val fallback = if (responseText.isNotBlank()) responseText else "Ошибка сервера (${response.code})"
                val message = json.optString("message", json.optString("error", fallback))
                throw ApiException(message, response.code)
            }
            json
        }
    }

    suspend fun authenticate(
        serverUrl: String,
        mode: String,
        name: String,
        email: String,
        password: String,
    ): AuthSession = withContext(Dispatchers.IO) {
        baseUrl = normalizeBaseUrl(serverUrl)
        if (isLocalMode) {
            localServer.start()
            return@withContext localDb.authenticate(mode, name, email, password)
        }

        val payload = JSONObject()
            .put("mode", mode)
            .put("name", name)
            .put("email", email.trim())
            .put("password", password)

        val json = request("POST", "/api/v1/android/session", payload, authorized = false)
        val userJson = json.optJSONObject("user") ?: throw ApiException("Сервер вернул некорректный ответ")
        val key = json.optString("apiKey")
        if (key.isBlank()) throw ApiException("Сервер не вернул API-ключ")

        AuthSession(
            user = User(
                id = userJson.optString("id"),
                name = userJson.optString("name"),
                email = userJson.optString("email"),
            ),
            apiKey = key,
        )
    }

    suspend fun authenticateQuickStart(): AuthSession = withContext(Dispatchers.IO) {
        baseUrl = LOCAL_DEVICE_URL
        localServer.start()
        localDb.authenticateQuickStart()
    }

    suspend fun checkHealth(): JSONObject = withContext(Dispatchers.IO) {
        if (isLocalMode) {
            localServer.start()
            localDb.healthJson(localServer.boundPort)
        } else {
            request("GET", "/api/v1/health", authorized = false)
        }
    }

    suspend fun sendPhrase(text: String): AssistantAnswer = withContext(Dispatchers.IO) {
        val json = if (isLocalMode) {
            localDb.respondJson(requireLocalUserId(), text)
        } else {
            request("POST", "/api/v1/respond", JSONObject().put("text", text))
        }
        val command = json.optJSONObject("matchedCommand")
        val memory = json.optJSONObject("memory")
        val suggestionArray = json.optJSONArray("suggestions")
        val suggestions = buildList {
            if (suggestionArray != null) {
                for (index in 0 until suggestionArray.length()) add(suggestionArray.optString(index))
            }
        }
        AssistantAnswer(
            input = json.optString("input", text),
            response = json.optString("response"),
            commandName = command?.optString("name"),
            confidence = json.optInt("confidence"),
            memoryKey = memory?.optString("key"),
            memoryValue = memory?.optString("value"),
            suggestions = suggestions,
            commandId = command?.optString("id")?.takeIf { it.isNotBlank() },
        )
    }

    /** Command the phrase would match in local storage, used for per-command app bindings. */
    suspend fun matchedCommandId(text: String): String? = withContext(Dispatchers.IO) {
        if (!isLocalMode) return@withContext null
        val userId = localDb.resolveUserIdByApiKey(apiKey) ?: return@withContext null
        localDb.findMatchedCommandId(userId, text)
    }

    /** Non-suspending variant for the local (on-device) mode; SQLite lookup is fast. */
    fun matchedCommandIdOrNull(text: String): String? {
        if (!isLocalMode) return null
        val userId = localDb.resolveUserIdByApiKey(apiKey) ?: return null
        return localDb.findMatchedCommandId(userId, text)
    }

    suspend fun getCommands(): List<VoiceCommand> = withContext(Dispatchers.IO) {
        if (isLocalMode) {
            localDb.getCommands(requireLocalUserId(), includeInactive = true)
        } else {
            val json = request("GET", "/api/v1/commands?all=1")
            json.array("commands").map { VoiceCommand.fromJson(it) }
        }
    }

    suspend fun saveCommand(command: VoiceCommand): VoiceCommand = withContext(Dispatchers.IO) {
        if (isLocalMode) {
            localDb.saveCommand(requireLocalUserId(), command)
        } else {
            val creating = command.id.isBlank()
            val json = request(
                if (creating) "POST" else "PATCH",
                if (creating) "/api/v1/commands" else "/api/v1/commands/${command.id}",
                command.toJson(),
            )
            VoiceCommand.fromJson(json.optJSONObject("command") ?: json)
        }
    }

    suspend fun deleteCommand(id: String) = withContext(Dispatchers.IO) {
        if (isLocalMode) {
            localDb.deleteCommand(requireLocalUserId(), id)
        } else {
            request("DELETE", "/api/v1/commands/$id")
            Unit
        }
    }

    suspend fun getMemories(): List<MemoryEntry> = withContext(Dispatchers.IO) {
        if (isLocalMode) {
            localDb.getMemories(requireLocalUserId())
        } else {
            val json = request("GET", "/api/v1/memory")
            json.array("memory").map { MemoryEntry.fromJson(it) }
        }
    }

    suspend fun saveMemory(entry: MemoryEntry): MemoryEntry = withContext(Dispatchers.IO) {
        if (isLocalMode) {
            localDb.saveMemory(requireLocalUserId(), entry)
        } else {
            val creating = entry.id.isBlank()
            val json = request(
                if (creating) "POST" else "PATCH",
                if (creating) "/api/v1/memory" else "/api/v1/memory/${entry.id}",
                entry.toJson(),
            )
            MemoryEntry.fromJson(json.optJSONObject("memory") ?: json)
        }
    }

    suspend fun deleteMemory(id: String) = withContext(Dispatchers.IO) {
        if (isLocalMode) {
            localDb.deleteMemory(requireLocalUserId(), id)
        } else {
            request("DELETE", "/api/v1/memory/$id")
            Unit
        }
    }

    private fun JSONObject.array(name: String): List<JSONObject> {
        val array: JSONArray = optJSONArray(name) ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                array.optJSONObject(index)?.let(::add)
            }
        }
    }

    companion object {
        const val LOCAL_DEVICE_URL = "local://device"

        fun isLocalUrl(raw: String): Boolean {
            val v = raw.trim().lowercase()
            return v.isEmpty() || v == LOCAL_DEVICE_URL || v == "local" || v == "offline"
        }
    }
}
