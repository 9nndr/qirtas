package com.anir.qirtas.mcp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.anir.qirtas.engine.Engine
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * Optional local MCP server: the same 22 tools the desktop app exposes, over HTTP on the local
 * network, for an assistant running on another machine in the same network.
 *
 * It is off by default, needs a token, refuses any peer that is not on the local network, and stops
 * the moment the switch is turned off.
 */
object McpServer {

    val TOOLS = listOf(
        "pdf_inspect", "pdf_extract_text", "pdf_render_page", "pdf_bookmarks", "pdf_summary",
        "pdf_preflight", "pdf_compare", "pdf_merge", "pdf_split", "pdf_burst", "pdf_compress",
        "pdf_crop", "pdf_bates", "pdf_insert_blank", "pdf_insert_image", "pdf_list_forms",
        "pdf_fill_forms", "pdf_sanitize", "pdf_from_images", "pdf_export_docx", "pdf_export_md",
        "pdf_export_html",
    )

    var running by mutableStateOf(false)
        private set
    var port by mutableStateOf(8791)
    var token by mutableStateOf("")
        private set
    var lastError by mutableStateOf<String?>(null)
        private set
    val clients = mutableStateListOf<String>()

    private var serverSocket: ServerSocket? = null
    private val active = CopyOnWriteArrayList<Socket>()

    fun regenerateToken() {
        val random = SecureRandom()
        val bytes = ByteArray(18)
        random.nextBytes(bytes)
        token = bytes.joinToString("") { "%02x".format(it) }
    }

    fun start(portValue: Int): String? {
        if (running) return null
        if (token.isBlank()) regenerateToken()
        return try {
            val socket = ServerSocket()
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(portValue), 8)
            serverSocket = socket
            port = portValue
            running = true
            lastError = null
            thread(name = "mcp-accept", isDaemon = true) { acceptLoop(socket) }
            null
        } catch (e: Throwable) {
            lastError = e.message ?: e.toString()
            running = false
            lastError
        }
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        active.forEach { runCatching { it.close() } }
        active.clear()
        clients.clear()
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (running) {
            val client = try {
                socket.accept()
            } catch (e: Throwable) {
                break
            }
            if (!isLocalNetwork(client.inetAddress)) {
                runCatching { client.close() }
                continue
            }
            thread(isDaemon = true) { handle(client) }
        }
    }

    private fun isLocalNetwork(address: InetAddress): Boolean =
        address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress

    private fun handle(socket: Socket) {
        active.add(socket)
        try {
            socket.soTimeout = 30_000
            val input = BufferedReader(InputStreamReader(socket.getInputStream()))
            val output = socket.getOutputStream()

            val requestLine = input.readLine() ?: return
            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = input.readLine() ?: break
                if (line.isEmpty()) break
                val index = line.indexOf(':')
                if (index > 0) headers[line.substring(0, index).trim().lowercase()] = line.substring(index + 1).trim()
            }

            if (requestLine.startsWith("GET ")) {
                respond(output, 200, JSONObject().put("name", "paperbat").put("tools", TOOLS.size).toString())
                return
            }

            val authorization = headers["authorization"].orEmpty()
            if (!authorization.equals("Bearer $token", ignoreCase = true)) {
                respond(output, 401, JSONObject().put("error", "unauthorized").toString())
                return
            }

            val length = headers["content-length"]?.toIntOrNull() ?: 0
            val body = CharArray(length)
            var read = 0
            while (read < length) {
                val count = input.read(body, read, length - read)
                if (count <= 0) break
                read += count
            }
            val payload = String(body, 0, read)
            val response = handleRpc(payload, socket.inetAddress.hostAddress ?: "?")
            if (response == null) {
                respond(output, 202, "")
            } else {
                respond(output, 200, response)
            }
        } catch (e: Throwable) {
            lastError = e.message
        } finally {
            active.remove(socket)
            runCatching { socket.close() }
        }
    }

    private fun respond(output: OutputStream, code: Int, body: String) {
        val bytes = body.toByteArray()
        val header = buildString {
            append("HTTP/1.1 $code ${if (code == 200) "OK" else if (code == 401) "Unauthorized" else "Accepted"}\r\n")
            append("Content-Type: application/json\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray())
        output.write(bytes)
        output.flush()
    }

    private fun handleRpc(payload: String, peer: String): String? {
        val request = runCatching { JSONObject(payload) }.getOrNull()
            ?: return errorResponse(null, -32700, "parse error")
        val id = request.opt("id")
        val method = request.optString("method")
        val params = request.optJSONObject("params") ?: JSONObject()

        if (clients.none { it.startsWith(peer) }) {
            clients.add("$peer — ${System.currentTimeMillis()}")
        }

        return when (method) {
            "initialize" -> result(id, JSONObject().apply {
                put("protocolVersion", "2024-11-05")
                put("capabilities", JSONObject().put("tools", JSONObject()))
                put("serverInfo", JSONObject().put("name", "paperbat").put("version", "1.0.0"))
            })
            "notifications/initialized", "notifications/cancelled" -> null
            "ping" -> result(id, JSONObject())
            "tools/list" -> result(id, JSONObject().put("tools", JSONArray().apply {
                TOOLS.forEach { name ->
                    put(JSONObject().apply {
                        put("name", name)
                        put("description", describe(name))
                        put("inputSchema", schemaFor(name))
                    })
                }
            }))
            "tools/call" -> {
                val name = params.optString("name")
                val args = params.optJSONObject("arguments") ?: JSONObject()
                val outcome = runCatching { callTool(name, args) }
                outcome.fold(
                    onSuccess = { text ->
                        result(id, JSONObject().put("content", JSONArray().put(JSONObject().apply {
                            put("type", "text")
                            put("text", text)
                        })).put("isError", false))
                    },
                    onFailure = { error ->
                        result(id, JSONObject().put("content", JSONArray().put(JSONObject().apply {
                            put("type", "text")
                            put("text", error.message ?: "tool failed")
                        })).put("isError", true))
                    },
                )
            }
            else -> errorResponse(id, -32601, "unknown method: $method")
        }
    }

    private fun describe(name: String): String = when (name) {
        "pdf_inspect" -> "Metadata, page sizes and encryption state of a PDF"
        "pdf_extract_text" -> "Extract the text of a PDF, optionally a page range"
        "pdf_render_page" -> "Render one page to a PNG file at a given scale"
        "pdf_bookmarks" -> "List the outline bookmarks"
        "pdf_summary" -> "Offline extractive summary"
        "pdf_preflight" -> "Print and archival preflight audit with a 0-100 score"
        "pdf_compare" -> "Pixel and text diff between two revisions"
        "pdf_merge" -> "Merge PDFs"
        "pdf_split" -> "Extract page ranges"
        "pdf_burst" -> "Split into chunks of N pages"
        "pdf_compress" -> "Recompress with a preset"
        "pdf_crop" -> "Crop page margins"
        "pdf_bates" -> "Headers, footers, page numbers and Bates numbering"
        "pdf_insert_blank" -> "Insert a blank A4 page"
        "pdf_insert_image" -> "Place an image on a page"
        "pdf_list_forms" -> "List AcroForm fields"
        "pdf_fill_forms" -> "Fill AcroForm fields"
        "pdf_sanitize" -> "Strip /Info and XMP metadata"
        "pdf_from_images" -> "Build a PDF from images"
        "pdf_export_docx" -> "Export to Word"
        "pdf_export_md" -> "Export to Markdown"
        "pdf_export_html" -> "Export to standalone HTML"
        else -> name
    }

    private fun schemaFor(name: String): JSONObject {
        val properties = JSONObject().put("input", JSONObject().put("type", "string").put("description", "absolute path of the input PDF"))
        fun add(key: String, type: String, description: String) {
            properties.put(key, JSONObject().put("type", type).put("description", description))
        }
        when (name) {
            "pdf_extract_text" -> add("pages", "string", "page range such as 1-3, 5")
            "pdf_render_page" -> {
                add("page", "integer", "1-based page")
                add("scale", "number", "raster scale, 1.5 default")
                add("output", "string", "path of the PNG to write")
            }
            "pdf_compare" -> {
                add("second", "string", "path of the other PDF")
                add("page", "integer", "1-based page")
            }
            "pdf_merge" -> properties.put("inputs", JSONObject().put("type", "array").put("description", "input PDF paths"))
            "pdf_split" -> add("pages", "string", "page range such as 1-2, 5")
            "pdf_burst" -> add("pages_per_chunk", "integer", "pages per chunk")
            "pdf_compress" -> add("preset", "string", "light, balanced or extreme")
            "pdf_crop" -> {
                add("top", "number", "fraction 0..0.4")
                add("bottom", "number", "fraction 0..0.4")
                add("left", "number", "fraction 0..0.4")
                add("right", "number", "fraction 0..0.4")
            }
            "pdf_bates" -> {
                add("prefix", "string", "Bates prefix")
                add("page_numbers", "boolean", "print page numbers")
            }
            "pdf_insert_blank" -> add("after_page", "integer", "insert after this page")
            "pdf_insert_image" -> {
                add("page", "integer", "1-based page")
                add("image", "string", "path of the image")
            }
            "pdf_fill_forms" -> properties.put("fields", JSONObject().put("type", "object").put("description", "field name to value"))
            "pdf_from_images" -> properties.put("images", JSONObject().put("type", "array").put("description", "image paths"))
            "pdf_export_docx", "pdf_export_md", "pdf_export_html", "pdf_split", "pdf_burst", "pdf_compress", "pdf_crop", "pdf_bates", "pdf_insert_blank", "pdf_sanitize", "pdf_from_images" ->
                add("output", "string", "path to write")
            "pdf_inspect", "pdf_bookmarks", "pdf_summary", "pdf_preflight", "pdf_list_forms" -> Unit
        }
        return JSONObject().put("type", "object").put("properties", properties).put("required", JSONArray().put("input"))
    }

    private fun callTool(name: String, args: JSONObject): String {
        fun path(key: String = "input"): File {
            val value = args.optString(key)
            if (value.isBlank()) throw IllegalArgumentException("missing '$key'")
            return File(value)
        }
        fun out(extension: String): File {
            val value = args.optString("output")
            if (value.isNotBlank()) return File(value)
            val input = path()
            return File(input.parentFile ?: File("/"), "${input.nameWithoutExtension}_$extension.$extension")
        }
        return when (name) {
            "pdf_inspect" -> {
                val meta = Engine.inspect(path())
                "pages=${meta.pageCount} version=${meta.version} encrypted=${meta.encrypted} size=${meta.sizeBytes}"
            }
            "pdf_extract_text" -> Engine.text(path(), args.optString("pages").ifBlank { null })
            "pdf_render_page" -> {
                val target = File(args.optString("output").ifBlank { File(path().parentFile, "page.png").absolutePath })
                val rendered = Engine.render(path(), args.optInt("page", 1), args.optDouble("scale", 1.5).toFloat(), target)
                "wrote ${rendered.width}x${rendered.height} PNG to ${target.absolutePath}"
            }
            "pdf_bookmarks" -> Engine.bookmarks(path()).joinToString("\n") { "${it.title} -> ${it.page}" }
            "pdf_summary" -> Engine.summary(path(), args.optInt("max_points", 6)).points.joinToString("\n")
            "pdf_preflight" -> {
                val report = Engine.preflight(path())
                "score=${report.score} fonts=${report.fonts} images=${report.images} issues=${report.issues.size}"
            }
            "pdf_compare" -> {
                val second = File(args.optString("second"))
                val diff = File(path().parentFile, "diff.png")
                val report = Engine.compare(path(), second, args.optInt("page", 1), diff)
                "changed=${report.diffPercent}% added=${report.added.size} removed=${report.removed.size} diff=${diff.absolutePath}"
            }
            "pdf_merge" -> {
                val inputs = args.optJSONArray("inputs") ?: throw IllegalArgumentException("missing inputs")
                val list = (0 until inputs.length()).map { File(inputs.getString(it)) }
                "pages=${Engine.merge(list, out("pdf"))}"
            }
            "pdf_split" -> "pages=${Engine.split(path(), args.optString("pages"), out("pdf"))}"
            "pdf_burst" -> "files=${Engine.burst(path(), args.optInt("pages_per_chunk", 2), out("pdf").parentFile).size}"
            "pdf_compress" -> {
                val report = Engine.compress(path(), args.optString("preset").ifBlank { "balanced" }, out("pdf"))
                "saved=${report.reduction.toInt()}% images=${report.images}"
            }
            "pdf_crop" -> "pages=${Engine.crop(path(), args.optDouble("top", 0.05).toFloat(), args.optDouble("bottom", 0.05).toFloat(), args.optDouble("left", 0.05).toFloat(), args.optDouble("right", 0.05).toFloat(), null, out("pdf"))}"
            "pdf_bates" -> "pages=${Engine.headerFooter(path(), args.optString("prefix").ifBlank { null }, null, args.optBoolean("page_numbers", true), args.optString("prefix").ifBlank { null }, 1, 9f, out("pdf"))}"
            "pdf_insert_blank" -> "pages=${Engine.insertBlank(path(), args.optInt("after_page", 1), out("pdf"))}"
            "pdf_insert_image" -> {
                Engine.insertImage(path(), args.optInt("page", 1), File(args.optString("image")), 0.1f, 0.1f, 0.4f, 0.15f, out("pdf"))
                "done"
            }
            "pdf_list_forms" -> Engine.forms(path()).joinToString("\n") { "${it.name}=${it.value}" }
            "pdf_fill_forms" -> {
                val fields = args.optJSONObject("fields") ?: JSONObject()
                val values = fields.keys().asSequence().associateWith { fields.optString(it) }
                "filled=${Engine.fillForms(path(), values, out("pdf"))}"
            }
            "pdf_sanitize" -> "removed=${Engine.sanitize(path(), out("pdf"))}"
            "pdf_from_images" -> {
                val images = args.optJSONArray("images") ?: throw IllegalArgumentException("missing images")
                val list = (0 until images.length()).map { File(images.getString(it)) }
                "pages=${Engine.imagesToPdf(list, out("pdf"))}"
            }
            "pdf_export_docx" -> "pages=${Engine.exportDocx(path(), out("docx"))}"
            "pdf_export_md" -> "pages=${Engine.exportMarkdown(path(), out("md"))}"
            "pdf_export_html" -> "pages=${Engine.exportHtml(path(), out("html"))}"
            else -> throw IllegalArgumentException("unknown tool: $name")
        }
    }

    private fun result(id: Any?, body: JSONObject): String =
        JSONObject().put("jsonrpc", "2.0").put("id", id ?: JSONObject.NULL).put("result", body).toString()

    private fun errorResponse(id: Any?, code: Int, message: String): String =
        JSONObject().put("jsonrpc", "2.0").put("id", id ?: JSONObject.NULL)
            .put("error", JSONObject().put("code", code).put("message", message)).toString()
}
