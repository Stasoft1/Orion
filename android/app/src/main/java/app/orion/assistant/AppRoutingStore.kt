package app.orion.assistant

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** App choices are private to this phone. No package names are sent to the server. */
data class AppSelection(val packageName: String, val label: String)

data class AppShortcutSlot(
    val id: String,
    val title: String,
    val examples: String,
    val aliases: List<String>,
)

class AppRoutingStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "orion_app_routing",
        Context.MODE_PRIVATE,
    )

    fun shortcutSelection(slotId: String): AppSelection? =
        preferences.getString(shortcutKey(slotId), null)?.let(::decodeSelection)

    fun allShortcutSelections(): Map<String, AppSelection> = buildMap {
        SHORTCUT_SLOTS.forEach { slot ->
            shortcutSelection(slot.id)?.let { put(slot.id, it) }
        }
    }

    fun setShortcutSelection(slotId: String, selection: AppSelection?) {
        preferences.edit {
            if (selection == null) remove(shortcutKey(slotId))
            else putString(shortcutKey(slotId), encodeSelection(selection))
        }
    }

    fun commandSelection(commandId: String): AppSelection? {
        if (commandId.isBlank()) return null
        return preferences.getString(commandKey(commandId), null)?.let(::decodeSelection)
    }

    fun setCommandSelection(command: VoiceCommand, selection: AppSelection?) {
        if (command.id.isBlank()) return
        preferences.edit {
            val key = commandKey(command.id)
            if (selection == null) {
                remove(key)
            } else {
                putString(
                    key,
                    JSONObject()
                        .put("package", selection.packageName)
                        .put("label", selection.label)
                        .put("name", command.name)
                        .put("wakeWord", command.wakeWord)
                        .put("keywords", JSONArray(command.keywords))
                        .toString(),
                )
            }
        }
    }

    fun removeCommandSelection(commandId: String) {
        if (commandId.isBlank()) return
        preferences.edit { remove(commandKey(commandId)) }
    }

    /** Per-command app choice wins; common shortcut aliases are checked afterwards. */
    fun resolve(text: String): AppSelection? =
        resolveCommandSelection(text) ?: resolveShortcut(text)

    fun resolveShortcut(text: String): AppSelection? {
        val phrase = normalize(text)
        if (phrase.isBlank()) return null

        for (slot in SHORTCUT_SLOTS) {
            val choice = shortcutSelection(slot.id) ?: continue
            if (slot.aliases.any { alias -> matchesPhrase(phrase, normalize(alias)) }) return choice
        }
        return null
    }

    private fun resolveCommandSelection(text: String): AppSelection? {
        val phrase = normalize(text)
        if (phrase.isBlank()) return null

        val candidates = preferences.all.entries.mapNotNull { (key, raw) ->
            if (!key.startsWith(COMMAND_PREFIX) || raw !is String) return@mapNotNull null
            try {
                JSONObject(raw)
            } catch (_: Exception) {
                null
            }
        }.sortedByDescending { json ->
            maxOf(
                normalize(json.optString("wakeWord")).length,
                normalize(json.optString("name")).length,
            )
        }

        for (json in candidates) {
            val phrases = buildList {
                add(json.optString("wakeWord"))
                add(json.optString("name"))
                val keywords = json.optJSONArray("keywords")
                if (keywords != null) {
                    for (index in 0 until keywords.length()) add(keywords.optString(index))
                }
            }.map(::normalize).filter { it.length >= 3 }

            if (phrases.any { matchesPhrase(phrase, it) }) {
                return decodeSelection(json)
            }
        }
        return null
    }

    private fun encodeSelection(selection: AppSelection) = JSONObject()
        .put("package", selection.packageName)
        .put("label", selection.label)
        .toString()

    private fun decodeSelection(encoded: String): AppSelection? = try {
        decodeSelection(JSONObject(encoded))
    } catch (_: Exception) {
        null
    }

    private fun decodeSelection(json: JSONObject): AppSelection? {
        val packageName = json.optString("package").trim()
        val label = json.optString("label").trim()
        if (packageName.isBlank() || label.isBlank()) return null
        return AppSelection(packageName, label)
    }

    private fun matchesPhrase(input: String, key: String): Boolean {
        if (input == key) return true
        if (input.startsWith("$key ")) return true
        if (input.contains(" $key ")) return true
        if (input.endsWith(" $key")) return true
        return false
    }

    private fun normalize(value: String): String = value
        .lowercase(Locale("ru"))
        .replace('ё', 'е')
        .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun shortcutKey(id: String) = "shortcut.$id"
    private fun commandKey(id: String) = COMMAND_PREFIX + id

    companion object {
        private const val COMMAND_PREFIX = "command."

        val SHORTCUT_SLOTS = listOf(
            AppShortcutSlot(
                id = "maps",
                title = "Карты / Навигатор",
                examples = "«Открой карты», «Открой навигатор»",
                aliases = listOf("открой карты", "открой карту", "открой навигатор", "открой навигацию", "запусти карты", "запусти навигатор"),
            ),
            AppShortcutSlot(
                id = "music",
                title = "Музыка",
                examples = "«Открой музыку», «Включи музыку»",
                aliases = listOf("открой музыку", "включи музыку", "запусти музыку", "открой плеер", "включи плеер"),
            ),
            AppShortcutSlot(
                id = "calendar",
                title = "Календарь",
                examples = "«Открой календарь», «Открой события»",
                aliases = listOf("открой календарь", "запусти календарь", "открой события"),
            ),
            AppShortcutSlot(
                id = "reminders",
                title = "Задачи / Напоминания",
                examples = "«Открой напоминания», «Открой задачи»",
                aliases = listOf("открой напоминания", "открой напоминание", "открой задачи", "открой список задач"),
            ),
            AppShortcutSlot(
                id = "notes",
                title = "Заметки",
                examples = "«Открой заметки», «Открой блокнот»",
                aliases = listOf("открой заметки", "открой заметку", "открой блокнот"),
            ),
            AppShortcutSlot(
                id = "messages",
                title = "Сообщения",
                examples = "«Открой сообщения», «Открой SMS»",
                aliases = listOf("открой сообщения", "открой смс", "открой sms"),
            ),
            AppShortcutSlot(
                id = "browser",
                title = "Браузер",
                examples = "«Открой браузер», «Открой интернет»",
                aliases = listOf("открой браузер", "запусти браузер", "открой интернет"),
            ),
        )
    }
}
