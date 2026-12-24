package com.anir.qirtas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anir.qirtas.data.Files
import com.anir.qirtas.engine.Engine
import com.anir.qirtas.engine.PdfMeta
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun exportFile(state: AppState, tag: String, ext: String): File {
    val dir = Files.cacheDir(state.context, "exports")
    return File(dir, "${System.currentTimeMillis()}_$tag.$ext")
}

fun workingFile(state: AppState, tag: String): File {
    val dir = Files.cacheDir(state.context, "work")
    return File(dir, "${System.currentTimeMillis()}_$tag.pdf")
}

/** Form-driven tools: everything that needs inputs but no page interaction. */
@Composable
fun FormTool(state: AppState, toolId: String, onClose: () -> Unit) {
    val palette = LocalPalette.current
    val doc = state.doc
    // Unlock works on a file, not on the open document: an encrypted file cannot be opened, so it
    // can never be the document in hand.
    if (toolId == "unlock") {
        UnlockTool(state, onClose)
        return
    }
    // A tool that needs a document, opened with none, used to show a form whose Apply could never
    // work and no way to open a file. It now offers the file first, then comes back as itself.
    if (doc == null && toolId !in listOf("images_to_pdf", "create_template", "combine")) {
        StartOnDocumentTool(state, Catalog.byId(toolId)?.titleKey ?: toolId, toolId, onClose)
        return
    }
    when (toolId) {
        "compress" -> {
            var preset by remember { mutableStateOf("balanced") }
            var report by remember { mutableStateOf<String?>(null) }
            ToolDialog(state.t("compress"), onClose) {
                Text(state.t("quality"), color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(Space.xs))
                ChoiceRow(
                    listOf("light" to state.t("light"), "balanced" to state.t("balanced"), "extreme" to state.t("extreme")),
                    preset,
                    { preset = it },
                )
                Spacer(Modifier.height(Space.md))
                PrimaryButton(state.t("apply"), enabled = doc != null) {
                    if (doc == null) return@PrimaryButton
                    state.run {
                        var summary = ""
                        doc.edit("compress") { from, to -> 
                            val r = Engine.compress(from, preset, to)
                            summary = "${r.original / 1024} KB → ${r.compressed / 1024} KB (${r.reduction.toInt()}%)"
                        }
                        report = summary
                        state.done(summary)
                    }
                    onClose()
                }
            }
        }

        "crop" -> {
            var top by remember { mutableStateOf(5f) }
            var bottom by remember { mutableStateOf(5f) }
            var left by remember { mutableStateOf(5f) }
            var right by remember { mutableStateOf(5f) }
            var pages by remember { mutableStateOf("") }
            ToolDialog(state.t("crop"), onClose) {
                SliderRow("↑", top, 0f..40f, { top = it }, "%")
                SliderRow("↓", bottom, 0f..40f, { bottom = it }, "%")
                SliderRow("→", left, 0f..40f, { left = it }, "%")
                SliderRow("←", right, 0f..40f, { right = it }, "%")
                Field(state.t("pages_hint"), pages, { pages = it })
                Spacer(Modifier.height(Space.sm))
                PrimaryButton(state.t("apply"), enabled = doc != null) {
                    if (doc == null) return@PrimaryButton
                    state.run {
                        doc.edit("crop") { from, to ->
                            Engine.crop(from, top / 100f, bottom / 100f, left / 100f, right / 100f, pages.ifBlank { null }, to)
                        }
                        state.done(state.t("tool_done"))
                    }
                    onClose()
                }
            }
        }

        "bates" -> {
            var header by remember { mutableStateOf("") }
            var footer by remember { mutableStateOf("") }
            var numbers by remember { mutableStateOf(true) }
            var prefix by remember { mutableStateOf("") }
            var start by remember { mutableStateOf("1") }
            ToolDialog(state.t("header_footer"), onClose) {
                Field(state.t("header"), header, { header = it })
                Field(state.t("footer"), footer, { footer = it })
                Field(state.t("bates_prefix"), prefix, { prefix = it })
                Field(state.t("bates_number"), start, { start = it }, numeric = true)
                ToggleRow(state.t("page_numbers"), numbers) { numbers = it }
                Spacer(Modifier.height(Space.sm))
                PrimaryButton(state.t("apply"), enabled = doc != null) {
                    if (doc == null) return@PrimaryButton
                    state.run {
                        doc.edit("bates") { from, to ->
                            Engine.headerFooter(
                                from,
                                header.ifBlank { null },
                                footer.ifBlank { null },
                                numbers,
                                prefix.ifBlank { null },
                                start.toIntOrNull() ?: 1,
                                9f,
                                to,
                            )
                        }
                        state.done(state.t("tool_done"))
                    }
                    onClose()
                }
            }
        }

        "watermark" -> {
            var text by remember { mutableStateOf("") }
            var opacity by remember { mutableStateOf(16f) }
            var size by remember { mutableStateOf(64f) }
            ToolDialog(state.t("watermark"), onClose) {
                Field(state.t("text"), text, { text = it })
                SliderRow(state.t("opacity"), opacity, 5f..60f, { opacity = it }, "%")
                SliderRow(state.t("font_size"), size, 24f..120f, { size = it })
                Spacer(Modifier.height(Space.sm))
                PrimaryButton(state.t("apply"), enabled = doc != null && text.isNotBlank()) {
                    if (doc == null) return@PrimaryButton
                    state.run {
                        doc.edit("watermark") { from, to -> Engine.watermark(from, text, opacity / 100f, size, to) }
                        state.done(state.t("tool_done"))
                    }
                    onClose()
                }
            }
        }

        "protect" -> {
            var password by remember { mutableStateOf("") }
            ToolDialog(state.t("protect"), onClose) {
                Field(state.t("password"), password, { password = it })
                Spacer(Modifier.height(Space.sm))
                PrimaryButton(state.t("apply"), enabled = doc != null && password.length >= 4) {
                    if (doc == null) return@PrimaryButton
                    state.run {
                        doc.edit("protect") { from, to -> Engine.protect(from, password, to) }
                        state.done(state.t("tool_done"))
                    }
                    onClose()
                }
            }
        }

        "sanitize" -> {
            ToolDialog(state.t("sanitize"), onClose) {
                Text(state.t("sanitize_hint"), color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(Space.md))
                PrimaryButton(state.t("apply"), enabled = doc != null) {
                    if (doc == null) return@PrimaryButton
                    state.run {
                        doc.edit("sanitize") { from, to -> Engine.sanitize(from, to) }
                        state.done(state.t("tool_done"))
                    }
                    onClose()
                }
            }
        }

        "split" -> {
            var pages by remember { mutableStateOf("1-2") }
            val heavy = rememberHeavyRunner(state)
            ToolDialog(state.t("split"), onClose) {
                Field(state.t("pages_hint"), pages, { pages = it })
                Spacer(Modifier.height(Space.sm))
                PrimaryButton(state.t("apply"), enabled = doc != null) {
                    val source = doc?.current ?: return@PrimaryButton
                    val out = workingFile(state, "split")
                    val spec = pages
                    heavy.run(
                        work = { Engine.split(source, spec, out) },
                        then = {
                            Files.share(state.context, out, "application/pdf")
                            state.done(state.t("tool_done"))
                        },
                    )
                    onClose()
                }
            }
        }

        "burst" -> {
            var per by remember { mutableStateOf("2") }
            val heavy = rememberHeavyRunner(state)
            ToolDialog(state.t("burst"), onClose) {
                Field(state.t("pages_per_file"), per, { per = it }, numeric = true)
                Spacer(Modifier.height(Space.sm))
                PrimaryButton(state.t("apply"), enabled = doc != null) {
                    val source = doc?.current ?: return@PrimaryButton
                    val dir = Files.cacheDir(state.context, "burst")
                    val count = per.toIntOrNull() ?: 2
                    var files: List<File> = emptyList()
                    heavy.run(
                        work = { files = Engine.burst(source, count, dir) },
                        then = {
                            state.done("${files.size} × ${state.t("page")}")
                            files.firstOrNull()?.let { Files.share(state.context, it, "application/pdf") }
                        },
                    )
                    onClose()
                }
            }
        }

        "insert_blank" -> {
            var after by remember { mutableStateOf((state.page).toString()) }
            ToolDialog(state.t("insert_blank"), onClose) {
                Field("${state.t("page")} #", after, { after = it }, numeric = true)
                Spacer(Modifier.height(Space.sm))
                PrimaryButton(state.t("apply"), enabled = doc != null) {
                    if (doc == null) return@PrimaryButton
                    state.run {
                        doc.edit("blank") { from, to -> Engine.insertBlank(from, after.toIntOrNull() ?: 1, to) }
                        state.done(state.t("tool_done"))
                    }
                    onClose()
                }
            }
        }

        "export_docx", "export_md", "export_html" -> {
            val ext = when (toolId) {
                "export_docx" -> "docx"
                "export_md" -> "md"
                else -> "html"
            }
            ToolDialog(state.t(Catalog.byId(toolId)?.titleKey ?: toolId), onClose) {
                PrimaryButton(state.t("apply"), enabled = doc != null) {
                    if (doc == null) return@PrimaryButton
                    state.run {
                        val out = exportFile(state, toolId, ext)
                        when (toolId) {
                            "export_docx" -> Engine.exportDocx(doc.current, out)
                            "export_md" -> Engine.exportMarkdown(doc.current, out)
                            else -> Engine.exportHtml(doc.current, out)
                        }
                        state.done("${state.t("saved_to")} ${out.name}")
                        Files.share(state.context, out, Files.mimeFor(out))
                    }
                    onClose()
                }
            }
        }

        "export_images" -> {
            var format by remember { mutableStateOf("png") }
            var dpi by remember { mutableStateOf(150f) }
            var pages by remember { mutableStateOf("") }
            val heavy = rememberHeavyRunner(state)
            ToolDialog(state.t("export_images"), onClose) {
                ChoiceRow(listOf("png" to "PNG", "jpeg" to "JPEG"), format, { format = it })
                SliderRow("DPI", dpi, 72f..300f, { dpi = it })
                Field(state.t("pages_hint"), pages, { pages = it })
                Spacer(Modifier.height(Space.sm))
                PrimaryButton(state.t("apply"), enabled = doc != null) {
                    val source = doc?.current ?: return@PrimaryButton
                    val dir = Files.cacheDir(state.context, "images_out")
                    val kind = format
                    val resolution = dpi
                    val only = pages.ifBlank { null }
                    var files: List<File> = emptyList()
                    heavy.run(
                        work = { files = Engine.exportImages(source, dir, kind, resolution, only) },
                        then = {
                            state.done("${files.size} × ${kind.uppercase()}")
                            files.firstOrNull()?.let { Files.share(state.context, it, Files.mimeFor(it)) }
                        },
                    )
                    onClose()
                }
            }
        }

        "create_template" -> {
            ToolDialog(state.t("template"), onClose) {
                listOf(
                    "invoice" to "فاتورة / Invoice",
                    "resume" to "سيرة ذاتية / Resume",
                    "meeting_notes" to "محضر اجتماع / Meeting notes",
                    "flyer" to "منشور / Flyer",
                ).forEach { (kind, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Space.sm),
                    ) {
                        PrimaryButton(label, modifier = Modifier.fillMaxWidth()) {
                            state.run {
                                val out = workingFile(state, kind)
                                Engine.template(kind, out)
                                state.openNew(out, "$kind.pdf")
                            }
                            onClose()
                        }
                    }
                }
            }
        }

        "combine" -> {
            val picked = remember { mutableStateListOf<File>() }
            val picker = rememberFilePicker(state) { file -> picked.add(file) }
            ToolDialog(state.t("merge"), onClose) {
                PrimaryButton(state.t("select_pdf")) { picker() }
                Spacer(Modifier.height(Space.sm))
                Text("${picked.size}", color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(Space.sm))
                PrimaryButton(state.t("apply"), enabled = picked.size >= 2) {
                    state.run {
                        val out = workingFile(state, "merged")
                        Engine.merge(picked.toList(), out)
                        state.openNew(out, "merged.pdf")
                    }
                    onClose()
                }
            }
        }

        "preflight" -> {
            var report by remember { mutableStateOf<com.anir.qirtas.engine.Preflight?>(null) }
            ToolDialog(state.t("preflight"), onClose) {
                if (report == null && doc != null) {
                    state.run { report = Engine.preflight(doc.current) }
                }
                val r = report
                if (r != null) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("${r.score}", color = if (r.score >= 80) Mint else Amber, style = androidx.compose.material3.MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(Space.xs))
                        Column(modifier = Modifier.padding(start = Space.sm)) {
                            Text("${state.t("score")} / 100", color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                            Text("${r.pages} ${state.t("page")} · ${r.fonts} ${state.t("fonts")} · ${r.images} ${state.t("images")}", color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                        }
                    }
                    Spacer(Modifier.height(Space.md))
                    r.issues.forEach { issue ->
                        Text("• $issue", color = palette.text, style = androidx.compose.material3.MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = Space.xxs))
                    }
                    if (r.issues.isEmpty()) {
                        Text(state.t("tool_done"), color = Mint, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        "bookmarks" -> {
            var list by remember { mutableStateOf<List<com.anir.qirtas.engine.Bookmark>?>(null) }
            ToolDialog(state.t("bookmarks"), onClose) {
                if (list == null && doc != null) state.run { list = Engine.bookmarks(doc.current) }
                val items = list
                if (items.isNullOrEmpty()) {
                    Text(state.t("no_matches"), color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                } else {
                    Column {
                        items.forEach { b ->
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = Space.xs)) {
                                Text(
                                    text = b.title,
                                    color = palette.text,
                                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f).padding(start = (b.depth * 10).dp),
                                )
                                Text(
                                    text = b.page?.toString() ?: "—",
                                    color = palette.muted,
                                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
            }
        }

        "text" -> {
            var content by remember { mutableStateOf<String?>(null) }
            ToolDialog(state.t("extract_text"), onClose) {
                if (content == null && doc != null) state.run { content = Engine.text(doc.current) }
                Text(
                    text = content?.take(4000) ?: "",
                    color = palette.text,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(Space.sm))
                PrimaryButton(state.t("share")) {
                    val text = content ?: return@PrimaryButton
                    val out = exportFile(state, "text", "txt")
                    out.writeText(text)
                    Files.share(state.context, out, "text/plain")
                }
            }
        }

        "summary" -> {
            var summary by remember { mutableStateOf<com.anir.qirtas.engine.Summary?>(null) }
            ToolDialog(state.t("summary"), onClose) {
                if (summary == null && doc != null) state.run { summary = Engine.summary(doc.current, 6) }
                val s = summary
                if (s != null) {
                    Text("${s.pages} ${state.t("page")} · ${s.words} ${state.t("words")} · ~${s.readMinutes} ${state.t("minutes_short")}", color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(Space.sm))
                    s.points.forEach { point ->
                        Text("• $point", color = palette.text, style = androidx.compose.material3.MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = Space.xxs))
                    }
                }
            }
        }

        "forms" -> {
            var fields by remember { mutableStateOf<List<com.anir.qirtas.engine.FormField>?>(null) }
            val values = remember { mutableStateMapOf<String, String>() }
            ToolDialog(state.t("forms"), onClose) {
                if (fields == null && doc != null) {
                    state.run {
                        fields = Engine.forms(doc.current)
                        fields?.forEach { values[it.name] = it.value }
                    }
                }
                val list = fields
                if (list.isNullOrEmpty()) {
                    Text(state.t("no_matches"), color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                } else {
                    Column {
                        list.forEach { f ->
                            Field(
                                label = f.name + if (f.readOnly) " (${state.t("read_only")})" else "",
                                value = values[f.name] ?: "",
                                onValueChange = { if (!f.readOnly) values[f.name] = it },
                            )
                        }
                        Spacer(Modifier.height(Space.sm))
                        PrimaryButton(state.t("apply"), enabled = doc != null) {
                            if (doc == null) return@PrimaryButton
                            state.run {
                                doc.edit("forms") { from, to -> Engine.fillForms(from, values.toMap(), to) }
                                state.done(state.t("tool_done"))
                            }
                            onClose()
                        }
                    }
                }
            }
        }

        "find_replace" -> {
            var find by remember { mutableStateOf("") }
            var replace by remember { mutableStateOf("") }
            var result by remember { mutableStateOf<String?>(null) }
            ToolDialog(state.t("find_replace"), onClose) {
                Field(state.t("find"), find, { find = it })
                Field(state.t("replace_with"), replace, { replace = it })
                result?.let { Text(it, color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall) }
                Spacer(Modifier.height(Space.sm))
                PrimaryButton(state.t("apply"), enabled = doc != null && find.isNotBlank()) {
                    if (doc == null) return@PrimaryButton
                    state.run {
                        var count = 0
                        doc.edit("replace") { from, to -> count = Engine.findReplace(from, find, replace, null, to) }
                        result = "$count"
                        state.done("$count")
                    }
                }
            }
        }

        "doc_props" -> {
            val meta: PdfMeta? = doc?.meta
            var title by remember { mutableStateOf(meta?.title ?: "") }
            var author by remember { mutableStateOf(meta?.author ?: "") }
            var subject by remember { mutableStateOf(meta?.subject ?: "") }
            ToolDialog(state.t("doc_props"), onClose) {
                Field(state.t("title"), title, { title = it })
                Field(state.t("author_meta"), author, { author = it })
                Field(state.t("subject"), subject, { subject = it })
                Spacer(Modifier.height(Space.sm))
                PrimaryButton(state.t("apply"), enabled = doc != null) {
                    if (doc == null) return@PrimaryButton
                    state.run {
                        doc.edit("props") { from, to ->
                            Engine.updateMetadata(from, title.ifBlank { null }, author.ifBlank { null }, subject.ifBlank { null }, null, to)
                        }
                        state.done(state.t("tool_done"))
                    }
                    onClose()
                }
            }
        }

        "export_docx", "export_md", "export_html" -> {
            val heavyExport = rememberHeavyRunner(state)
            ToolDialog(state.t(Catalog.byId(toolId)?.titleKey ?: toolId), onClose) {
                Text(
                    text = state.t("export_hint"),
                    color = palette.muted,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(Space.md))
                PrimaryButton(state.t("apply"), enabled = doc != null, modifier = Modifier.fillMaxWidth().testTag("exportApply")) {
                    val source = doc?.current ?: return@PrimaryButton
                    val ext = when (toolId) {
                        "export_docx" -> "docx"
                        "export_md" -> "md"
                        else -> "html"
                    }
                    val out = File(Files.cacheDir(state.context, "exports"), "export_${System.currentTimeMillis()}.$ext")
                    out.parentFile?.mkdirs()
                    var count = 0
                    heavyExport.run(
                        work = {
                            count = when (toolId) {
                                "export_docx" -> Engine.exportDocx(source, out)
                                "export_md" -> Engine.exportMarkdown(source, out)
                                else -> Engine.exportHtml(source, out)
                            }
                        },
                        then = {
                            state.done("${state.t("saved_to")} ${out.name} ($count)")
                            Files.share(state.context, out, Files.mimeFor(out))
                        },
                    )
                    onClose()
                }
            }
        }

        "compare" -> CompareTool(state, onClose)
        "images_to_pdf" -> ImagesToPdfTool(state, onClose)
        else -> StartOnDocumentTool(state, Catalog.byId(toolId)?.titleKey ?: toolId, toolId, onClose)
    }
}

/** Where a tool goes when it is opened. Null means it has to ask for a document first. */
enum class ToolEntry { PLACEMENT, ORGANIZE, SPACES, VIEWER }

/**
 * The one decision every tool entry point uses. With a document open there is always a place to go,
 * so a tool can never ask for a document it already has.
 */
fun entryFor(toolId: String, documentOpen: Boolean): ToolEntry? {
    if (!documentOpen) return null
    Catalog.modeFor(toolId)?.let { return ToolEntry.PLACEMENT }
    return when (toolId) {
        "organize" -> ToolEntry.ORGANIZE
        "spaces" -> ToolEntry.SPACES
        else -> ToolEntry.VIEWER
    }
}

/**
 * A tool that needs a document always has a way forward: open the one that is already open, or
 * pick a file, or continue a recent one. No dialog that can only be closed.
 */
@Composable
private fun StartOnDocumentTool(state: AppState, titleKey: String, toolId: String, onClose: () -> Unit) {
    val palette = LocalPalette.current
    val ready: () -> Unit = {
        when (entryFor(toolId, true)) {
            ToolEntry.PLACEMENT -> {
                state.pendingMode = Catalog.modeFor(toolId)
                state.screen = Screen.Studio
                onClose()
            }
            ToolEntry.ORGANIZE -> {
                state.screen = Screen.Organize
                onClose()
            }
            ToolEntry.SPACES -> {
                state.screen = Screen.Spaces
                onClose()
            }
            // A form tool stays open: with a document now in hand its own form takes over.
            else -> Unit
        }
    }

    // A document is already open: go straight there, with no prompt in between.
    if (state.doc != null) {
        LaunchedEffect(toolId) { ready() }
        return
    }
    val picker = rememberFilePicker(state) { file ->
        state.openNew(file, com.anir.qirtas.data.Files.displayName(file))
        ready()
    }

    ToolDialog(state.t(titleKey), onClose) {
        run {
            Text(
                text = state.t("pick_to_start"),
                color = palette.muted,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(Space.md))
            PrimaryButton(state.t("open_file"), modifier = Modifier.fillMaxWidth().testTag("toolOpenFile")) {
                picker()
            }
            val choices = state.recents.filter { File(it.path).exists() }.take(3)
            if (choices.isNotEmpty()) {
                Spacer(Modifier.height(Space.md))
                Text(state.t("use_recent"), color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                choices.forEachIndexed { index, entry ->
                    Spacer(Modifier.height(Space.xs))
                    GroupCard {
                        SettingRow(
                            title = entry.name,
                            subtitle = "${state.t("page")} ${entry.page}",
                            onClick = {
                                state.openPath(entry.path)
                                ready()
                            },
                            modifier = Modifier.testTag("toolRecent_$index"),
                        ) { Chevron() }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareTool(state: AppState, onClose: () -> Unit) {
    val palette = LocalPalette.current
    var second by remember { mutableStateOf<File?>(null) }
    var result by remember { mutableStateOf<com.anir.qirtas.engine.CompareResult?>(null) }
    val picker = rememberFilePicker(state) { file -> second = file }

    ToolDialog(state.t("compare"), onClose) {
        PrimaryButton(second?.name?.let { Files.displayName(File(it)) } ?: state.t("select_pdf")) { picker() }
        Spacer(Modifier.height(Space.sm))
        PrimaryButton(state.t("apply"), enabled = state.doc != null && second != null) {
            val doc = state.doc ?: return@PrimaryButton
            val other = second ?: return@PrimaryButton
            state.run {
                val diff = exportFile(state, "diff", "png")
                result = Engine.compare(doc.current, other, state.page, diff)
                state.done(state.t("tool_done"))
            }
        }
        result?.let { r ->
            Spacer(Modifier.height(Space.md))
            Text("${state.t("diff_percent")}: ${"%.1f".format(r.diffPercent)}%", color = palette.text, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
            Text("+${r.added.size} / −${r.removed.size}", color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(Space.sm))
            GhostButton(state.t("share")) { Files.share(state.context, r.diffFile, "image/png") }
        }
    }
}

@Composable
private fun ImagesToPdfTool(state: AppState, onClose: () -> Unit) {
    val picked = remember { mutableStateListOf<File>() }
    val picker = rememberImagePicker(state) { file -> picked.add(file) }

    ToolDialog(state.t("images_to_pdf"), onClose) {
        PrimaryButton(state.t("select_image")) { picker() }
        Spacer(Modifier.height(Space.sm))
        Text("${picked.size}", color = LocalPalette.current.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(Space.sm))
        PrimaryButton(state.t("apply"), enabled = picked.isNotEmpty()) {
            state.run {
                val out = workingFile(state, "images")
                Engine.imagesToPdf(picked.toList(), out)
                state.openNew(out, "images.pdf")
            }
            onClose()
        }
    }
}

/**
 * Unlock asks for the file, not for the document in hand: an encrypted file cannot be opened, so
 * the reader never has it. The tool writes an unlocked copy and opens that copy.
 */
@Composable
private fun UnlockTool(state: AppState, onClose: () -> Unit) {
    val palette = LocalPalette.current
    var chosen by remember { mutableStateOf<File?>(null) }
    var password by remember { mutableStateOf("") }
    val picker = rememberFilePicker(state) { file -> chosen = file }
    ToolDialog(state.t("unlock"), onClose) {
        Text(
            text = state.t("pick_to_start"),
            color = palette.muted,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(Space.md))
        PrimaryButton(state.t("open_file"), modifier = Modifier.fillMaxWidth().testTag("toolOpenFile")) { picker() }
        val picked = chosen
        if (picked != null) {
            Spacer(Modifier.height(Space.sm))
            Text(
                text = Files.displayName(picked),
                color = palette.text,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            )
        }
        Spacer(Modifier.height(Space.md))
        Field(state.t("password"), password, { password = it })
        Spacer(Modifier.height(Space.sm))
        PrimaryButton(state.t("apply"), enabled = picked != null && password.isNotEmpty()) {
            val source = chosen ?: return@PrimaryButton
            state.run {
                val out = workingFile(state, "unlocked")
                Engine.unlock(source, password, out)
                state.openPath(out.absolutePath)
                state.done(state.t("tool_done"))
            }
            onClose()
        }
    }
}

/**
 * Long engine work runs off the main thread with the busy overlay up. A 200 page burst writes a
 * hundred files; on the main thread that freezes the app and can end in "not responding".
 */
private class HeavyRunner(private val state: AppState) {
    fun run(work: () -> Unit, then: () -> Unit = {}) {
        state.busy = true
        state.error = null
        // The app's own scope, not the dialog's: the dialog closes the moment Apply is pressed.
        state.work.launch {
            val failure = withContext(Dispatchers.IO) { runCatching(work).exceptionOrNull() }
            state.busy = false
            if (failure != null) {
                state.error = failure.message ?: failure.toString()
            } else {
                // The follow-up runs on the main thread: a share sheet that fails must show a
                // message, not take the app down.
                val followUp = runCatching { then() }.exceptionOrNull()
                if (followUp != null) state.error = followUp.message ?: followUp.toString()
            }
        }
    }
}

@Composable
private fun rememberHeavyRunner(state: AppState): HeavyRunner = remember(state) { HeavyRunner(state) }
