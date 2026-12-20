package app.orion.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Executors

class LocalApiServer(private val db: LocalAssistantDb) {
    private val executor = Executors.newCachedThreadPool()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    var boundPort: Int = 8765
        private set

    val isRunning: Boolean
        get() = serverSocket?.isClosed == false

    @Synchronized
    fun start() {
        if (isRunning) return
        val candidates = listOf(8765, 8766, 8767)
        for (port in candidates) {
            try {
                val socket = ServerSocket()
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port))
                serverSocket = socket
                boundPort = port
                executor.execute { acceptLoop(socket) }
                return
            } catch (_: Exception) {
                // Try next localhost port
            }
        }
    }

    @Synchronized
    fun stop() {
        try {
            serverSocket?.close()
        } catch (_: Exception) {
            // Ignore close errors
        } finally {
            serverSocket = null
        }
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (!socket.isClosed) {
            try {
                val client = socket.accept()
                executor.execute { handleClient(client) }
            } catch (_: Exception) {
                if (socket.isClosed) break
            }
        }
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            sock.soTimeout = 10_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()

            val headerBytes = readUntilDoubleCrlf(input) ?: return
            val headerText = headerBytes.toString(Charsets.UTF_8)
            val lines = headerText.split("\r\n")
            if (lines.isEmpty()) return

            val requestParts = lines[0].split(" ")
            if (requestParts.size < 2) return
            val method = requestParts[0].uppercase()
            val rawTarget = requestParts[1]

            val headers = mutableMapOf<String, String>()
            for (index in 1 until lines.size) {
                val line = lines[index]
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
                }
            }

            if (method == "OPTIONS") {
                writeResponse(output, 204, "")
                return
            }

            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 262_144) ?: 0
            val bodyBytes = ByteArray(contentLength)
            var readTotal = 0
            while (readTotal < contentLength) {
                val count = input.read(bodyBytes, readTotal, contentLength - readTotal)
                if (count <= 0) break
                readTotal += count
            }
            val bodyString = if (readTotal > 0) String(bodyBytes, 0, readTotal, Charsets.UTF_8) else ""

            val qIdx = rawTarget.indexOf('?')
            val path = if (qIdx >= 0) rawTarget.substring(0, qIdx) else rawTarget
            val query = if (qIdx >= 0) parseQuery(rawTarget.substring(qIdx + 1)) else emptyMap()

            try {
                val (status, json) = route(method, path, query, headers, bodyString)
                writeResponse(output, status, json.toString())
            } catch (apiError: ApiException) {
                val code = if (apiError.statusCode in 400..599) apiError.statusCode else 400
                val err = JSONObject().put("ok", false).put("error", apiError.message ?: "bad_request")
                writeResponse(output, code, err.toString())
            } catch (error: Exception) {
                val err = JSONObject().put("ok", false).put("error", error.message ?: "internal_error")
                writeResponse(output, 500, err.toString())
            }
        }
    }

    private fun route(
        method: String,
        path: String,
        query: Map<String, String>,
        headers: Map<String, String>,
        body: String,
    ): Pair<Int, JSONObject> {
        if (method == "GET" && (path == "/api/v1/health" || path == "/api/health")) {
            return 200 to db.healthJson(boundPort)
        }

        val authHeader = headers["authorization"].orEmpty()
        val rawKey = headers["x-api-key"] ?: if (authHeader.lowercase().startsWith("bearer ")) {
            authHeader.substring(7).trim()
        } else {
            null
        }
        val userId = db.resolveUserIdByApiKey(rawKey)
            ?: return 401 to JSONObject()
                .put("error", "unauthorized")
                .put("message", "Передайте ключ в заголовке Authorization: Bearer orion_...")

        val payload = if (body.isBlank()) JSONObject() else try {
            JSONObject(body)
        } catch (_: Exception) {
            throw ApiException("Некорректный JSON", 400)
        }

        if (method == "POST" && path == "/api/v1/respond") {
            return 200 to db.respondJson(userId, payload.optString("text"))
        }

        if (path == "/api/v1/commands") {
            if (method == "GET") {
                val includeInactive = query["all"] == "1"
                val list = db.getCommands(userId, includeInactive)
                val arr = JSONArray()
                list.forEach { cmd -> arr.put(cmd.toJson().put("id", cmd.id)) }
                return 200 to JSONObject().put("ok", true).put("count", list.size).put("commands", arr)
            }
            if (method == "POST") {
                val created = db.saveCommand(userId, VoiceCommand.fromJson(payload).copy(id = ""))
                return 201 to JSONObject().put("ok", true).put("command", created.toJson().put("id", created.id))
            }
        }

        if (path.startsWith("/api/v1/commands/")) {
            val id = path.removePrefix("/api/v1/commands/").trim('/')
            if (method == "PATCH" || method == "PUT") {
                val existing = db.getCommands(userId, true).firstOrNull { it.id == id }
                    ?: throw ApiException("Команда не найдена.", 404)
                val merged = VoiceCommand(
                    id = id,
                    name = if (payload.has("name")) payload.optString("name") else existing.name,
                    wakeWord = if (payload.has("wakeWord")) payload.optString("wakeWord") else existing.wakeWord,
                    keywords = if (payload.has("keywords")) VoiceCommand.fromJson(payload).keywords else existing.keywords,
                    category = if (payload.has("category")) payload.optString("category") else existing.category,
                    response = if (payload.has("response")) payload.optString("response") else existing.response,
                    isActive = if (payload.has("isActive")) payload.optBoolean("isActive") else existing.isActive,
                )
                val saved = db.saveCommand(userId, merged)
                return 200 to JSONObject().put("ok", true).put("command", saved.toJson().put("id", saved.id))
            }
            if (method == "DELETE") {
                db.deleteCommand(userId, id)
                return 200 to JSONObject().put("ok", true)
            }
        }

        if (path == "/api/v1/memory") {
            if (method == "GET") {
                val list = db.getMemories(userId)
                val arr = JSONArray()
                list.forEach { mem -> arr.put(mem.toJson().put("id", mem.id)) }
                return 200 to JSONObject().put("ok", true).put("count", list.size).put("memory", arr)
            }
            if (method == "POST") {
                val created = db.saveMemory(userId, MemoryEntry.fromJson(payload).copy(id = ""))
                return 201 to JSONObject().put("ok", true).put("memory", created.toJson().put("id", created.id))
            }
            if (method == "DELETE") {
                val id = query["id"].orEmpty()
                if (id.isBlank()) throw ApiException("Укажите параметр id.", 400)
                db.deleteMemory(userId, id)
                return 200 to JSONObject().put("ok", true)
            }
        }

        if (path.startsWith("/api/v1/memory/")) {
            val id = path.removePrefix("/api/v1/memory/").trim('/')
            if (method == "PATCH" || method == "PUT") {
                val existing = db.getMemories(userId).firstOrNull { it.id == id }
                    ?: throw ApiException("Запись не найдена.", 404)
                val merged = MemoryEntry(
                    id = id,
                    key = if (payload.has("key")) payload.optString("key") else existing.key,
                    value = if (payload.has("value")) payload.optString("value") else existing.value,
                    note = if (payload.has("note")) payload.optString("note") else existing.note,
                )
                val saved = db.saveMemory(userId, merged)
                return 200 to JSONObject().put("ok", true).put("memory", saved.toJson().put("id", saved.id))
            }
            if (method == "DELETE") {
                db.deleteMemory(userId, id)
                return 200 to JSONObject().put("ok", true)
            }
        }

        return 404 to JSONObject().put("ok", false).put("error", "not_found")
    }

    private fun readUntilDoubleCrlf(input: BufferedInputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        var state = 0
        while (out.size() < 16_384) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else out.toByteArray()
            out.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> return out.toByteArray()
                b == '\r'.code -> 1
                else -> 0
            }
        }
        return out.toByteArray()
    }

    private fun parseQuery(query: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        query.split("&").forEach { pair ->
            if (pair.isNotBlank()) {
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val k = URLDecoder.decode(pair.substring(0, eq), "UTF-8")
                    val v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                    map[k] = v
                } else {
                    map[URLDecoder.decode(pair, "UTF-8")] = ""
                }
            }
        }
        return map
    }

    private fun writeResponse(output: OutputStream, status: Int, body: String) {
        val statusText = when (status) {
            200 -> "OK"
            201 -> "Created"
            204 -> "No Content"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            404 -> "Not Found"
            409 -> "Conflict"
            else -> "Error"
        }
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $status $statusText\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, PATCH, PUT, DELETE, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type, Authorization, X-Api-Key\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(Charsets.UTF_8))
        if (bodyBytes.isNotEmpty()) output.write(bodyBytes)
        output.flush()
    }
}
