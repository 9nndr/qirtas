package com.anir.qirtas

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anir.qirtas.cli.Cli
import com.anir.qirtas.mcp.McpServer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.Socket

@RunWith(AndroidJUnit4::class)
class CliAndMcpTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test(timeout = 120_000)
    fun cliRunsTheDocumentedCommands() {
        val dir = File(context.cacheDir, "cli-test").apply { deleteRecursively(); mkdirs() }
        val help = Cli.run("help", null, dir)
        assertTrue(help.ok)
        assertTrue(help.output.contains("inspect"))

        val sample = File(dir, "sample.pdf")
        val created = Cli.run("sample -o ${sample.absolutePath} --pages 3", null, dir)
        assertTrue("sample failed: ${created.output}", created.ok && sample.exists())

        val inspect = Cli.run("inspect ${sample.absolutePath}", null, dir)
        assertTrue(inspect.ok)
        assertTrue(inspect.output.contains("pages: 3"))

        val unknown = Cli.run("rm -rf /", null, dir)
        assertTrue("an unknown command must be refused", !unknown.ok)
    }

    @Test(timeout = 120_000)
    fun mcpServerServesTheToolListWithAToken() {
        McpServer.regenerateToken()
        val error = McpServer.start(8899)
        assertTrue("server did not start: $error", error == null && McpServer.running)
        try {
            val token = McpServer.token
            assertTrue(token.isNotBlank())

            val unauthorized = call(8899, null, """{"jsonrpc":"2.0","id":1,"method":"tools/list"}""")
            assertTrue("a request without the token must be refused", unauthorized.startsWith("401"))

            val initialize = call(8899, token, """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{}}""")
            assertTrue(initialize.contains("protocolVersion"))

            val list = call(8899, token, """{"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}""")
            assertTrue(list.contains("pdf_inspect"))
            assertTrue(list.contains("pdf_export_docx"))

            val call0 = call(
                8899,
                token,
                """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"pdf_unknown","arguments":{}}}""",
            )
            assertTrue("unknown tools must be refused", call0.contains("unknown tool") || call0.contains("isError"))
        } finally {
            McpServer.stop()
        }
        assertTrue(!McpServer.running)
    }

    private fun call(port: Int, token: String?, body: String): String {
        Socket(InetAddress.getByName("127.0.0.1"), port).use { socket ->
            socket.soTimeout = 15_000
            val bytes = body.toByteArray()
            val header = buildString {
                append("POST / HTTP/1.1\r\n")
                append("Host: 127.0.0.1:$port\r\n")
                append("Content-Type: application/json\r\n")
                append("Content-Length: ${bytes.size}\r\n")
                if (token != null) append("Authorization: Bearer $token\r\n")
                append("Connection: close\r\n\r\n")
            }
            socket.getOutputStream().write(header.toByteArray())
            socket.getOutputStream().write(bytes)
            socket.getOutputStream().flush()
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val status = reader.readLine() ?: ""
            val builder = StringBuilder()
            while (true) {
                val line = reader.readLine() ?: break
                builder.append(line)
            }
            return if (status.contains("401")) "401" else builder.toString()
        }
    }
}
