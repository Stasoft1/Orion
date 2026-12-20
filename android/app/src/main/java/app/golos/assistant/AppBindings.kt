package app.golos.assistant

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import org.json.JSONObject
import java.util.Locale

data class AppEntry(val label: String, val packageName: String) {
    fun toJson(): JSONObject = JSONObject().put("label", label).put("packageName", packageName)

    companion object {
        fun fromJson(json: JSONObject): AppEntry? {
            val pkg = json.optString("packageName")
            if (pkg.isBlank()) return null
            return AppEntry(json.optString("label", pkg), pkg)
        }
    }
}

/** Frequent command slots the user can point at a specific installed app. */
data class AppShortcut(
    val key: String,
    val title: String,
    val hint: String,
    val phrases: List<String>,
)

object AppShortcuts {
    val ALL: List<AppShortcut> = listOf(
        AppShortcut("music", "Музыка", "«включи музыку», «плеер», «плейлист»",
            listOf("включи музыку", "включи плеер", "включи плейлист", "музыка", "музыку", "плеер")),
        AppShortcut("maps", "Карты и навигатор", "«открой карты», «навигатор», «маршрут»",
            listOf("открой карты", "открой карту", "открой навигатор", "навигация", "навигацию", "навигатор", "маршрут", "карты", "карту")),
        AppShortcut("notes", "Заметки", "«запиши заметку», «открой заметки»",
            listOf("запиши заметку", "открой заметки", "заметки", "заметку", "заметка")),
        AppShortcut("reminders", "Напоминания и календарь", "«напомни», «календарь»",
            listOf("открой календарь", "календарь", "напоминание", "напоминания", "напомни")),
        AppShortcut("weather", "Погода", "«какая погода», «погода»",
            listOf("какая погода", "погода", "погоду")),
        AppShortcut("browser", "Браузер", "«открой браузер», «интернет»",
            listOf("открой браузер", "браузер", "интернет")),
        AppShortcut("messages", "Сообщения", "«открой сообщения», «чаты»",
            listOf("открой сообщения", "сообщения", "чаты", "мессенджер")),
    )

    fun byKey(key: String): AppShortcut? = ALL.firstOrNull { it.key == key }

    /** Commands handled elsewhere must never be hijacked by an app slot. */
    private val reserved = listOf(
        "позвони", "позвонить", "набери", "набрать", "вызови", "напиши", "написать",
        "отправь", "отправить", "смс", "найди", "поищи", "загугли", "погугли",
        "будильник", "таймер", "фонарик", "громче", "тише", "выключи звук",
        "включи звук", "который час", "сколько времени", "заряд батареи",
    )

    fun match(rawPhrase: String): AppShortcut? {
        val text = normalize(rawPhrase)
        if (text.isEmpty() || reserved.any { text.contains(it) }) return null

        val candidates = ALL.flatMap { shortcut -> shortcut.phrases.map { shortcut to it } }
            .sortedByDescending { (_, phrase) -> phrase.length }
        for ((shortcut, phrase) in candidates) {
            val index = text.indexOf(phrase)
            if (index < 0) continue
            val boundaryBefore = index == 0 || text[index - 1] == ' '
            val end = index + phrase.length
            val boundaryAfter = end == text.length || text[end] == ' '
            if (boundaryBefore && boundaryAfter) return shortcut
        }
        return null
    }

    fun normalize(value: String): String =
        value.lowercase(Locale.forLanguageTag("ru"))
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}

/** Stores which installed app backs each slot and each user command. */
class AppBindingsStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("orion_app_bindings", Context.MODE_PRIVATE)

    fun setGlobal(key: String, entry: AppEntry?) {
        preferences.edit {
            if (entry == null) remove("global_$key") else putString("global_$key", entry.toJson().toString())
        }
    }

    fun global(key: String): AppEntry? = read("global_$key")

    fun setForCommand(commandId: String, entry: AppEntry?) {
        preferences.edit {
            if (entry == null) remove("cmd_$commandId") else putString("cmd_$commandId", entry.toJson().toString())
        }
    }

    fun forCommand(commandId: String): AppEntry? = read("cmd_$commandId")

    private fun read(storageKey: String): AppEntry? = preferences.getString(storageKey, null)?.let { raw ->
        runCatching { AppEntry.fromJson(JSONObject(raw)) }.getOrNull()
    }
}

object InstalledApps {
    fun launchable(context: Context): List<AppEntry> {
        val packageManager = context.packageManager
        val self = context.packageName
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return try {
            packageManager.queryIntentActivities(intent, 0).asSequence()
                .mapNotNull { info ->
                    val pkg = info.activityInfo.packageName
                    val label = info.loadLabel(packageManager).toString().trim()
                    if (pkg.isBlank() || pkg == self || label.isEmpty()) null else AppEntry(label, pkg)
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase(Locale.forLanguageTag("ru")) }
                .toList()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
