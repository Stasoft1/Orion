package app.golos.assistant

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class LocalAssistantDb(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "golos_local.db", null, 1) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE users (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                email TEXT NOT NULL UNIQUE,
                password_hash TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE api_keys (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                name TEXT NOT NULL,
                key_hash TEXT NOT NULL UNIQUE,
                key_secret TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE commands (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                name TEXT NOT NULL,
                wake_word TEXT NOT NULL,
                keywords_json TEXT NOT NULL,
                category TEXT NOT NULL,
                response TEXT NOT NULL,
                is_active INTEGER NOT NULL DEFAULT 1,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE memories (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                mem_key TEXT NOT NULL,
                mem_value TEXT NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                UNIQUE(user_id, mem_key)
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    @Synchronized
    fun authenticate(mode: String, name: String, email: String, password: String): AuthSession {
        val cleanEmail = email.trim().lowercase()
        val cleanName = name.trim()

        if (!EMAIL_REGEX.matches(cleanEmail)) {
            throw ApiException("Введите корректный email.", 400)
        }
        if (password.length < 6) {
            throw ApiException("Пароль должен быть не короче 6 символов.", 400)
        }

        val db = writableDatabase
        val user: User
        if (mode == "signup") {
            if (cleanName.length < 2) {
                throw ApiException("Введите имя (минимум 2 символа).", 400)
            }
            if (findUserByEmail(db, cleanEmail) != null) {
                throw ApiException("Пользователь с таким email уже зарегистрирован.", 409)
            }
            val userId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val values = ContentValues().apply {
                put("id", userId)
                put("name", cleanName)
                put("email", cleanEmail)
                put("password_hash", hashPassword(password))
                put("created_at", now)
            }
            db.insertOrThrow("users", null, values)
            user = User(id = userId, name = cleanName, email = cleanEmail)
            seedDefaults(db, userId, cleanName)
        } else {
            val stored = findUserByEmail(db, cleanEmail)
                ?: throw ApiException("Аккаунт не найден на телефоне. Переключитесь на «Регистрация» или нажмите «Быстрый старт».", 401)
            if (!verifyPassword(password, stored.second)) {
                throw ApiException("Неверный email или пароль.", 401)
            }
            user = stored.first
        }

        val apiKey = getOrCreateApiKey(db, user.id)
        return AuthSession(user = user, apiKey = apiKey)
    }

    @Synchronized
    fun authenticateQuickStart(): AuthSession {
        val db = writableDatabase
        val defaultEmail = "owner@golos.local"
        val existing = findUserByEmail(db, defaultEmail)
        val user = if (existing != null) {
            existing.first
        } else {
            val userId = UUID.randomUUID().toString()
            val userName = "Владелец"
            val values = ContentValues().apply {
                put("id", userId)
                put("name", userName)
                put("email", defaultEmail)
                put("password_hash", hashPassword("golos123"))
                put("created_at", System.currentTimeMillis())
            }
            db.insertOrThrow("users", null, values)
            seedDefaults(db, userId, userName)
            User(id = userId, name = userName, email = defaultEmail)
        }
        val apiKey = getOrCreateApiKey(db, user.id)
        return AuthSession(user = user, apiKey = apiKey)
    }

    @Synchronized
    fun hasAnyUsers(): Boolean {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM users", null).use { cursor ->
            return cursor.moveToFirst() && cursor.getInt(0) > 0
        }
    }

    @Synchronized
    fun resolveUserIdByApiKey(rawKey: String?): String? {
        val secret = rawKey?.trim().orEmpty()
        if (secret.isBlank()) return null
        val keyHash = sha256Hex(secret)
        readableDatabase.rawQuery(
            "SELECT user_id FROM api_keys WHERE key_hash = ? LIMIT 1",
            arrayOf(keyHash),
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    @Synchronized
    fun getCommands(userId: String, includeInactive: Boolean = true): List<VoiceCommand> {
        val sql = if (includeInactive) {
            "SELECT id, name, wake_word, keywords_json, category, response, is_active FROM commands WHERE user_id = ? ORDER BY created_at DESC"
        } else {
            "SELECT id, name, wake_word, keywords_json, category, response, is_active FROM commands WHERE user_id = ? AND is_active = 1 ORDER BY created_at DESC"
        }
        val result = mutableListOf<VoiceCommand>()
        readableDatabase.rawQuery(sql, arrayOf(userId)).use { cursor ->
            while (cursor.moveToNext()) {
                val kwArray = try {
                    JSONArray(cursor.getString(3))
                } catch (_: Exception) {
                    JSONArray()
                }
                val keywords = buildList {
                    for (idx in 0 until kwArray.length()) {
                        val item = kwArray.optString(idx).trim()
                        if (item.isNotEmpty()) add(item)
                    }
                }
                result.add(
                    VoiceCommand(
                        id = cursor.getString(0),
                        name = cursor.getString(1),
                        wakeWord = cursor.getString(2),
                        keywords = keywords,
                        category = cursor.getString(4),
                        response = cursor.getString(5),
                        isActive = cursor.getInt(6) != 0,
                    ),
                )
            }
        }
        return result
    }

    @Synchronized
    fun saveCommand(userId: String, command: VoiceCommand): VoiceCommand {
        val name = command.name.trim()
        val wakeWord = command.wakeWord.trim()
        val responseText = command.response.trim()
        val category = command.category.trim().ifBlank { "Другое" }
        val keywords = command.keywords.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            .ifEmpty { listOf(wakeWord) }

        if (name.length < 2 || wakeWord.length < 2 || responseText.length < 3) {
            throw ApiException("Заполните название, фразу пробуждения и ответ.", 400)
        }

        val db = writableDatabase
        val now = System.currentTimeMillis()
        val id = command.id.ifBlank { UUID.randomUUID().toString() }

        val values = ContentValues().apply {
            put("name", name)
            put("wake_word", wakeWord)
            put("keywords_json", JSONArray(keywords).toString())
            put("category", category)
            put("response", responseText)
            put("is_active", if (command.isActive) 1 else 0)
            put("updated_at", now)
        }

        if (command.id.isBlank()) {
            values.put("id", id)
            values.put("user_id", userId)
            values.put("created_at", now)
            db.insertOrThrow("commands", null, values)
        } else {
            val updated = db.update(
                "commands",
                values,
                "id = ? AND user_id = ?",
                arrayOf(id, userId),
            )
            if (updated == 0) throw ApiException("Команда не найдена.", 404)
        }

        return VoiceCommand(
            id = id,
            name = name,
            wakeWord = wakeWord,
            keywords = keywords,
            category = category,
            response = responseText,
            isActive = command.isActive,
        )
    }

    @Synchronized
    fun deleteCommand(userId: String, commandId: String) {
        val deleted = writableDatabase.delete(
            "commands",
            "id = ? AND user_id = ?",
            arrayOf(commandId, userId),
        )
        if (deleted == 0) throw ApiException("Команда не найдена.", 404)
    }

    @Synchronized
    fun getMemories(userId: String): List<MemoryEntry> {
        val result = mutableListOf<MemoryEntry>()
        readableDatabase.rawQuery(
            "SELECT id, mem_key, mem_value, note FROM memories WHERE user_id = ? ORDER BY created_at DESC",
            arrayOf(userId),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    MemoryEntry(
                        id = cursor.getString(0),
                        key = cursor.getString(1),
                        value = cursor.getString(2),
                        note = cursor.getString(3) ?: "",
                    ),
                )
            }
        }
        return result
    }

    @Synchronized
    fun saveMemory(userId: String, entry: MemoryEntry): MemoryEntry {
        val key = entry.key.trim().lowercase()
        val value = entry.value.trim()
        val note = entry.note.trim()
        if (key.isBlank() || value.isBlank()) {
            throw ApiException("Поля ключа и значения обязательны.", 400)
        }

        val db = writableDatabase
        val now = System.currentTimeMillis()
        if (entry.id.isNotBlank()) {
            val values = ContentValues().apply {
                put("mem_key", key)
                put("mem_value", value)
                put("note", note)
                put("updated_at", now)
            }
            val rows = db.update("memories", values, "id = ? AND user_id = ?", arrayOf(entry.id, userId))
            if (rows == 0) throw ApiException("Запись не найдена.", 404)
            return MemoryEntry(id = entry.id, key = key, value = value, note = note)
        }

        val existingId = readableDatabase.rawQuery(
            "SELECT id FROM memories WHERE user_id = ? AND mem_key = ? LIMIT 1",
            arrayOf(userId, key),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

        return if (existingId != null) {
            val values = ContentValues().apply {
                put("mem_value", value)
                put("note", note)
                put("updated_at", now)
            }
            db.update("memories", values, "id = ?", arrayOf(existingId))
            MemoryEntry(id = existingId, key = key, value = value, note = note)
        } else {
            val newId = UUID.randomUUID().toString()
            val values = ContentValues().apply {
                put("id", newId)
                put("user_id", userId)
                put("mem_key", key)
                put("mem_value", value)
                put("note", note)
                put("created_at", now)
                put("updated_at", now)
            }
            db.insertOrThrow("memories", null, values)
            MemoryEntry(id = newId, key = key, value = value, note = note)
        }
    }

    @Synchronized
    fun deleteMemory(userId: String, memoryId: String) {
        val deleted = writableDatabase.delete(
            "memories",
            "id = ? AND user_id = ?",
            arrayOf(memoryId, userId),
        )
        if (deleted == 0) throw ApiException("Запись не найдена.", 404)
    }

    /** Id of the command this phrase matches, so the UI can apply a bound app. */
    @Synchronized
    fun findMatchedCommandId(userId: String, rawText: String): String? {
        val active = getCommands(userId, includeInactive = false)
        return matchCommand(rawText, active)?.first?.id
    }

    @Synchronized
    fun respondJson(userId: String, rawText: String): JSONObject {
        val text = rawText.trim()
        if (text.isBlank()) throw ApiException("Поле text обязательно.", 400)
        if (text.length > 500) throw ApiException("Фраза слишком длинная (максимум 500 символов).", 400)

        val activeCommands = getCommands(userId, includeInactive = false)
        val memories = getMemories(userId)

        val match = matchCommand(text, activeCommands)
        val memory = findMemory(text, memories)
        val memoryWins = memory != null && (match == null || match.second < 90)

        val responseText: String
        val matchedJson: JSONObject?
        val confidence: Int

        if (memoryWins && memory != null) {
            responseText = "В моей памяти: «${memory.key}» — ${memory.value}."
            matchedJson = null
            confidence = 76
        } else if (match != null) {
            val cmd = match.first
            responseText = cmd.response
            matchedJson = JSONObject()
                .put("id", cmd.id)
                .put("name", cmd.name)
                .put("wakeWord", cmd.wakeWord)
                .put("category", cmd.category)
            confidence = match.second
        } else {
            responseText = fallbackResponse(text, activeCommands)
            matchedJson = null
            confidence = 0
        }

        val suggestions = JSONArray(activeCommands.take(3).map { it.wakeWord })
        val entities = extractEntities(text)

        return JSONObject()
            .put("ok", true)
            .put("via", "device")
            .put("id", UUID.randomUUID().toString())
            .put("input", text)
            .put("response", responseText)
            .put("matchedCommand", matchedJson ?: JSONObject.NULL)
            .put("confidence", confidence)
            .put(
                "memory",
                if (memory != null) JSONObject().put("key", memory.key).put("value", memory.value) else JSONObject.NULL,
            )
            .put("entities", entities)
            .put("suggestions", suggestions)
            .put("timestamp", Instant.now().toString())
    }

    @Synchronized
    fun healthJson(port: Int): JSONObject {
        val db = readableDatabase
        fun count(table: String): Int {
            db.rawQuery("SELECT COUNT(*) FROM $table", null).use { c ->
                return if (c.moveToFirst()) c.getInt(0) else 0
            }
        }
        return JSONObject()
            .put("ok", true)
            .put("service", "golos-android-local")
            .put("version", "v2")
            .put("localApiPort", port)
            .put("time", Instant.now().toString())
            .put(
                "stats",
                JSONObject()
                    .put("commands", count("commands"))
                    .put("memories", count("memories"))
                    .put("apiKeys", count("api_keys")),
            )
    }

    private fun findUserByEmail(db: SQLiteDatabase, email: String): Pair<User, String>? {
        db.rawQuery(
            "SELECT id, name, email, password_hash FROM users WHERE email = ? LIMIT 1",
            arrayOf(email),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return User(
                id = cursor.getString(0),
                name = cursor.getString(1),
                email = cursor.getString(2),
            ) to cursor.getString(3)
        }
    }

    private fun getOrCreateApiKey(db: SQLiteDatabase, userId: String): String {
        db.rawQuery(
            "SELECT key_secret FROM api_keys WHERE user_id = ? ORDER BY created_at DESC LIMIT 1",
            arrayOf(userId),
        ).use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0)
        }

        val rawBytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val secret = "golos_" + Base64.encodeToString(
            rawBytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        val values = ContentValues().apply {
            put("id", UUID.randomUUID().toString())
            put("user_id", userId)
            put("name", "Ключ телефона")
            put("key_hash", sha256Hex(secret))
            put("key_secret", secret)
            put("created_at", System.currentTimeMillis())
        }
        db.insertOrThrow("api_keys", null, values)
        return secret
    }

    private fun seedDefaults(db: SQLiteDatabase, userId: String, userName: String) {
        val now = System.currentTimeMillis()
        val defaultCommands = listOf(
            VoiceCommand(
                name = "Погода",
                wakeWord = "какая погода",
                keywords = listOf("погода", "дождь", "температура", "солнечный"),
                category = "Информатор",
                response = "Сейчас +18°, лёгкая облачность. Вечером возможен дождь — возьмите зонт.",
            ),
            VoiceCommand(
                name = "Напоминание",
                wakeWord = "напомни",
                keywords = listOf("напомни", "напомнить", "напомни о", "срочно"),
                category = "Планировщик",
                response = "Записал напоминание на телефоне. Дам знать, когда подойдёт время.",
            ),
            VoiceCommand(
                name = "Музыка",
                wakeWord = "включи музыку",
                keywords = listOf("музыка", "музыку", "плейлист", "трек", "включи"),
                category = "Развлечения",
                response = "Включаю расслабляющий джаз. Уровень громкости 30%.",
            ),
            VoiceCommand(
                name = "Заметка",
                wakeWord = "запиши заметку",
                keywords = listOf("заметка", "записать", "вспомни", "список"),
                category = "Планировщик",
                response = "Заметка сохранена в памяти телефона. Я о ней помню.",
            ),
        )

        defaultCommands.forEachIndexed { index, cmd ->
            val values = ContentValues().apply {
                put("id", UUID.randomUUID().toString())
                put("user_id", userId)
                put("name", cmd.name)
                put("wake_word", cmd.wakeWord)
                put("keywords_json", JSONArray(cmd.keywords).toString())
                put("category", cmd.category)
                put("response", cmd.response)
                put("is_active", 1)
                put("created_at", now + index)
                put("updated_at", now + index)
            }
            db.insertOrThrow("commands", null, values)
        }

        val defaultMemories = listOf(
            Triple("имя", userName, "Как обращаться к пользователю"),
            Triple("город", "Москва", "Регион для прогноза погоды"),
            Triple("любимый цвет", "фиолетовый", ""),
        )
        defaultMemories.forEachIndexed { index, (k, v, note) ->
            val values = ContentValues().apply {
                put("id", UUID.randomUUID().toString())
                put("user_id", userId)
                put("mem_key", k)
                put("mem_value", v)
                put("note", note)
                put("created_at", now + index)
                put("updated_at", now + index)
            }
            db.insertOrThrow("memories", null, values)
        }
    }

    private fun normalize(value: String): String =
        value.lowercase()
            .replace('ё', 'е')
            .replace(NON_WORD_REGEX, " ")
            .replace(SPACE_REGEX, " ")
            .trim()

    private fun scoreKeyword(input: String, keyword: String): Double {
        val phrase = normalize(keyword)
        if (phrase.length < 2) return 0.0
        if (input == phrase) return 96.0
        if (input.contains(phrase)) return 80.0 + min(phrase.length, 18) * 0.4
        if (phrase.contains(input) && input.length >= 4) return 62.0

        val inputTokens = input.split(" ").filter { it.isNotEmpty() }.toSet()
        val phraseTokens = phrase.split(" ").filter { it.isNotEmpty() }
        if (phraseTokens.isEmpty()) return 0.0
        val hits = phraseTokens.count { inputTokens.contains(it) }
        return (hits.toDouble() / phraseTokens.size.toDouble()) * 44.0
    }

    private fun matchCommand(text: String, commands: List<VoiceCommand>): Pair<VoiceCommand, Int>? {
        val input = normalize(text)
        if (input.isEmpty()) return null
        var best: Pair<VoiceCommand, Int>? = null
        for (command in commands) {
            val phrases = buildList {
                add(command.wakeWord)
                addAll(command.keywords)
                add(command.name)
            }
            var score = 0.0
            var hits = 0
            for (phrase in phrases) {
                val value = scoreKeyword(input, phrase)
                if (value > 0) hits += 1
                score = max(score, value)
            }
            if (hits > 1) score += 6.0
            val confidence = min(99, max(0, score.roundToInt()))
            if (confidence >= 34 && (best == null || confidence > best.second)) {
                best = command to confidence
            }
        }
        return best
    }

    private fun findMemory(text: String, memories: List<MemoryEntry>): MemoryEntry? {
        val input = normalize(text)
        if (input.isEmpty()) return null
        var best: Pair<MemoryEntry, Int>? = null
        for (memory in memories) {
            val key = normalize(memory.key)
            if (key.isEmpty() || !input.contains(key)) continue
            if (best == null || key.length > best.second) {
                best = memory to key.length
            }
        }
        return best?.first
    }

    private fun extractEntities(text: String): JSONArray {
        val array = JSONArray()
        NUMBER_REGEX.findAll(text).take(4).forEach { m ->
            array.put(JSONObject().put("type", "number").put("value", m.value))
        }
        val lower = text.lowercase()
        for (word in listOf("сегодня", "завтра", "вчера", "послезавтра", "каждый день", "каждое утро")) {
            if (lower.contains(word)) {
                array.put(JSONObject().put("type", "date").put("value", word))
            }
        }
        return array
    }

    private fun fallbackResponse(text: String, active: List<VoiceCommand>): String {
        val sample = active.take(3)
        if (sample.isEmpty()) {
            return "Пока нет активных команд. Создайте первую команду на вкладке «Команды»."
        }
        val examples = sample.joinToString(", ") { "«${it.wakeWord}»" }
        return "Я не нашёл подходящей команды для «${text.take(60)}». Попробуйте $examples."
    }

    private fun hashPassword(password: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val spec = PBEKeySpec(password.toCharArray(), salt, 32_000, 256)
        val derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = Base64.encodeToString(derived, Base64.NO_WRAP)
        return "$saltB64:$hashB64"
    }

    private fun verifyPassword(password: String, stored: String): Boolean {
        val parts = stored.split(":")
        if (parts.size != 2) return false
        return try {
            val salt = Base64.decode(parts[0], Base64.NO_WRAP)
            val expected = Base64.decode(parts[1], Base64.NO_WRAP)
            val spec = PBEKeySpec(password.toCharArray(), salt, 32_000, 256)
            val actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            MessageDigest.isEqual(actual, expected)
        } catch (_: Exception) {
            false
        }
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private companion object {
        val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
        val NON_WORD_REGEX = Regex("[^\\p{L}\\p{N}\\s]")
        val SPACE_REGEX = Regex("\\s+")
        val NUMBER_REGEX = Regex("\\d+(?:[.,]\\d+)?")
    }
}
