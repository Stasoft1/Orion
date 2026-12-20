package app.golos.assistant

import org.json.JSONArray
import org.json.JSONObject

data class User(
    val id: String,
    val name: String,
    val email: String,
)

data class AuthSession(
    val user: User,
    val apiKey: String,
)

data class StoredSession(
    val baseUrl: String,
    val apiKey: String,
    val user: User,
)

data class VoiceCommand(
    val id: String = "",
    val name: String,
    val wakeWord: String,
    val keywords: List<String> = emptyList(),
    val category: String = "Другое",
    val response: String,
    val isActive: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("wakeWord", wakeWord)
        .put("keywords", JSONArray(keywords))
        .put("category", category)
        .put("response", response)
        .put("isActive", isActive)

    companion object {
        fun fromJson(json: JSONObject): VoiceCommand {
            val keywordArray = json.optJSONArray("keywords")
            val keywords = buildList {
                if (keywordArray != null) {
                    for (index in 0 until keywordArray.length()) {
                        add(keywordArray.optString(index))
                    }
                }
            }
            return VoiceCommand(
                id = json.optString("id"),
                name = json.optString("name"),
                wakeWord = json.optString("wakeWord"),
                keywords = keywords,
                category = json.optString("category", "Другое"),
                response = json.optString("response"),
                isActive = json.optBoolean("isActive", true),
            )
        }
    }
}

data class MemoryEntry(
    val id: String = "",
    val key: String,
    val value: String,
    val note: String = "",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("key", key)
        .put("value", value)
        .put("note", note)

    companion object {
        fun fromJson(json: JSONObject): MemoryEntry = MemoryEntry(
            id = json.optString("id"),
            key = json.optString("key"),
            value = json.optString("value"),
            note = json.optString("note"),
        )
    }
}

data class AssistantAnswer(
    val input: String,
    val response: String,
    val commandName: String?,
    val confidence: Int,
    val memoryKey: String?,
    val memoryValue: String?,
    val suggestions: List<String>,
    val commandId: String? = null,
)

class ApiException(message: String, val statusCode: Int = 0) : Exception(message)
