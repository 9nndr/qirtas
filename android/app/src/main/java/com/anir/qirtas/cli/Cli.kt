package com.anir.qirtas.cli

import com.anir.qirtas.engine.Engine
import com.anir.qirtas.engine.EngineError
import java.io.File

/**
 * The desktop CLI's 30 commands, run inside the app.
 *
 * It is a closed interpreter, not a shell: only the commands listed in [COMMANDS] exist, every path
 * comes from the file the user picked, and nothing is executed beyond the app's own PDF engine.
 */
object Cli {

    val COMMANDS = listOf(
        "sample", "inspect", "text", "search", "preflight", "summary",
        "export-docx", "export-md", "export-html", "to-images", "from-images",
        "merge", "split", "burst", "rotate", "compress", "crop", "bates",
        "watermark", "sign", "insert-blank", "insert-image", "protect", "unlock",
        "sanitize", "compare", "bookmarks", "forms", "fill-forms", "mcp",
    )

    data class Result(val ok: Boolean, val output: String)

    fun help(): String = buildString {
        appendLine("paperbat — ${COMMANDS.size} commands")
        appendLine("usage: <command> [file] [flags]")
        appendLine("flags: -o <path>  --pages <1-3,5>  --json  --dpi <n>  --degrees <n>")
        appendLine("       --preset light|balanced|extreme  --prefix <s>  --page-numbers")
        appendLine("       -t <text>  -p <password>  --field Name=Value  --after <n>")
        appendLine("       --image <path>  --signature <path>  --pages-per-chunk <n>")
        appendLine("       --top/--bottom/--left/--right <0..0.4>  --max-points <n>  --page <n>")
        appendLine()
        COMMANDS.forEach { appendLine("  $it") }
    }

    fun run(input: String, target: File?, outDir: File): Result {
        val tokens = tokenize(input)
        if (tokens.isEmpty()) return Result(false, "empty command")
        val command = tokens.first()
        val rest = tokens.drop(1)
        val flags = mutableMapOf<String, String>()
        val positional = mutableListOf<String>()
        var i = 0
        while (i < rest.size) {
            val token = rest[i]
            if (token.startsWith("-")) {
                val key = token.trimStart('-')
                val next = rest.getOrNull(i + 1)
                if (next != null && !next.startsWith("-")) {
                    flags[key] = next
                    i += 2
                } else {
                    flags[key] = "true"
                    i += 1
                }
            } else {
                positional.add(token)
                i += 1
            }
        }

        val input0: File? = when {
            positional.isNotEmpty() -> File(positional.first()).takeIf { it.exists() }
            else -> target
        }

        fun requireInput(): File = input0 ?: throw EngineError("no input file: pick one in the app first")

        fun output(extension: String): File {
            val named = flags["o"] ?: flags["output"]
            return if (named != null) File(named) else File(outDir, "cli_${System.currentTimeMillis()}.$extension")
        }

        return try {
            val text = when (command) {
                "help", "--help", "-h" -> help()

                "sample" -> {
                    val out = output("pdf")
                    Engine.sample(out, flags["pages"]?.toIntOrNull() ?: 4)
                    "wrote ${out.absolutePath}"
                }

                "inspect" -> {
                    val meta = Engine.inspect(requireInput())
                    buildString {
                        appendLine("file: ${meta.fileName}")
                        appendLine("version: ${meta.version}")
                        appendLine("pages: ${meta.pageCount}")
                        appendLine("encrypted: ${meta.encrypted}")
                        appendLine("size: ${meta.sizeBytes} bytes")
                        meta.title?.let { appendLine("title: $it") }
                        meta.author?.let { appendLine("author: $it") }
                        meta.pages.take(20).forEach {
                            appendLine("  page ${it.number}: ${it.widthPt.toInt()}x${it.heightPt.toInt()} pt rot=${it.rotation}")
                        }
                    }
                }

                "text" -> Engine.text(requireInput(), flags["pages"]).ifBlank { "(no text found)" }

                "search" -> {
                    val query = positional.getOrNull(1) ?: flags["q"] ?: throw EngineError("search needs a query")
                    val hits = Engine.search(requireInput(), query)
                    if (hits.isEmpty()) "no matches" else hits.joinToString("\n") { "page ${it.page} (${it.count}): ${it.snippet}" }
                }

                "preflight" -> {
                    val report = Engine.preflight(requireInput())
                    buildString {
                        appendLine("score: ${report.score}/100")
                        appendLine("pages: ${report.pages}  fonts: ${report.fonts}  images: ${report.images}")
                        if (report.unembeddedFonts.isNotEmpty()) appendLine("unembedded fonts: ${report.unembeddedFonts.joinToString()}")
                        if (report.lowResImages.isNotEmpty()) appendLine("low-res images: ${report.lowResImages.joinToString()}")
                        report.issues.forEach { appendLine("issue: $it") }
                    }
                }

                "summary" -> {
                    val summary = Engine.summary(requireInput(), flags["max-points"]?.toIntOrNull() ?: 6)
                    buildString {
                        appendLine("${summary.pages} pages, ${summary.words} words, ~${summary.readMinutes} min")
                        summary.points.forEach { appendLine("- $it") }
                    }
                }

                "export-docx", "export-md", "export-html" -> {
                    val ext = when (command) {
                        "export-docx" -> "docx"
                        "export-md" -> "md"
                        else -> "html"
                    }
                    val out = output(ext)
                    val pages = when (command) {
                        "export-docx" -> Engine.exportDocx(requireInput(), out)
                        "export-md" -> Engine.exportMarkdown(requireInput(), out)
                        else -> Engine.exportHtml(requireInput(), out)
                    }
                    "exported $pages pages to ${out.absolutePath}"
                }

                "to-images" -> {
                    val dir = File(flags["o"] ?: flags["output"] ?: outDir.absolutePath).apply { mkdirs() }
                    val files = Engine.exportImages(
                        requireInput(),
                        dir,
                        if (flags["format"] == "jpeg") "jpeg" else "png",
                        flags["dpi"]?.toFloatOrNull() ?: 150f,
                        flags["pages"],
                    )
                    "wrote ${files.size} images to ${dir.absolutePath}"
                }

                "from-images" -> {
                    val images = positional.drop(1).map { File(it) }.filter { it.exists() }
                    if (images.isEmpty()) throw EngineError("from-images needs at least one image path")
                    val out = output("pdf")
                    Engine.imagesToPdf(images, out)
                    "wrote ${out.absolutePath}"
                }

                "merge" -> {
                    val inputs = positional.map { File(it) }.filter { it.exists() }
                    if (inputs.size < 2) throw EngineError("merge needs two or more existing files")
                    val out = output("pdf")
                    val pages = Engine.merge(inputs, out)
                    "merged ${inputs.size} files, $pages pages -> ${out.absolutePath}"
                }

                "split" -> {
                    val spec = flags["pages"] ?: throw EngineError("split needs --pages")
                    val out = output("pdf")
                    val pages = Engine.split(requireInput(), spec, out)
                    "wrote $pages pages to ${out.absolutePath}"
                }

                "burst" -> {
                    val dir = File(flags["o"] ?: outDir.absolutePath).apply { mkdirs() }
                    val files = Engine.burst(requireInput(), flags["pages-per-chunk"]?.toIntOrNull() ?: 2, dir)
                    "wrote ${files.size} files to ${dir.absolutePath}"
                }

                "rotate" -> {
                    val out = output("pdf")
                    val pages = Engine.rotate(requireInput(), flags["degrees"]?.toIntOrNull() ?: 90, flags["pages"], out)
                    "rotated $pages pages -> ${out.absolutePath}"
                }

                "compress" -> {
                    val out = output("pdf")
                    val report = Engine.compress(requireInput(), flags["preset"] ?: "balanced", out)
                    "${report.original} -> ${report.compressed} bytes (${report.reduction.toInt()}% saved, ${report.images} images) -> ${out.absolutePath}"
                }

                "crop" -> {
                    val out = output("pdf")
                    val pages = Engine.crop(
                        requireInput(),
                        flags["top"]?.toFloatOrNull() ?: 0.05f,
                        flags["bottom"]?.toFloatOrNull() ?: 0.05f,
                        flags["left"]?.toFloatOrNull() ?: 0.05f,
                        flags["right"]?.toFloatOrNull() ?: 0.05f,
                        flags["pages"],
                        out,
                    )
                    "cropped $pages pages -> ${out.absolutePath}"
                }

                "bates" -> {
                    val out = output("pdf")
                    val pages = Engine.headerFooter(
                        requireInput(),
                        flags["header"],
                        flags["footer"],
                        flags.containsKey("page-numbers"),
                        flags["prefix"],
                        flags["start"]?.toIntOrNull() ?: 1,
                        9f,
                        out,
                    )
                    "numbered $pages pages -> ${out.absolutePath}"
                }

                "watermark" -> {
                    val text = flags["t"] ?: flags["text"] ?: throw EngineError("watermark needs -t <text>")
                    val out = output("pdf")
                    val pages = Engine.watermark(requireInput(), text, 0.16f, flags["size"]?.toFloatOrNull() ?: 64f, out)
                    "watermarked $pages pages -> ${out.absolutePath}"
                }

                "sign" -> {
                    val signature = File(flags["signature"] ?: throw EngineError("sign needs --signature <png>"))
                    val out = output("pdf")
                    Engine.sign(
                        requireInput(),
                        flags["page"]?.toIntOrNull() ?: 1,
                        signature,
                        flags["x"]?.toFloatOrNull() ?: 0.55f,
                        flags["y"]?.toFloatOrNull() ?: 0.75f,
                        flags["w"]?.toFloatOrNull() ?: 0.3f,
                        flags["h"]?.toFloatOrNull() ?: 0.1f,
                        out,
                    )
                    "signed -> ${out.absolutePath}"
                }

                "insert-blank" -> {
                    val out = output("pdf")
                    val pages = Engine.insertBlank(requireInput(), flags["after"]?.toIntOrNull() ?: 1, out)
                    "now $pages pages -> ${out.absolutePath}"
                }

                "insert-image" -> {
                    val image = File(flags["image"] ?: throw EngineError("insert-image needs --image <path>"))
                    val out = output("pdf")
                    Engine.insertImage(
                        requireInput(),
                        flags["page"]?.toIntOrNull() ?: 1,
                        image,
                        flags["x"]?.toFloatOrNull() ?: 0.1f,
                        flags["y"]?.toFloatOrNull() ?: 0.1f,
                        flags["w"]?.toFloatOrNull() ?: 0.4f,
                        flags["h"]?.toFloatOrNull() ?: 0.15f,
                        out,
                    )
                    "image placed -> ${out.absolutePath}"
                }

                "protect" -> {
                    val password = flags["p"] ?: flags["password"] ?: throw EngineError("protect needs -p <password>")
                    val out = output("pdf")
                    Engine.protect(requireInput(), password, out)
                    "encrypted -> ${out.absolutePath}"
                }

                "unlock" -> {
                    val password = flags["p"] ?: flags["password"] ?: throw EngineError("unlock needs -p <password>")
                    val out = output("pdf")
                    Engine.unlock(requireInput(), password, out)
                    "decrypted -> ${out.absolutePath}"
                }

                "sanitize" -> {
                    val out = output("pdf")
                    val removed = Engine.sanitize(requireInput(), out)
                    "removed $removed metadata entries -> ${out.absolutePath}"
                }

                "compare" -> {
                    val second = positional.getOrNull(1)?.let { File(it) } ?: throw EngineError("compare needs a second file")
                    val diff = File(outDir, "cli_diff_${System.currentTimeMillis()}.png")
                    val report = Engine.compare(requireInput(), second, flags["page"]?.toIntOrNull() ?: 1, diff)
                    "${"%.2f".format(report.diffPercent)}% pixels changed, +${report.added.size} / -${report.removed.size} lines -> ${diff.absolutePath}"
                }

                "bookmarks" -> {
                    val items = Engine.bookmarks(requireInput())
                    if (items.isEmpty()) "no bookmarks" else items.joinToString("\n") {
                        "${"  ".repeat(it.depth)}${it.title} -> page ${it.page ?: "?"}"
                    }
                }

                "forms" -> {
                    val fields = Engine.forms(requireInput())
                    if (fields.isEmpty()) "no form fields" else fields.joinToString("\n") {
                        "${it.name} (${it.type}) = \"${it.value}\"${if (it.readOnly) " [read-only]" else ""}"
                    }
                }

                "fill-forms" -> {
                    val pairs = flags.filterKeys { it == "field" }.entries.mapNotNull { it.value.split("=", limit = 2).takeIf { p -> p.size == 2 } }
                    if (pairs.isEmpty()) throw EngineError("fill-forms needs --field Name=Value")
                    val out = output("pdf")
                    val filled = Engine.fillForms(requireInput(), pairs.associate { it[0] to it[1] }, out)
                    "filled $filled fields -> ${out.absolutePath}"
                }

                "mcp" -> "The MCP server is switched on from Settings → MCP server, not from the console."

                else -> throw EngineError("unknown command: $command (type help)")
            }
            Result(true, text)
        } catch (e: Throwable) {
            Result(false, e.message ?: e.toString())
        }
    }

    private fun tokenize(input: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var quote: Char? = null
        for (ch in input) {
            when {
                quote != null && ch == quote -> quote = null
                quote != null -> current.append(ch)
                ch == '"' || ch == '\'' -> quote = ch
                ch.isWhitespace() -> {
                    if (current.isNotEmpty()) {
                        out.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) out.add(current.toString())
        return out
    }
}
