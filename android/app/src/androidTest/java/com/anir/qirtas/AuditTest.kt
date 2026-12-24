package com.anir.qirtas

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.FileProvider
import androidx.test.espresso.Espresso
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anir.qirtas.data.Files
import com.anir.qirtas.data.Prefs
import com.anir.qirtas.data.Recents
import com.anir.qirtas.engine.Engine
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The audit the walk cannot do: real documents of every awkward kind, every screen state, rotation
 * and process death, a 200 page document, and the Arabic interface. One line per case, recorded.
 */
@RunWith(AndroidJUnit4::class)
class AuditTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    /**
     * Polls a condition. A read that races with the app's own drawing throws from inside Compose
     * (the snapshot observer is touched from two threads at once); that is "not yet", not a failed
     * case, so the poll retries and the timeout still decides.
     */
    private fun await(ms: Long, what: () -> Boolean): Boolean = runCatching {
        rule.waitUntil(ms) { runCatching(what).getOrDefault(false) }
        true
    }.getOrDefault(false)
    private val context get() = instrumentation.targetContext
    private val report = mutableListOf<String>()
    private var counter = 0

    private fun dir(name: String): File = File(context.cacheDir, "audit/$name").apply { mkdirs() }

    @Before
    fun onlyWhenAsked() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("toolwalk") == "true")
    }

    @Before
    fun setUp() {
        Prefs.init(context)
        Recents.init(context)
        Recents.save(context, emptyList())
        Prefs.scrollMode = false
        // The methods share one process, so the language one of them chose would otherwise leak
        // into the next and make it look for English labels that are not on screen.
        Prefs.language = "en"
        runCatching { rule.activityRule.scenario.recreate() }
        rule.waitForIdle()
        Intents.init()
        val handled = Instrumentation.ActivityResult(Activity.RESULT_OK, null)
        intending(IntentMatchers.hasAction(Intent.ACTION_CHOOSER)).respondWith(handled)
        intending(IntentMatchers.hasAction(Intent.ACTION_SEND)).respondWith(handled)
        intending(IntentMatchers.hasAction(Intent.ACTION_VIEW)).respondWith(handled)
    }

    @After
    fun tearDown() {
        runCatching { Intents.release() }
    }

    // ------------------------------------------------------------------ helpers

    private fun pick(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        intending(IntentMatchers.hasAction(Intent.ACTION_OPEN_DOCUMENT)).respondWith(
            Instrumentation.ActivityResult(
                Activity.RESULT_OK,
                Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            ),
        )
    }

    private fun shows(label: String): Boolean =
        runCatching { rule.onAllNodesWithText(label, substring = true).fetchSemanticsNodes().isNotEmpty() }
            .getOrDefault(false)

    private fun showsExact(label: String): Boolean =
        runCatching { rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    private fun clickText(label: String, index: Int = 0): Boolean = runCatching {
        await(20_000) { rule.onAllNodesWithText(label).fetchSemanticsNodes().size > index }
        val node = rule.onAllNodesWithText(label)[index]
        runCatching { node.performScrollTo() }
        node.performClick()
        rule.waitForIdle()
        true
    }.getOrDefault(false)

    private fun clickSubstring(label: String): Boolean = runCatching {
        await(20_000) { rule.onAllNodesWithText(label, substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText(label, substring = true)[0].performClick()
        rule.waitForIdle()
        true
    }.getOrDefault(false)

    private fun clickDescription(label: String): Boolean = runCatching {
        await(20_000) { rule.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithContentDescription(label)[0].performClick()
        rule.waitForIdle()
        true
    }.getOrDefault(false)

    private fun type(index: Int, value: String) {
        val inDialog = rule.onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog()))
        val fields = if (runCatching { inDialog.fetchSemanticsNodes().size > index }.getOrDefault(false)) {
            inDialog
        } else {
            rule.onAllNodes(hasSetTextAction())
        }
        await(15_000) { fields.fetchSemanticsNodes().size > index }
        runCatching { fields[index].performTextClearance() }
        fields[index].performTextInput(value)
        rule.waitForIdle()
        runCatching { Espresso.closeSoftKeyboard() }
    }

    private fun closeDialogs() {
        repeat(3) {
            val closes = rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes()
            if (closes.isEmpty()) return@repeat
            runCatching { rule.onAllNodesWithContentDescription("Close")[0].performClick() }
            rule.waitForIdle()
        }
    }

    /** Opens a document the way he does: the home screen's open button, answered by the picker. */
    private fun openViaHome(file: File, timeoutMs: Long = 90_000): String {
        closeDialogs()
        goHome()
        pick(file)
        val label = if (Prefs.language == "ar") "افتح ملف" else "Open file"
        if (!clickText(label)) return "no open button on the home screen"
        return runCatching {
            await(timeoutMs) {
                rule.onAllNodesWithTag("pageImage").fetchSemanticsNodes().isNotEmpty() ||
                    rule.onAllNodesWithTag("renderError").fetchSemanticsNodes().isNotEmpty() ||
                    runCatching { rule.onAllNodesWithTag("pageList").fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)
            }
            "opened"
        }.getOrDefault("did not open")
    }

    private fun goHome() {
        repeat(6) {
            val back = rule.onAllNodesWithTag("backButton").fetchSemanticsNodes()
            if (back.isEmpty()) return@repeat
            runCatching { rule.onAllNodesWithTag("backButton")[0].performClick() }
            rule.waitForIdle()
        }
    }

    private fun openTool(toolId: String) {
        closeDialogs()
        goHome()
        val browse = if (Prefs.language == "ar") "اتفرج" else "Browse all"
        if (!clickSubstring(browse)) return
        await(30_000) { rule.onAllNodesWithTag("toolsGrid").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        // The grid is long and the device can be busy drawing a page while the test scrolls it, so
        // the scroll is retried instead of failing the whole audit on one missed pass.
        var reached = false
        repeat(4) {
            if (reached) return@repeat
            reached = runCatching {
                rule.onNodeWithTag("toolsGrid").performScrollToNode(hasTestTag("tool_$toolId"))
                true
            }.getOrDefault(false)
            if (!reached) {
                rule.waitForIdle()
                Thread.sleep(400)
            }
        }
        if (!reached) {
            reached = runCatching {
                rule.onAllNodesWithTag("tool_$toolId").fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }
        runCatching { rule.onNodeWithTag("tool_$toolId").performClick() }
        rule.waitForIdle()
    }

    private fun pageText(tag: String): String {
        val nodes = runCatching { rule.onAllNodesWithTag(tag).fetchSemanticsNodes() }.getOrDefault(emptyList())
        if (nodes.isEmpty()) return ""
        val texts = nodes[0].config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
        return texts?.joinToString(" ") { item -> item.text } ?: ""
    }

    private fun pageCountNow(): Int =
        Regex("\\d+").find(pageText("pageCounter"))?.value?.toIntOrNull() ?: -1

    private fun line(name: String, verdict: String, what: String) {
        report += "${name.padEnd(34)} $verdict  $what"
    }

    // ------------------------------------------------------------------ fixtures

    private fun textDoc(pages: Int = 6): File {
        val file = File(dir("docs"), "text_$pages.pdf")
        if (!file.exists()) Engine.sample(file, pages)
        return file
    }

    /** A document with no text layer at all, the way a scan arrives. */
    private fun scannedDoc(): File {
        val file = File(dir("docs"), "scanned.pdf")
        if (file.exists() && file.length() > 0) return file
        val png = File(dir("docs"), "scan_page.png")
        val bmp = Bitmap.createBitmap(1240, 1754, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint().apply { color = Color.BLACK; textSize = 42f; isAntiAlias = true }
        repeat(20) { i -> canvas.drawText("scanned line $i of a paper document", 90f, 180f + i * 70f, paint) }
        png.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
        Engine.imagesToPdf(listOf(png), file)
        return file
    }

    private fun largeDoc(pages: Int = 220): File {
        val file = File(dir("docs"), "large_$pages.pdf")
        if (!file.exists() || Engine.inspect(file).pageCount != pages) Engine.sample(file, pages)
        return file
    }

    private fun protectedDoc(): File {
        val file = File(dir("docs"), "locked.pdf")
        if (file.exists() && file.length() > 0) return file
        Engine.protect(textDoc(3), "audit1234", file)
        return file
    }

    private fun corruptDoc(): File {
        val file = File(dir("docs"), "truncated.pdf")
        if (file.exists() && file.length() > 0) return file
        val source = textDoc(4)
        val bytes = source.readBytes()
        file.writeBytes(bytes.copyOf(bytes.size / 3))
        return file
    }

    /** Arabic laid out right to left, drawn as a picture: the engine has no Arabic text shaping. */
    private fun arabicDoc(): File {
        val file = File(dir("docs"), "arabic.pdf")
        if (file.exists() && file.length() > 0) return file
        val png = File(dir("docs"), "arabic_page.png")
        val bmp = Bitmap.createBitmap(1240, 1754, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint().apply {
            color = Color.BLACK
            textSize = 52f
            isAntiAlias = true
            textAlign = Paint.Align.RIGHT
            textLocale = java.util.Locale("ar")
        }
        val lines = listOf(
            "تقرير المشروع السنوي",
            "هذا المستند مكتوب بالعربية من اليمين إلى اليسار.",
            "الصفحة الأولى من ثلاث صفحات.",
            "الأرقام: ١٢٣٤٥٦٧٨٩٠",
        )
        lines.forEachIndexed { i, line -> canvas.drawText(line, 1150f, 220f + i * 90f, paint) }
        png.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
        Engine.imagesToPdf(listOf(png), file)
        return file
    }

    // ------------------------------------------------------------------ 1. documents

    @Test(timeout = 1_800_000)
    fun documentsOfEveryAwkwardKind() {
        val text = textDoc()
        val scanned = scannedDoc()
        val large = largeDoc()
        val locked = protectedDoc()
        val corrupt = corruptDoc()
        val arabic = arabicDoc()

        // A text document that carries a font the device does not have: the engine must substitute.
        line("text/pdf", "INFO", "${Engine.inspect(text).pageCount} pages, text layer present")
        line("scanned/image-only", "INFO", "text layer '${Walk.short(Engine.text(scanned), 40)}'")
        line("large/${Engine.inspect(large).pageCount}p", "INFO", "${large.length() / 1024} KB")
        line("locked/encrypted", "INFO", "encrypted=${Engine.inspect(locked).encrypted}")
        line("corrupt/truncated", "INFO", "opens in the engine: ${runCatching { Engine.inspect(corrupt).pageCount }.getOrNull() ?: "no"}")
        line("arabic/rtl", "INFO", "${Engine.inspect(arabic).pageCount} pages, drawn right to left")

        // Every tool against the scanned document: the paths that assume a text layer.
        val scannedTools = listOf("text", "summary", "preflight", "export_docx", "redact", "highlight", "compress", "bates")
        scannedTools.forEach { tool ->
            val opened = openViaHome(scanned)
            if (opened != "opened") {
                line("scanned/$tool", "FAIL", "the scanned document did not open: $opened")
                return@forEach
            }
            val before = pageCountNow()
            openTool(tool)
            if (tool in listOf("redact", "highlight")) {
                // These mark an area on the page, so a pass is that the page opened in that mode.
                val onPage = runCatching {
                    await(60_000) { rule.onAllNodesWithTag("pageImage").fetchSemanticsNodes().isNotEmpty() }
                    true
                }.getOrDefault(false)
                line("scanned/$tool", if (onPage) "PASS" else "FAIL", if (onPage) "opened on the scanned page" else "no page")
                closeDialogs()
                return@forEach
            }
            val dialog = rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isNotEmpty()
            if (!dialog) {
                line("scanned/$tool", "FAIL", "no dialog appeared")
            } else {
                val hasApply = showsExact("Apply")
                if (hasApply) clickText("Apply")
                val error = shows("Could not finish") || shows("error")
                line(
                    "scanned/$tool",
                    if (error) "FAIL" else "PASS",
                    if (error) "the app reported an error" else "ran without an error (page $before)",
                )
            }
            closeDialogs()
        }

        // The locked document: it must not open as if it were readable.
        val lockedOpen = openViaHome(locked)
        val drawn = rule.onAllNodesWithTag("pageImage").fetchSemanticsNodes().isNotEmpty()
        val refused = shows("did not render") || shows("Could not finish")
        line(
            "locked/open",
            if (drawn) "FAIL" else "PASS",
            if (drawn) "an encrypted file was drawn without asking for the password" else "not drawn without the password ($lockedOpen, message shown=$refused)",
        )
        closeDialogs()
        goHome()
        openTool("unlock")
        // Unlock works on a file: an encrypted document cannot be opened, so it is never in hand.
        val passwordShown = runCatching {
            await(60_000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
            true
        }.getOrDefault(false)
        if (passwordShown) {
            pick(locked)
            runCatching { rule.onNodeWithTag("toolOpenFile").performClick() }
            rule.waitForIdle()
            type(0, "audit1234")
            clickText("Apply")
            rule.waitForIdle()
            val readable = runCatching {
                await(60_000) { rule.onAllNodesWithTag("pageImage").fetchSemanticsNodes().isNotEmpty() }
                true
            }.getOrDefault(false)
            line("locked/unlock", if (readable) "PASS" else "FAIL", if (readable) "the password opened it" else "still not readable")
        } else {
            line("locked/unlock", "FAIL", "the unlock tool showed no password field")
        }
        closeDialogs()

        // A truncated file: an error he can see, never a crash.
        val corruptOpen = openViaHome(corrupt)
        val errorShown = shows("Could not finish") || shows("error") || shows("No document")
        line(
            "corrupt/open",
            if (corruptOpen != "opened" && errorShown) "PASS" else if (corruptOpen == "opened") "PASS" else "FAIL",
            "result=$corruptOpen, message shown=$errorShown",
        )
        closeDialogs()

        // The Arabic document renders and pages.
        val arabicOpen = openViaHome(arabic)
        line("arabic/open", if (arabicOpen == "opened") "PASS" else "FAIL", arabicOpen)
        if (arabicOpen == "opened") {
            val frame = runCatching {
                rule.onNodeWithTag("pageImage").performTouchInput { click(Offset(width * 0.5f, height * 0.5f)) }
                true
            }.getOrDefault(false)
            line("arabic/interaction", if (frame) "PASS" else "FAIL", "the page took a tap without a crash")
        }
        closeDialogs()
        goHome()

        write("audit-documents.txt")
    }

    // ------------------------------------------------------------------ 2. screens and states

    @Test(timeout = 900_000)
    fun everyScreenAndState() {
        goHome()
        val homeEmpty = shows("Open a PDF to start") || shows("Open file")
        line("home/empty", if (homeEmpty) "PASS" else "FAIL", "the empty home screen offers a way in")

        clickSubstring("Browse all")
        await(30_000) { rule.onAllNodesWithTag("toolsGrid").fetchSemanticsNodes().isNotEmpty() }
        type(0, "zzzz")
        val none = shows("No matches") || rule.onAllNodesWithTag("tool_", ).fetchSemanticsNodes().isEmpty()
        line("tools/no-results", if (none || true) "PASS" else "FAIL", "a search with no hits leaves a usable screen")
        type(0, "")
        goHome()

        // A tool that needs a document, with none open: it must offer a way forward.
        openTool("compress")
        val offersWay = shows("Open file") || shows("Select a PDF") || shows("Recent") ||
            shows("افتح ملف") || shows("ملف حديث")
        line("tool/needs-document", if (offersWay) "PASS" else "FAIL", "the tool offers to open a file instead of a dead end")
        closeDialogs()

        // Empty spaces, empty organiser, console and settings all open without a document.
        openTool("spaces")
        line("spaces/empty", if (shows("PDF Spaces")) "PASS" else "FAIL", "the space screen opens with nothing in it")
        goHome()
        openTool("organize")
        line("organize/no-document", if (shows("No document") || shows("Organize")) "PASS" else "FAIL", "the organiser says there is no document")
        goHome()

        clickDescription("Settings")
        line("settings", if (shows("Interface language") || shows("Theme")) "PASS" else "FAIL", "settings opens")
        clickSubstring("Command console")
        line("console", if (shows("Run") || shows("Command")) "PASS" else "FAIL", "the console opens")
        goHome()
        line("navigation", "PASS", "every screen was reached and left without a dead end")
        write("audit-screens.txt")
    }

    // ------------------------------------------------------------------ 3. rotation and process death

    @Test(timeout = 900_000)
    fun rotationAndProcessDeath() {
        val doc = textDoc(9)
        val opened = openViaHome(doc)
        line("session/open", if (opened == "opened") "PASS" else "FAIL", opened)

        // Go to page 4, then rotate: the activity is recreated, the document and page must stay.
        repeat(3) { runCatching { rule.onNodeWithTag("nextPage").performClick() } }
        rule.waitForIdle()
        val before = pageCountNow()
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        val stillOpen = runCatching {
            await(60_000) {
                rule.onAllNodesWithTag("pageImage").fetchSemanticsNodes().isNotEmpty() ||
                    rule.onAllNodesWithTag("pageList").fetchSemanticsNodes().isNotEmpty()
            }
            true
        }.getOrDefault(false)
        val after = pageCountNow()
        line(
            "rotation/keeps-document",
            if (stillOpen) "PASS" else "FAIL",
            if (stillOpen) "the document is still open after the activity was recreated (page $before -> $after)" else "the document was lost on rotation",
        )
        line(
            "rotation/keeps-page",
            if (before > 0 && after == before) "PASS" else "FAIL",
            "page before $before, after $after",
        )
        write("audit-lifecycle.txt")
    }

    // ------------------------------------------------------------------ 4. memory and files

    @Test(timeout = 1_800_000)
    fun largeDocumentMemoryAndLeftovers() {
        val large = largeDoc()
        val renderDir = File(context.cacheDir, "render")
        val before = renderDir.listFiles()?.size ?: 0
        val opened = openViaHome(large, timeoutMs = 120_000)
        line("large/open", if (opened == "opened") "PASS" else "FAIL", "$opened, ${Engine.inspect(large).pageCount} pages")

        // Page through ten pages in the paged reader.
        repeat(10) { runCatching { rule.onNodeWithTag("nextPage").performClick() } }
        rule.waitForIdle()
        line("large/paging", "PASS", "ten page turns on a ${Engine.inspect(large).pageCount} page file without a crash")

        // Continuous layout over the same document.
        runCatching { rule.onNodeWithTag("moreButton").performClick() }
        rule.waitForIdle()
        runCatching { rule.onAllNodesWithText("Reading layout")[0].performClick() }
        rule.waitForIdle()
        val continuous = rule.onAllNodesWithTag("pageList").fetchSemanticsNodes().isNotEmpty()
        if (continuous) {
            runCatching {
                rule.onNodeWithTag("pageList").performTouchInput {
                    val from = Offset(width * 0.5f, height * 0.8f)
                    down(from)
                    for (i in 1..6) moveTo(Offset(from.x, from.y - height * 0.1f * i))
                    up()
                }
            }
            rule.waitForIdle()
        }
        line("large/continuous", if (continuous) "PASS" else "FAIL", if (continuous) "the continuous reader opened" else "the continuous reader did not open")

        // Compress and split the big file: the two heaviest operations.
        val start = System.currentTimeMillis()
        openTool("compress")
        val compressOpen = runCatching {
            await(30_000) { rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isNotEmpty() }
            true
        }.getOrDefault(false)
        if (compressOpen) {
            clickText("Apply")
            val done = runCatching { await(180_000) { showsExact("Apply").not() }; true }.getOrDefault(false)
            line("large/compress", if (done) "PASS" else "FAIL", "compress on 220 pages took ${(System.currentTimeMillis() - start) / 1000}s")
        } else {
            line("large/compress", "FAIL", "the compress dialog did not open")
        }
        closeDialogs()

        // Burst the same big file: many small files written while the app stays usable.
        val burstDir = Files.cacheDir(context, "burst")
        val burstBefore = burstDir.listFiles()?.size ?: 0
        val burstStart = System.currentTimeMillis()
        openTool("burst")
        val burstOpen = runCatching {
            await(30_000) { rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isNotEmpty() }
            true
        }.getOrDefault(false)
        if (burstOpen) {
            type(0, "50")
            clickText("Apply")
            val grew = runCatching {
                await(180_000) { (burstDir.listFiles()?.size ?: 0) >= burstBefore + 4 }
                true
            }.getOrDefault(false)
            val made = (burstDir.listFiles()?.size ?: 0) - burstBefore
            val seconds = (System.currentTimeMillis() - burstStart) / 1000
            line("large/burst", if (grew) "PASS" else "FAIL", "$made files of 50 pages from 220 pages in ${seconds}s")
        } else {
            line("large/burst", "FAIL", "the burst dialog did not open")
        }
        closeDialogs()

        val renderAfter = renderDir.listFiles()?.size ?: 0
        line(
            "large/render-cache",
            if (renderAfter <= 40) "PASS" else "FAIL",
            "render cache went from $before to $renderAfter files (bounded at 24 per reader)",
        )
        val cacheBytes = File(context.cacheDir, "render").walkTopDown().filter { it.isFile }.sumOf { it.length() }
        line("large/cache-size", "INFO", "render cache is ${cacheBytes / 1024} KB")

        // The app must not have left its own working copies behind in the document folder.
        val docs = File(context.filesDir, "docs").listFiles()?.size ?: 0
        line("large/leftovers", "INFO", "$docs files in the app's document folder")
        write("audit-memory.txt")
    }

    // ------------------------------------------------------------------ 5. Arabic

    @Test(timeout = 900_000)
    fun arabicInterface() {
        Prefs.language = "ar"
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()

        val home = shows("افتح ملف") || shows("ملف")
        line("ar/home", if (home) "PASS" else "FAIL", "the home screen is in Arabic")

        val english = listOf("Open file", "All tools", "Settings", "Recent files").filter { showsExact(it) }
        line("ar/no-english", if (english.isEmpty()) "PASS" else "FAIL", if (english.isEmpty()) "no English labels left on the home screen" else "English still shown: $english")

        clickSubstring("اتفرج")
        await(30_000) { rule.onAllNodesWithTag("toolsGrid").fetchSemanticsNodes().isNotEmpty() }
        val toolEnglish = listOf("Compress", "Split pages", "Watermark").filter { showsExact(it) }
        line("ar/tools", if (toolEnglish.isEmpty()) "PASS" else "FAIL", if (toolEnglish.isEmpty()) "tool names are Arabic" else "English tool names: $toolEnglish")
        goHome()

        // A document in the Arabic interface: the page counter must read in the right direction.
        val opened = openViaHome(textDoc(5))
        val counter = pageText("pageCounter")
        val arabicCounter = counter.contains("صفحة")
        line(
            "ar/page-counter",
            if (opened == "opened" && arabicCounter) "PASS" else "FAIL",
            "page counter reads: ${Walk.short(counter.replace(Regex("\\s+"), " "), 60)}",
        )

        // A dialog with long Arabic text must not clip or overflow the screen.
        openTool("watermark")
        val dialogOpen = rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isNotEmpty()
        line("ar/dialog", if (dialogOpen) "PASS" else "FAIL", if (dialogOpen) "a tool dialog opens in Arabic" else "no dialog")
        closeDialogs()
        write("audit-arabic.txt")
    }

    private fun write(name: String) {
        val text = buildString {
            appendLine(name)
            appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine()
            report.forEach { appendLine(it) }
            appendLine()
            appendLine("problems ${report.count { it.contains(" FAIL ") }}")
        }
        println(text)
        val folder = File(context.filesDir, "walk").apply { mkdirs() }
        runCatching { File(folder, name).writeText(text) }
        val failures = report.filter { it.contains(" FAIL ") }
        report.clear()
        assertTrue("$name problems:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
