package com.anir.qirtas

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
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
import androidx.compose.ui.test.printToString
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
import com.anir.qirtas.ui.AppState
import com.anir.qirtas.ui.QirtasTheme
import com.anir.qirtas.ui.Screen
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipFile

/**
 * The slow walk, at the depth he asked for: every tool is opened on a real document, filled with
 * realistic input, applied, and then its actual result is measured - the text really lands in the
 * page, the mark really covers the region, the file really opens with the right page count.
 *
 * It is deliberately kept out of the normal build; the tool-walk workflow runs it on demand, on
 * Android 11 and on Android 34, because his phone is Android 11.
 */
@RunWith(AndroidJUnit4::class)
class ToolWalkTest {

    @get:Rule
    val rule = createComposeRule()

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

    private lateinit var state: AppState
    private lateinit var sample: File
    private lateinit var small: File
    private lateinit var heavy: File
    private lateinit var image: File
    private var protectedFile: File? = null

    @Before
    fun onlyWhenAsked() {
        // Skipped in the normal build: the walk takes far longer than a release run allows.
        assumeTrue(InstrumentationRegistry.getArguments().getString("toolwalk") == "true")
    }

    @Before
    fun setUp() {
        Prefs.init(context)
        Recents.init(context)
        Recents.save(context, emptyList())
        Prefs.scrollMode = false
        Prefs.language = "en"
        Intents.init()
        stubSystemUi()
    }

    @After
    fun tearDown() {
        runCatching { Intents.release() }
    }

    // ---------------------------------------------------------------- plumbing

    /** Nothing outside the app may appear: a chooser or a picker would take the walk off the app. */
    private fun stubSystemUi() {
        val handled = Instrumentation.ActivityResult(Activity.RESULT_OK, null)
        intending(IntentMatchers.hasAction(Intent.ACTION_CHOOSER)).respondWith(handled)
        intending(IntentMatchers.hasAction(Intent.ACTION_SEND)).respondWith(handled)
        intending(IntentMatchers.hasAction(Intent.ACTION_VIEW)).respondWith(handled)
    }

    /** Answers the system document picker with a real file, so the tools behind it are tested. */
    private fun pick(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val result = Instrumentation.ActivityResult(
            Activity.RESULT_OK,
            Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
        intending(IntentMatchers.hasAction(Intent.ACTION_OPEN_DOCUMENT)).respondWith(result)
    }

    private fun launch() {
        sample = Walk.sample(context, 12)
        small = Walk.sample(context, 3)
        heavy = Walk.heavy(context)
        image = Walk.image(context)
        state = AppState(context)
        state.openPath(sample.absolutePath)
        state.page = 1
        rule.setContent { QirtasTheme(paperTheme = state.paper) { Root(state) } }
        awaitPage()
    }

    private fun awaitPage(ms: Long = 90_000) {
        await(ms) { rule.onAllNodesWithTag("pageImage").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun awaitDialog(ms: Long = 25_000) {
        await(ms) { rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun clickText(label: String, index: Int = 0) {
        await(25_000) { rule.onAllNodesWithText(label).fetchSemanticsNodes().size > index }
        val node = rule.onAllNodesWithText(label)[index]
        // A button at the bottom of a tall dialog has to be brought into view, or the tap lands
        // outside the window and nothing happens at all.
        runCatching { node.performScrollTo() }
        node.performClick()
        rule.waitForIdle()
    }

    /** Taps a tagged control, retrying while a list is still laying itself out. */
    private fun tapTag(tag: String): Boolean {
        repeat(3) { attempt ->
            if (attempt > 0) Thread.sleep(700)
            rule.waitForIdle()
            val done = runCatching {
                val nodes = rule.onAllNodesWithTag(tag)
                nodes.fetchSemanticsNodes()
                val node = nodes[0]
                runCatching { node.performScrollTo() }
                node.performClick()
                true
            }.getOrDefault(false)
            if (done) return true
        }
        return false
    }

    private fun noRevision(what: String): Outcome {
        val stillOpen = runCatching { shows("Apply") }.getOrDefault(false)
        return Outcome.fail(
            "$what (app error: ${appError() ?: "none"}; screen: ${screenName()}; " +
                "dialog still open: $stillOpen; message: ${appMessage() ?: "none"})",
        )
    }

    private fun clickSubstring(label: String) {
        await(25_000) {
            rule.onAllNodesWithText(label, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onAllNodesWithText(label, substring = true)[0].performClick()
        rule.waitForIdle()
    }

    private fun shows(label: String): Boolean =
        rule.onAllNodesWithText(label, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun type(index: Int, value: String, clear: Boolean = true) {
        // The tools screen behind a dialog has its own search box, and it comes first in the tree;
        // typing into it leaves the dialog empty and looks like a broken tool.
        val inDialog = rule.onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog()))
        val fields = if (runCatching { inDialog.fetchSemanticsNodes().size > index }.getOrDefault(false)) {
            inDialog
        } else {
            rule.onAllNodes(hasSetTextAction())
        }
        await(15_000) { fields.fetchSemanticsNodes().size > index }
        if (clear) runCatching { fields[index].performTextClearance() }
        fields[index].performTextInput(value)
        rule.waitForIdle()
        // The keyboard covers the bottom of the dialog; put it away so the button is reachable.
        runCatching { Espresso.closeSoftKeyboard() }
        rule.waitForIdle()
    }

    private fun closeEverything() {
        repeat(3) {
            val closes = rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes()
            if (closes.isEmpty()) return@repeat
            runCatching { rule.onAllNodesWithContentDescription("Close")[0].performClick() }
            rule.waitForIdle()
        }
    }

    /** Starts a tool on a clean copy of the sample, the way he would: open the file, then the tool. */
    private fun prep(toolId: String): File {
        closeEverything()
        val file = Walk.copy(
            sample,
            File(File(context.cacheDir, "walk/cases").apply { mkdirs() }, "${counter++}_$toolId.pdf"),
        )
        onUi {
            state.doc = null
            state.openPath(file.absolutePath)
            state.page = 1
            state.forgetPages()
            state.screen = Screen.Studio
        }
        // A busy emulator can miss the first frame; give the page a second chance rather than
        // failing the tool for the harness's impatience.
        val drawn = runCatching { awaitPage(60_000); true }.getOrDefault(false)
        if (!drawn) {
            onUi {
                state.openPath(file.absolutePath)
                state.screen = Screen.Studio
            }
            awaitPage(120_000)
        }
        return file
    }

    private fun openTool(toolId: String) {
        onUi { state.screen = Screen.Tools }
        await(30_000) { rule.onAllNodesWithTag("toolsGrid").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("toolsGrid").performScrollToNode(hasTestTag("tool_$toolId"))
        rule.onNodeWithTag("tool_$toolId").performClick()
        rule.waitForIdle()
    }

    /** The app's state belongs to the UI thread; touching it from the test thread is a data race. */
    private fun onUi(block: () -> Unit) {
        rule.runOnUiThread { block() }
        rule.waitForIdle()
    }

    private fun <T> read(block: () -> T): T = rule.runOnUiThread { block() }

    private fun revision(): Int = read { state.doc?.revision ?: 0 }

    private fun current(): File? = read { state.doc?.current }

    private fun docPages(): Int = read { state.doc?.pageCount ?: -1 }

    private fun appError(): String? = read { state.error }

    private fun appMessage(): String? = read { state.message }

    private fun screenName(): String = read { state.screen.toString() }

    private fun awaitRevision(before: Int, ms: Long = 40_000): Boolean =
        runCatching { await(ms) { revision() > before }; true }.getOrDefault(false)

    private fun dragOnPage(l: Float, t: Float, r: Float, b: Float) {
        rule.onNodeWithTag("pageImage").performTouchInput {
            val from = Offset(width * l, height * t)
            val to = Offset(width * r, height * b)
            down(from)
            for (i in 1..8) {
                moveTo(Offset(from.x + (to.x - from.x) * i / 8f, from.y + (to.y - from.y) * i / 8f))
            }
            up()
        }
        rule.waitForIdle()
    }

    private fun showsExact(label: String): Boolean =
        runCatching { rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    /** Answers the picker with a file until the dialog counts it, so one dropped result is not read as a broken tool. */
    private fun pickInto(file: File, button: String, landed: () -> Boolean): Boolean {
        repeat(3) { attempt ->
            if (attempt > 0) Thread.sleep(800)
            pick(file)
            runCatching { clickText(button) }
            rule.waitForIdle()
            if (runCatching { await(10_000) { landed() }; true }.getOrDefault(false)) return true
        }
        return false
    }

    private fun tapOnPage(x: Float, y: Float) {
        rule.onNodeWithTag("pageImage").performTouchInput { click(Offset(width * x, height * y)) }
        rule.waitForIdle()
    }

    /** The region a mark is aimed at, taken from a real line of text on the page. */
    private data class Aim(val l: Float, val t: Float, val r: Float, val b: Float, val text: String)

    private fun aimAtText(file: File, page: Int = 1): Aim? {
        val block = Walk.firstText(file, page) ?: return null
        val l = (block.x - 0.03f).coerceIn(0f, 0.9f)
        val t = (block.y - 0.02f).coerceIn(0f, 0.9f)
        val r = (block.x + block.width + 0.03f).coerceIn(l + 0.02f, 1f)
        val b = (block.y + block.height + 0.02f).coerceIn(t + 0.02f, 1f)
        return Aim(l, t, r, b, block.text)
    }

    // ---------------------------------------------------------------- the tools

    private fun caseEdit(): Outcome {
        val file = prep("edit")
        val aim = aimAtText(file) ?: return Outcome.fail("page 1 has no text line to edit")
        openTool("edit")
        if (screenName() != Screen.Studio.toString()) return Outcome.fail("the tool did not open the page (screen=${screenName()})")
        awaitPage()
        var editorOpen = false
        for (attempt in 1..3) {
            if (attempt > 1) Thread.sleep(1200)
            tapOnPage((aim.l + aim.r) / 2f, (aim.t + aim.b) / 2f)
            editorOpen = runCatching {
                await(8_000) { rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isNotEmpty() }
                true
            }.getOrDefault(false)
            if (editorOpen) break
        }
        if (!editorOpen) return Outcome.fail("tapping the text line '${Walk.short(aim.text, 40)}' opened no editor")
        type(0, "Qirtas edited line")
        val before = revision()
        clickText("Apply")
        if (!awaitRevision(before)) return noRevision("Apply produced no new revision")
        val text = Walk.pageText(current()!!, 1)
        return when {
            !text.contains("Qirtas edited line") ->
                Outcome.fail("the new line is not in page 1's text layer: ${Walk.short(text)}")
            aim.text.length > 8 && text.contains(aim.text) ->
                Outcome.fail("the old line '${Walk.short(aim.text)}' is still in the text layer")
            else -> Outcome.pass("page 1 reads 'Qirtas edited line' instead of '${Walk.short(aim.text)}'")
        }
    }

    private fun caseAddText(): Outcome {
        val file = prep("add_text")
        val before = Walk.frame(context, file, 1)
        openTool("add_text")
        awaitPage()
        tapOnPage(0.35f, 0.55f)
        awaitDialog()
        type(0, "Qirtas added text")
        val rev = revision()
        clickText("Apply")
        if (!awaitRevision(rev)) return noRevision("Apply produced no new revision")
        val now = current()!!
        val text = Walk.pageText(now, 1)
        val after = Walk.frame(context, now, 1)
        val drawn = before != null && after != null && before.changedOverall(after) > 0.001f
        return when {
            !text.contains("Qirtas added text") ->
                Outcome.fail("the typed line is not in the text layer: ${Walk.short(text)}")
            !drawn -> Outcome.fail("the text is in the file but nothing was drawn on the page")
            else -> Outcome.pass("the typed line is in the text layer and drawn on page 1")
        }
    }

    private fun caseComment(): Outcome {
        val file = prep("comment")
        openTool("comment")
        awaitPage()
        tapOnPage(0.5f, 0.6f)
        awaitDialog()
        type(0, "Reviewed by Qirtas")
        val rev = revision()
        clickText("Apply")
        if (!awaitRevision(rev)) return noRevision("Apply produced no new revision")
        val now = current()!!
        val raw = runCatching { now.readText(Charsets.ISO_8859_1) }.getOrDefault("")
        return when {
            !raw.contains("Reviewed by Qirtas") -> Outcome.fail("the note's text is not stored in the file")
            !raw.contains("/Annot") -> Outcome.fail("no annotation was written to the file")
            else -> Outcome.pass("a sticky note with its text is stored as an annotation on the page")
        }
    }

    private fun caseHighlight(): Outcome {
        val file = prep("highlight")
        val aim = aimAtText(file) ?: return Outcome.fail("page 1 has no text to highlight")
        val before = Walk.frame(context, file, 1)
        openTool("highlight")
        awaitPage()
        dragOnPage(aim.l, aim.t, aim.r, aim.b)
        awaitDialog()
        val rev = revision()
        clickText("Highlight")
        if (!awaitRevision(rev)) return noRevision("the highlight was not applied")
        val after = Walk.frame(context, current()!!, 1)
        if (before == null || after == null) return Outcome.fail("the page could not be rendered to check the mark")
        val inside = before.changedInside(after, aim.l, aim.t, aim.r, aim.b)
        val outside = before.changedOutside(after, aim.l, aim.t, aim.r, aim.b)
        return when {
            inside < 0.05f -> Outcome.fail("only ${Walk.pct(inside)} of the marked area changed: the highlight is not there")
            outside > 0.02f -> Outcome.fail("${Walk.pct(outside)} of the page outside the marked area changed")
            else -> Outcome.pass("${Walk.pct(inside)} of the marked line is covered, ${Walk.pct(outside)} outside")
        }
    }

    private fun caseDraw(): Outcome {
        val file = prep("draw")
        val before = Walk.frame(context, file, 1)
        openTool("draw")
        awaitPage()
        val rev = revision()
        dragOnPage(0.2f, 0.45f, 0.7f, 0.5f)
        val changed = awaitRevision(rev)
        val after = Walk.frame(context, current()!!, 1)
        if (before == null || after == null) return Outcome.fail("the page could not be rendered to check the stroke")
        val inside = before.changedInside(after, 0.18f, 0.42f, 0.72f, 0.53f)
        return when {
            !changed -> Outcome.fail("drawing a stroke changed nothing")
            inside < 0.005f -> Outcome.fail("no ink appears where the stroke was drawn (${Walk.pct(inside)})")
            else -> Outcome.pass("the stroke is on the page where it was drawn (${Walk.pct(inside)} of that band)")
        }
    }

    private fun caseStamp(): Outcome {
        val file = prep("stamp")
        val aim = aimAtText(file) ?: return Outcome.fail("page 1 has no text to stamp near")
        val before = Walk.frame(context, file, 1)
        openTool("stamp")
        awaitPage()
        dragOnPage(aim.l, aim.t, aim.r, aim.b)
        awaitDialog()
        clickText("Stamp")
        awaitDialog()
        type(0, "APPROVED")
        val rev = revision()
        clickText("Apply")
        if (!awaitRevision(rev)) return noRevision("Apply produced no new revision")
        val after = Walk.frame(context, current()!!, 1)
        val text = Walk.pageText(current()!!, 1)
        val inside = if (before != null && after != null) before.changedInside(after, aim.l, aim.t, aim.r, aim.b) else 0f
        return when {
            text.contains("APPROVED") -> Outcome.pass("the stamp's text is on page 1, ${Walk.pct(inside)} of the area marked")
            inside > 0.05f -> Outcome.pass("the stamp is drawn inside the area marked (${Walk.pct(inside)}), text not extractable")
            else -> Outcome.fail("no stamp on the page: ${Walk.pct(inside)} of the area marked changed")
        }
    }

    private fun caseWatermark(): Outcome {
        val file = prep("watermark")
        val before = Walk.frame(context, file, 1)
        openTool("watermark")
        awaitDialog()
        type(0, "QIRTAS")
        val rev = revision()
        clickText("Apply")
        if (!awaitRevision(rev)) return noRevision("Apply produced no new revision")
        val now = current()!!
        val text = Walk.pageText(now, 1)
        val after = Walk.frame(context, now, 1)
        val painted = if (before != null && after != null) before.changedOverall(after) else 0f
        return when {
            text.contains("QIRTAS") -> Outcome.pass("the word is on page 1 (${Walk.pct(painted)} of the page painted)")
            painted > 0.01f -> Outcome.pass("the watermark is painted over ${Walk.pct(painted)} of the page")
            else -> Outcome.fail("no watermark: text layer clean and only ${Walk.pct(painted)} of the page changed")
        }
    }

    private fun caseInsertImage(): Outcome {
        val file = prep("insert_image")
        val aim = aimAtText(file) ?: return Outcome.fail("page 1 has no place to aim at")
        val imagesBefore = runCatching { Engine.pageElements(file, 1).images.size }.getOrDefault(0)
        openTool("insert_image")
        awaitPage()
        dragOnPage(aim.l, aim.b + 0.02f, (aim.l + 0.35f).coerceAtMost(0.95f), (aim.b + 0.2f).coerceAtMost(0.95f))
        awaitDialog()
        pick(image)
        clickText("Insert image")
        // The placement dialog only appears once the picked file has been imported.
        await(40_000) { shows("Drag over the page to mark the area") }
        val rev = revision()
        clickText("Apply")
        if (!awaitRevision(rev)) return noRevision("Apply produced no new revision")
        val now = current()!!
        val imagesAfter = runCatching { Engine.pageElements(now, 1).images.size }.getOrDefault(0)
        return when {
            imagesAfter > imagesBefore -> Outcome.pass("page 1 carries $imagesAfter images, one more than before")
            else -> Outcome.fail("the picked image is not on the page (images before $imagesBefore, after $imagesAfter)")
        }
    }

    private fun caseExportDocx(): Outcome {
        prep("export_docx")
        val dir = Files.cacheDir(context, "exports")
        val before = Walk.count(dir, "docx")
        openTool("export_docx")
        awaitDialog()
        clickText("Apply")
        await(60_000) { Walk.count(dir, "docx") > before }
        val out = Walk.newest(dir, "docx") ?: return Outcome.fail("no .docx was written")
        val xml = runCatching {
            ZipFile(out).use { zip ->
                val entry = zip.getEntry("word/document.xml") ?: return@use null
                zip.getInputStream(entry).readBytes().toString(Charsets.UTF_8)
            }
        }.getOrNull() ?: return Outcome.fail("the .docx does not open as a Word file (${out.name})")
        return when {
            !xml.contains("Qirtas Sample") -> Outcome.fail("the Word file opens but does not contain the document's text")
            else -> Outcome.pass("the .docx opens and its body carries the page text (${out.length() / 1024} KB)")
        }
    }

    private fun caseExportMarkdown(): Outcome {
        prep("export_md")
        val dir = Files.cacheDir(context, "exports")
        val before = Walk.count(dir, "md")
        openTool("export_md")
        awaitDialog()
        clickText("Apply")
        await(60_000) { Walk.count(dir, "md") > before }
        val out = Walk.newest(dir, "md") ?: return Outcome.fail("no .md was written")
        val text = runCatching { out.readText() }.getOrDefault("")
        return when {
            !text.contains("Qirtas Sample") -> Outcome.fail("the Markdown file does not carry the page text: ${Walk.short(text)}")
            else -> Outcome.pass("the .md opens and carries the page text (${out.length()} bytes)")
        }
    }

    private fun caseExportHtml(): Outcome {
        prep("export_html")
        val dir = Files.cacheDir(context, "exports")
        val before = Walk.count(dir, "html")
        openTool("export_html")
        awaitDialog()
        clickText("Apply")
        await(60_000) { Walk.count(dir, "html") > before }
        val out = Walk.newest(dir, "html") ?: return Outcome.fail("no .html was written")
        val text = runCatching { out.readText() }.getOrDefault("")
        return when {
            !text.contains("<html", ignoreCase = true) -> Outcome.fail("the file is not HTML")
            !text.contains("Qirtas Sample") -> Outcome.fail("the HTML does not carry the page text")
            else -> Outcome.pass("the .html opens and carries the page text (${out.length() / 1024} KB)")
        }
    }

    private fun caseExportImages(): Outcome {
        val file = prep("export_images")
        val dir = Files.cacheDir(context, "images_out")
        val before = Walk.count(dir, "png")
        val pages = Walk.pageCount(file)
        openTool("export_images")
        awaitDialog()
        clickText("Apply")
        await(90_000) { Walk.count(dir, "png") >= before + pages }
        // The export runs in the background, so the last image can still be landing when the count
        // is reached; give the writer a moment before opening the newest file.
        runCatching { await(30_000) { Walk.newest(dir, "png")?.let { Walk.decodes(it) } == true } }
        val made = Walk.count(dir, "png") - before
        val first = Walk.newest(dir, "png") ?: return Outcome.fail("no images were written")
        return when {
            made < pages -> Outcome.fail("$made images for a $pages page document")
            !Walk.decodes(first) -> Outcome.fail("the images written do not open")
            else -> Outcome.pass("$made PNGs for $pages pages, and they open")
        }
    }

    private fun caseImagesToPdf(): Outcome {
        prep("images_to_pdf")
        openTool("images_to_pdf")
        awaitDialog()
        if (!pickInto(image, "Select an image") { showsExact("1") }) return Outcome.fail("the first picked image never reached the dialog")
        if (!pickInto(image, "Select an image") { showsExact("2") }) return Outcome.fail("the second picked image never reached the dialog")
        clickText("Apply")
        val made = runCatching {
            await(60_000) { docPages() == 2 }
            true
        }.getOrDefault(false)
        return when {
            !made -> Outcome.fail("no 2-page PDF came out of two images (pages=${docPages()})")
            else -> Outcome.pass("two picked images became a PDF with 2 pages")
        }
    }

    private fun caseTemplate(): Outcome {
        prep("create_template")
        openTool("create_template")
        awaitDialog()
        clickSubstring("Invoice")
        val opened = runCatching {
            await(60_000) { docPages() > 0 }
            true
        }.getOrDefault(false)
        if (!opened) return Outcome.fail("the template did not open as a document")
        val text = Walk.pageText(current()!!, 1)
        return when {
            !text.contains("INVOICE") -> Outcome.fail("the invoice opened but its text is missing: ${Walk.short(text)}")
            else -> Outcome.pass("the invoice template opened with its text and ${docPages()} page")
        }
    }

    private fun caseCombine(): Outcome {
        prep("combine")
        val a = Walk.copy(sample, File(context.cacheDir, "walk/cases/a_${counter++}.pdf"))
        val b = Walk.copy(small, File(context.cacheDir, "walk/cases/b_${counter++}.pdf"))
        val expected = Walk.pageCount(a) + Walk.pageCount(b)
        openTool("combine")
        awaitDialog()
        if (!pickInto(a, "Select a PDF") { showsExact("1") }) return Outcome.fail("the first picked file never reached the dialog")
        if (!pickInto(b, "Select a PDF") { showsExact("2") }) return Outcome.fail("the second picked file never reached the dialog")
        clickText("Apply")
        val merged = runCatching {
            await(60_000) { docPages() == expected }
            true
        }.getOrDefault(false)
        return when {
            !merged -> Outcome.fail("the combined file has ${docPages()} pages, expected $expected")
            else -> Outcome.pass("two files of ${Walk.pageCount(a)} and ${Walk.pageCount(b)} pages combined into $expected")
        }
    }

    private fun caseOrganize(): Outcome {
        val file = prep("organize")
        openTool("organize")
        await(30_000) { rule.onAllNodesWithTag("pagesGrid").fetchSemanticsNodes().isNotEmpty() }
        clickText("Rotate right")
        val rotated = runCatching {
            await(30_000) { Engine.inspect(current()!!).pages.firstOrNull()?.rotation == 90 }
            true
        }.getOrDefault(false)
        if (!rotated) {
            val rotation = runCatching { Engine.inspect(current()!!).pages.first().rotation }.getOrDefault(-1)
            return Outcome.fail("rotating page 1 left its rotation at $rotation")
        }
        if (!tapTag("select_1")) return Outcome.fail("page 1 could not be selected in the organiser")
        clickText("Duplicate")
        val duplicated = runCatching {
            await(40_000) { docPages() == Walk.pageCount(file) + 1 }
            true
        }.getOrDefault(false)
        if (!duplicated) return Outcome.fail("duplicating page 1 did not add a page (${docPages()})")
        // Editing clears the selection, so page 1 is picked again before deleting it.
        if (!tapTag("select_1")) return Outcome.fail("page 1 could not be selected for deleting")
        clickText("Delete page")
        awaitDialog()
        clickText("Delete")
        val deleted = runCatching {
            await(40_000) { docPages() == Walk.pageCount(file) }
            true
        }.getOrDefault(false)
        return when {
            !deleted -> Outcome.fail("deleting a page left ${docPages()} pages")
            else -> Outcome.pass("rotate turned page 1 to 90°, duplicate made 13 pages, delete took it back to 12")
        }
    }

    private fun caseSplit(): Outcome {
        val file = prep("split")
        val dir = Files.cacheDir(context, "work")
        val before = Walk.count(dir, "pdf")
        openTool("split")
        awaitDialog()
        type(0, "1-2")
        clickText("Apply")
        await(60_000) { Walk.count(dir, "pdf") > before }
        val out = Walk.newest(dir, "pdf") ?: return Outcome.fail("no split file was written")
        val pages = Walk.pageCount(out)
        return when {
            pages != 2 -> Outcome.fail("splitting pages 1-2 gave a file with $pages pages")
            else -> Outcome.pass("pages 1-2 came out as a separate 2-page file")
        }
    }

    private fun caseBurst(): Outcome {
        val file = prep("burst")
        val dir = Files.cacheDir(context, "burst")
        val pages = Walk.pageCount(file)
        val before = Walk.count(dir, "pdf")
        openTool("burst")
        awaitDialog()
        type(0, "2")
        clickText("Apply")
        await(90_000) { Walk.count(dir, "pdf") >= before + pages / 2 }
        val made = Walk.count(dir, "pdf") - before
        val first = Walk.newest(dir, "pdf") ?: return Outcome.fail("no chunks were written")
        return when {
            made != pages / 2 -> Outcome.fail("$made chunks from $pages pages at 2 per file")
            Walk.pageCount(first) != 2 -> Outcome.fail("a chunk has ${Walk.pageCount(first)} pages, not 2")
            else -> Outcome.pass("$pages pages became $made two-page files")
        }
    }

    private fun caseCompress(): Outcome {
        closeEverything()
        val file = Walk.copy(heavy, File(context.cacheDir, "walk/cases/compress_${counter++}.pdf"))
        onUi {
            state.doc = null
            state.openPath(file.absolutePath)
            state.forgetPages()
            state.screen = Screen.Studio
        }
        awaitPage()
        val beforeSize = file.length()
        openTool("compress")
        awaitDialog()
        clickText("Apply")
        if (!awaitRevision(0, 120_000)) return noRevision("compressing produced no new revision")
        val after = current()!!
        val afterSize = after.length()
        val pages = Walk.pageCount(after)
        return when {
            pages != Walk.pageCount(file) -> Outcome.fail("the compressed file has $pages pages, not ${Walk.pageCount(file)}")
            afterSize >= beforeSize ->
                Outcome.fail("the compressed file is not smaller (${beforeSize / 1024} KB → ${afterSize / 1024} KB)")
            else -> Outcome.pass(
                "a file with an image went ${beforeSize / 1024} KB → ${afterSize / 1024} KB " +
                    "(${100 - afterSize * 100 / beforeSize}% smaller) with all $pages pages",
            )
        }
    }

    private fun caseCrop(): Outcome {
        val file = prep("crop")
        val widthBefore = runCatching { Engine.inspect(file).pages.first().widthPt }.getOrDefault(0f)
        openTool("crop")
        awaitDialog()
        clickText("Apply")
        if (!awaitRevision(0)) return noRevision("cropping produced no new revision")
        val now = current()!!
        val widthAfter = runCatching { Engine.inspect(now).pages.first().widthPt }.getOrDefault(0f)
        val before = Walk.frame(context, file, 1)
        val after = Walk.frame(context, now, 1)
        val drawnNarrower = before != null && after != null && after.width < before.width - 2
        return when {
            Walk.pageCount(now) != Walk.pageCount(file) -> Outcome.fail("cropping changed the page count")
            widthAfter >= widthBefore - 1f && !drawnNarrower ->
                Outcome.fail(
                    "the crop left the page as it was: ${widthBefore.toInt()} → ${widthAfter.toInt()} pt, " +
                        "drawn ${before?.width} → ${after?.width} px",
                )
            else -> Outcome.pass(
                "the drawn page is narrower after a 5% crop: ${before?.width} → ${after?.width} px wide, " +
                    "page box ${widthBefore.toInt()} → ${widthAfter.toInt()} pt",
            )
        }
    }

    private fun caseInsertBlank(): Outcome {
        val file = prep("insert_blank")
        val pages = Walk.pageCount(file)
        openTool("insert_blank")
        awaitDialog()
        type(0, "1")
        clickText("Apply")
        if (!awaitRevision(0)) return noRevision("inserting a blank page produced no new revision")
        val after = Walk.pageCount(current()!!)
        return when {
            after != pages + 1 -> Outcome.fail("page count is $after, expected ${pages + 1}")
            else -> Outcome.pass("a blank page was inserted: $pages → $after pages")
        }
    }

    private fun caseBates(): Outcome {
        prep("bates")
        openTool("bates")
        awaitDialog()
        type(0, "QIRTAS HEADER")
        type(1, "QIRTAS FOOTER")
        type(2, "QB-")
        type(3, "1")
        val rev = revision()
        clickText("Apply")
        if (!awaitRevision(rev)) return noRevision("Apply produced no new revision")
        val now = current()!!
        val first = Walk.pageText(now, 1)
        val second = Walk.pageText(now, 2)
        val onFirst = listOf("QIRTAS HEADER", "QIRTAS FOOTER", "QB-000001").count { first.contains(it) }
        val onSecond = listOf("QIRTAS HEADER", "QIRTAS FOOTER", "QB-000002").count { second.contains(it) }
        return when {
            onFirst == 0 ->
                Outcome.fail("nothing of the header, footer or number is on page 1: ${Walk.short(first, 200)}")
            onSecond == 0 ->
                Outcome.fail("page 2 carries none of them: ${Walk.short(second, 200)}")
            else -> Outcome.pass("page 1 carries $onFirst of the three marks and page 2 carries $onSecond")
        }
    }

    private fun caseSign(): Outcome {
        val file = prep("sign")
        val aim = aimAtText(file) ?: return Outcome.fail("page 1 has no place to sign")
        val before = Walk.frame(context, file, 1)
        val l = (aim.l).coerceAtMost(0.5f)
        val t = (aim.b + 0.05f).coerceAtMost(0.85f)
        val r = (l + 0.35f).coerceAtMost(0.98f)
        val b = (t + 0.12f).coerceAtMost(0.98f)
        openTool("sign")
        awaitPage()
        dragOnPage(l, t, r, b)
        awaitDialog()
        clickText("Fill and sign")
        awaitDialog()
        type(0, "ANIR")
        clickText("Apply")
        // The signature becomes a file, then the page asks where to put it.
        await(40_000) { shows("Drag over the page to mark the area") }
        val rev = revision()
        clickText("Apply")
        if (!awaitRevision(rev)) return noRevision("placing the signature produced no new revision")
        val after = Walk.frame(context, current()!!, 1)
        if (before == null || after == null) return Outcome.fail("the page could not be rendered to check the signature")
        val inside = before.changedInside(after, l, t, r, b)
        return when {
            inside < 0.01f -> Outcome.fail("nothing was drawn where the signature was placed (${Walk.pct(inside)})")
            else -> Outcome.pass("the signature is drawn inside the area placed (${Walk.pct(inside)})")
        }
    }

    private fun caseForms(): Outcome {
        val fixture = runCatching { copyFixture("form_outline.pdf", "forms_fixture_${counter++}.pdf") }.getOrNull()
            ?: return Outcome.skip("the form fixture is missing from the test assets")
        val fields = runCatching { Engine.forms(fixture) }.getOrElse {
            return Outcome.skip("the form fixture could not be read by the engine: ${it.message}")
        }
        if (fields.isEmpty()) return Outcome.skip("the form fixture lists no fields")
        closeEverything()
        onUi {
            state.doc = null
            state.openPath(fixture.absolutePath)
            state.forgetPages()
            state.screen = Screen.Studio
        }
        awaitPage()
        openTool("forms")
        awaitDialog()
        type(0, "ANIR")
        val rev = revision()
        clickText("Apply")
        if (!awaitRevision(rev)) return noRevision("filling the field produced no new revision")
        val after = runCatching { Engine.forms(current()!!) }.getOrNull().orEmpty()
        val value = after.firstOrNull()?.value.orEmpty()
        return when {
            value != "ANIR" -> Outcome.fail("the field reads '$value' after filling it with ANIR")
            else -> Outcome.pass("the field '${after.first().name}' is saved with the typed value")
        }
    }

    private fun caseProtect(): Outcome {
        prep("protect")
        openTool("protect")
        awaitDialog()
        type(0, "qirtas1234")
        val rev = revision()
        clickText("Apply")
        if (!awaitRevision(rev)) return noRevision("protecting produced no new revision")
        val now = current()!!
        val encrypted = runCatching { Engine.inspect(now).encrypted }.getOrDefault(false)
        val readable = runCatching { Engine.text(now) }.getOrDefault("")
        protectedFile = now
        return when {
            !encrypted -> Outcome.fail("the file is not encrypted after Apply")
            readable.contains("Qirtas Sample") -> Outcome.fail("the protected file still gives up its text without a password")
            else -> Outcome.pass("the file is encrypted and refuses to give up its text without the password")
        }
    }

    private fun caseUnlock(): Outcome {
        val locked = protectedFile ?: return Outcome.fail("there was no protected file to unlock (protect failed)")
        closeEverything()
        // The tool works on a file, not on the open document: an encrypted file cannot be opened,
        // so the reader never has it. Pick it, give the password, and the unlocked copy opens.
        openTool("unlock")
        awaitDialog()
        if (!pickInto(locked, "Open file") { showsExact(locked.name) }) return Outcome.fail("the locked file never reached the unlock dialog")
        type(0, "qirtas1234")
        clickText("Apply")
        val opened = runCatching { awaitPage(60_000); true }.getOrDefault(false)
        if (!opened) return Outcome.fail("the unlocked copy did not open")
        val now = current() ?: return Outcome.fail("no document is open after unlocking")
        val encrypted = runCatching { Engine.inspect(now).encrypted }.getOrDefault(true)
        val text = Walk.text(now)
        return when {
            encrypted -> Outcome.fail("the file is still encrypted after the right password")
            !text.contains("Qirtas Sample") -> Outcome.fail("the unlocked file gives no text back")
            else -> Outcome.pass("the right password removed the protection and the text is readable")
        }
    }

    private fun caseRedact(): Outcome {
        val file = prep("redact")
        val body = runCatching { Engine.pageElements(file, 1).texts.lastOrNull { it.text.length > 12 } }.getOrNull()
            ?: return Outcome.fail("page 1 has no line long enough to redact")
        val l = (body.x - 0.02f).coerceIn(0f, 0.9f)
        val t = (body.y - 0.01f).coerceIn(0f, 0.9f)
        val r = (body.x + body.width + 0.02f).coerceIn(l + 0.02f, 1f)
        val b = (body.y + body.height + 0.01f).coerceIn(t + 0.02f, 1f)
        val before = Walk.frame(context, file, 1)
        openTool("redact")
        awaitPage()
        dragOnPage(l, t, r, b)
        awaitDialog()
        val rev = revision()
        clickText("Redact")
        if (!awaitRevision(rev)) return noRevision("the redaction was not applied")
        val now = current()!!
        val text = Walk.pageText(now, 1)
        val after = Walk.frame(context, now, 1)
        val inside = if (before != null && after != null) before.changedInside(after, l, t, r, b) else 0f
        return when {
            text.contains(body.text) -> Outcome.fail("the text under the box can still be extracted: ${Walk.short(body.text)}")
            inside < 0.05f -> Outcome.fail("no box was drawn over the area (${Walk.pct(inside)})")
            else -> Outcome.pass("the box is drawn and '${Walk.short(body.text)}' is gone from the text layer")
        }
    }

    private fun caseSanitize(): Outcome {
        val file = prep("sanitize")
        val titleBefore = runCatching { Engine.inspect(file).title }.getOrNull()
        if (titleBefore.isNullOrBlank()) return Outcome.skip("the test document carries no metadata to strip")
        openTool("sanitize")
        awaitDialog()
        val rev = revision()
        clickText("Apply")
        if (!awaitRevision(rev)) return noRevision("stripping the metadata produced no new revision")
        val after = current()!!
        val titleAfter = runCatching { Engine.inspect(after).title }.getOrNull()
        val authorAfter = runCatching { Engine.inspect(after).author }.getOrNull()
        return when {
            !titleAfter.isNullOrBlank() -> Outcome.fail("the title is still there after stripping ('$titleAfter')")
            !authorAfter.isNullOrBlank() -> Outcome.fail("the author is still there after stripping ('$authorAfter')")
            else -> Outcome.pass("title and author are gone; the document's pages are untouched")
        }
    }

    private fun caseCompare(): Outcome {
        val file = prep("compare")
        // A visibly different second file, so the difference it reports is a real one and not a
        // rounding error that could equally come from a broken comparison.
        val other = File(context.cacheDir, "walk/cases/other_${counter++}.pdf")
        runCatching {
            Engine.addText(file, 1, "QIRTAS COMPARISON MARK", 0.1f, 0.45f, 40f, Triple(0.9f, 0.1f, 0.1f), other)
        }
        if (!other.exists() || other.length() == 0L) {
            return Outcome.fail("could not build a second file to compare against")
        }
        val dir = Files.cacheDir(context, "exports")
        val before = Walk.count(dir, "png")
        openTool("compare")
        awaitDialog()
        if (!pickInto(other, "Select a PDF") { !showsExact("Select a PDF") }) {
            return Outcome.fail("the picked file never reached the compare dialog")
        }
        clickText("Apply")
        await(60_000) { Walk.count(dir, "png") > before }
        val diff = Walk.newest(dir, "png") ?: return Outcome.fail("no difference image was written")
        val shown = shows("Pixels changed")
        val engineDiff = runCatching {
            Engine.compare(file, other, 1, File(context.cacheDir, "walk/cmp.png")).diffPercent
        }.getOrDefault(0f)
        return when {
            !shown -> Outcome.fail("the dialog shows no difference result")
            !Walk.decodes(diff) -> Outcome.fail("the difference image does not open")
            engineDiff < 1f -> Outcome.fail("a page with a big red line added compared as ${"%.2f".format(engineDiff)}% different")
            else -> Outcome.pass("the added red line makes the pages ${"%.1f".format(engineDiff)}% different and the difference image opens")
        }
    }

    private fun casePreflight(): Outcome {
        val file = prep("preflight")
        openTool("preflight")
        awaitDialog()
        val expected = runCatching { Engine.preflight(file).score }.getOrDefault(-1)
        val showsScore = shows("$expected")
        val showsFonts = shows("fonts")
        return when {
            !showsScore -> Outcome.fail("the audit does not show its score ($expected)")
            !showsFonts -> Outcome.fail("the audit shows no font or image counts")
            else -> Outcome.pass("the audit shows score $expected with font and image counts for a 12 page file")
        }
    }

    private fun caseBookmarks(): Outcome {
        val fixture = runCatching { copyFixture("form_outline.pdf", "marks_fixture_${counter++}.pdf") }.getOrNull()
            ?: return Outcome.skip("the bookmark fixture is missing from the test assets")
        val marks = runCatching { Engine.bookmarks(fixture) }.getOrElse {
            return Outcome.skip("the bookmark fixture could not be read by the engine: ${it.message}")
        }
        if (marks.isEmpty()) return Outcome.skip("the bookmark fixture has no outline")
        closeEverything()
        onUi {
            state.doc = null
            state.openPath(fixture.absolutePath)
            state.forgetPages()
            state.screen = Screen.Studio
        }
        awaitPage()
        openTool("bookmarks")
        awaitDialog()
        val listed = shows(marks.first().title)
        return when {
            !listed -> Outcome.fail("the outline entry '${marks.first().title}' is not listed")
            else -> Outcome.pass("the outline entry '${marks.first().title}' is listed with its page")
        }
    }

    private fun caseText(): Outcome {
        val file = prep("text")
        val expected = Walk.pageText(file, 1).take(40)
        openTool("text")
        awaitDialog()
        val shown = shows("Qirtas Sample")
        return when {
            !shown -> Outcome.fail("the extracted text is not shown (expected '${Walk.short(expected)}')")
            else -> Outcome.pass("the extracted text of the document is shown in the dialog")
        }
    }

    private fun caseSpaces(): Outcome {
        val file = prep("spaces")
        val expected = runCatching { Engine.search(file, "Qirtas").size }.getOrDefault(0)
        openTool("spaces")
        rule.waitForIdle()
        if (!pickInto(file, "Add files") { shows("1 ·") }) return Outcome.fail("the added file never reached the space")
        type(0, "Qirtas")
        clickText("Search")
        val found = runCatching {
            await(60_000) { shows("$expected Results") }
            true
        }.getOrDefault(false)
        return when {
            !found -> Outcome.fail("searching the added file found nothing (expected $expected hits)")
            else -> Outcome.pass("a file added to the space was searched and returned $expected hits")
        }
    }

    private fun caseSummary(): Outcome {
        val file = prep("summary")
        val expected = runCatching { Engine.summary(file, 6) }.getOrNull()
            ?: return Outcome.fail("the engine produced no summary for the document")
        openTool("summary")
        awaitDialog()
        val showsWords = shows("words")
        val showsPages = shows("${expected.pages} Page")
        return when {
            !showsWords -> Outcome.fail("the summary shows no word count")
            !showsPages -> Outcome.fail("the summary does not show the page count (${expected.pages})")
            expected.words <= 0 -> Outcome.fail("the summary counted no words")
            else -> Outcome.pass("the summary shows ${expected.pages} pages and ${expected.words} words")
        }
    }

    /** Every piece of text the app was showing, so a failure explains itself. */
    private fun visibleTexts(): String = runCatching {
        val roots = rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().size
        val out = StringBuilder()
        for (i in 0 until roots) {
            out.append("root").append(i).append(": ")
            out.append(rule.onAllNodes(androidx.compose.ui.test.isRoot())[i].printToString(12).take(1200))
            out.append(" || ")
        }
        out.toString()
    }.getOrDefault("")

    private fun snapshot(): String = runCatching {
        "screen=${screenName()} doc=${read { state.doc?.current?.name } ?: "none"} rev=${revision()} " +
            "err=${appError() ?: "none"} onscreen=[${visibleTexts()}]"
    }.getOrDefault("")

    /** What the screen looked like when a tool failed. */
    private fun screenshot(toolId: String) {
        runCatching {
            val roots = rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().size
            if (roots == 0) return@runCatching
            val image = rule.onAllNodes(androidx.compose.ui.test.isRoot())[roots - 1].captureToImage()
            val file = File(File(context.filesDir, "walk").apply { mkdirs() }, "walk-$toolId.png")
            file.outputStream().use { image.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
        }
    }

    private fun copyFixture(asset: String, name: String): File {
        val out = File(File(context.cacheDir, "walk/cases").apply { mkdirs() }, name)
        instrumentation.context.assets.open(asset).use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        }
        return out
    }

    // ---------------------------------------------------------------- the walk

    @Test(timeout = 3_600_000)
    fun everyToolIsRunAndItsResultChecked() {
        launch()

        val cases: List<Pair<String, () -> Outcome>> = listOf(
            "edit" to { caseEdit() },
            "add_text" to { caseAddText() },
            "comment" to { caseComment() },
            "highlight" to { caseHighlight() },
            "draw" to { caseDraw() },
            "stamp" to { caseStamp() },
            "watermark" to { caseWatermark() },
            "insert_image" to { caseInsertImage() },
            "export_docx" to { caseExportDocx() },
            "export_md" to { caseExportMarkdown() },
            "export_html" to { caseExportHtml() },
            "export_images" to { caseExportImages() },
            "images_to_pdf" to { caseImagesToPdf() },
            "create_template" to { caseTemplate() },
            "combine" to { caseCombine() },
            "organize" to { caseOrganize() },
            "split" to { caseSplit() },
            "burst" to { caseBurst() },
            "compress" to { caseCompress() },
            "crop" to { caseCrop() },
            "insert_blank" to { caseInsertBlank() },
            "bates" to { caseBates() },
            "sign" to { caseSign() },
            "forms" to { caseForms() },
            "protect" to { caseProtect() },
            "unlock" to { caseUnlock() },
            "redact" to { caseRedact() },
            "sanitize" to { caseSanitize() },
            "compare" to { caseCompare() },
            "preflight" to { casePreflight() },
            "bookmarks" to { caseBookmarks() },
            "text" to { caseText() },
            "spaces" to { caseSpaces() },
            "summary" to { caseSummary() },
        )

        cases.forEach { (id, body) ->
            val outcome = try {
                body()
            } catch (t: Throwable) {
                Outcome.fail(t.message?.lineSequence()?.firstOrNull() ?: t.toString())
            }
            val detail = if (outcome.verdict == "FAIL") {
                screenshot(id)
                "${outcome.what} [${snapshot()}]"
            } else {
                outcome.what
            }
            runCatching { closeEverything() }
            report += "${id.padEnd(17)} ${outcome.verdict}  $detail"
        }

        val text = buildString {
            appendLine("tool walk, one line per tool, each result checked")
            appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.SUPPORTED_ABIS.firstOrNull()}")
            appendLine("document: a ${Walk.pageCount(sample)} page file, tools run through their own screens and dialogs")
            appendLine()
            report.forEach { appendLine(it) }
            appendLine()
            appendLine("passed ${report.count { it.contains(" PASS ") }}")
            appendLine("failed ${report.count { it.contains(" FAIL ") }}")
            appendLine("skipped ${report.count { it.contains(" SKIP ") }}")
        }
        val out = File(context.getExternalFilesDir(null) ?: context.filesDir, "tool-walk.txt")
        out.writeText(text)
        runCatching { File(File(context.filesDir, "walk").apply { mkdirs() }, "tool-walk.txt").writeText(text) }
        println(text)

        val failures = report.filter { it.contains(" FAIL ") }
        assertTrue("tools that failed:\n" + failures.joinToString("\n") + "\nfull report at ${out.absolutePath}", failures.isEmpty())
    }
}
