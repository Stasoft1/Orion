package app.golos.assistant

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import org.json.JSONObject

class AssistantBridgeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val db = LocalAssistantDb(this)
        val rawKey = intent?.getStringExtra("api_key")
            ?: intent?.getStringExtra("authorization")?.removePrefix("Bearer ")?.trim()
        val text = intent?.getStringExtra("text").orEmpty().trim()

        val userId = db.resolveUserIdByApiKey(rawKey)
        if (userId == null) {
            val err = Intent().apply {
                putExtra("ok", false)
                putExtra("error", "unauthorized")
                putExtra("message", "Передайте действительный api_key")
            }
            setResult(RESULT_CANCELED, err)
            finish()
            return
        }

        if (text.isBlank()) {
            val err = Intent().apply {
                putExtra("ok", false)
                putExtra("error", "bad_request")
                putExtra("message", "Передайте поле text")
            }
            setResult(RESULT_CANCELED, err)
            finish()
            return
        }

        try {
            val json = db.respondJson(userId, text)
            val result = Intent().apply {
                putExtra("ok", true)
                putExtra("response", json.optString("response"))
                putExtra("confidence", json.optInt("confidence"))
                putExtra("matched_command", json.optJSONObject("matchedCommand")?.optString("name"))
                putExtra("json", json.toString())
            }
            setResult(RESULT_OK, result)
        } catch (error: Exception) {
            val fallback = JSONObject().put("ok", false).put("error", error.message ?: "error")
            val result = Intent().apply {
                putExtra("ok", false)
                putExtra("error", error.message ?: "error")
                putExtra("json", fallback.toString())
            }
            setResult(RESULT_CANCELED, result)
        }
        finish()
    }
}
