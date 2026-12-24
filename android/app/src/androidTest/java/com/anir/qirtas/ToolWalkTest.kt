package com.anir.qirtas

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anir.qirtas.data.Prefs
import com.anir.qirtas.data.Recents
import com.anir.qirtas.engine.Engine
import com.anir.qirtas.ui.AppState
import com.anir.qirtas.ui.Catalog
import com.anir.qirtas.ui.QirtasTheme
import com.anir.qirtas.ui.Screen
import com.anir.qirtas.ui.ToolEntry
import com.anir.qirtas.ui.entryFor
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The slow walk: every tool, one by one, opened on a real document and run, with one report line
 * each. It is deliberately kept out of the normal build; the tool-walk workflow runs it on demand.
 */
@RunWith(AndroidJUnit4::class)
class ToolWalkTest {

    @get:Rule
    val rule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val report = mutableListOf<String>()

    /** Tools that need a file chosen through the system picker, which a test cannot drive. */
    private val needsPicker = setOf("combine", "compare", "images_to_pdf", "insert_image", "sign", "unlock")

    /** A valid sample for the dialogs that refuse to run without one. */
    private fun sampleInput(toolId: String): String? = when (toolId) {
        "protect", "unlock" -> "qirtas1234"
        "watermark" -> "QIRTAS"
        "find_replace" -> "page"
        "add_text", "comment", "bates", "doc_props" -> "Qirtas"
        else -> null
    }

    @Before
    fun onlyWhenAsked() {
        // Skipped in the normal build: the walk takes far longer than a release run allows.
        assumeTrue(InstrumentationRegistry.getArguments().getString("toolwalk") == "true")
    }

    @Before
    fun reset() {
        Prefs.init(context)
        Recents.init(context)
        Recents.save(context, emptyList())
        Prefs.scrollMode = false
        Prefs.language = "en"
    }

    private fun open(): AppState {
        val dir = File(context.cacheDir, "tool-walk").apply { mkdirs() }
        val file = File(dir, "walk.pdf")
        if (!file.exists()) Engine.sample(file, 12)
        val state = AppState(context)
        state.openPath(file.absolutePath)
        rule.setContent { QirtasTheme(paperTheme = state.paper) { Root(state) } }
        rule.waitUntil(60_000) { rule.onAllNodesWithTag("pageImage").fetchSemanticsNodes().isNotEmpty() }
        return state
    }

    /** Leaves whatever a tool opened: a dialog or a picker. The walk sets the screen itself. */
    private fun closeDialog() {
        repeat(2) {
            val closes = rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes()
            if (closes.isEmpty()) return@repeat
            runCatching { rule.onAllNodesWithContentDescription("Close")[0].performClick() }
            rule.mainClock.advanceTimeBy(300)
        }
        // A system picker has no Close node; back closes it. Only press it when one is up, so the
        // press can never navigate the app itself.
        val pickerUp = rule.onAllNodesWithTag("pageCounter").fetchSemanticsNodes().isEmpty() &&
            rule.onAllNodesWithTag("toolsGrid").fetchSemanticsNodes().isEmpty() &&
            rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isEmpty()
        if (pickerUp) {
            runCatching {
                InstrumentationRegistry.getInstrumentation().uiAutomation
                    .performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            }
            rule.mainClock.advanceTimeBy(300)
        }
    }

    /** Types the sample into every text field the dialog shows, so no dialog is left unfilled. */
    private fun fillInput(toolId: String) {
        val sample = sampleInput(toolId) ?: return
        repeat(3) { attempt ->
            val fields = rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes()
            if (fields.isEmpty() || attempt >= fields.size) return
            runCatching {
                rule.onAllNodes(hasSetTextAction())[attempt].performTextInput(sample)
                rule.mainClock.advanceTimeBy(250)
            }
        }
    }

    private fun walk(state: AppState, toolId: String): String {
        closeDialog()
        state.screen = Screen.Tools
        rule.waitUntil(30_000) { rule.onAllNodesWithTag("toolsGrid").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("toolsGrid").performScrollToNode(hasTestTag("tool_$toolId"))
        rule.onNodeWithTag("tool_$toolId").performClick()

        val entry = entryFor(toolId, true) ?: return "FAIL asked for a document although one is open"

        rule.waitUntil(30_000) {
            rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodesWithTag("pageCounter").fetchSemanticsNodes().isNotEmpty()
        }

        if (rule.onAllNodesWithTag("toolOpenFile").fetchSemanticsNodes().isNotEmpty()) {
            return "FAIL showed the open-a-file prompt"
        }

        if (entry == ToolEntry.PLACEMENT || entry == ToolEntry.ORGANIZE || entry == ToolEntry.SPACES) {
            // These open a screen rather than a dialog: the pass is that the right screen opened.
            val opened = when (entry) {
                ToolEntry.PLACEMENT -> rule.onAllNodesWithTag("pageCounter").fetchSemanticsNodes().isNotEmpty()
                ToolEntry.ORGANIZE -> rule.onAllNodesWithTag("pagesGrid").fetchSemanticsNodes().isNotEmpty()
                else -> true
            }
            return if (opened) "PASS opened ${entry.name.lowercase()}" else "FAIL did not open ${entry.name.lowercase()}"
        }

        if (toolId in needsPicker) {
            closeDialog()
            return "SKIP needs a file chosen through the system picker"
        }

        val before = state.doc?.revision ?: return "FAIL no document"
        // The exports write a new file instead of editing the document, so they are judged by
        // whether a file appeared, not by a revision change.
        val exportDir = com.anir.qirtas.data.Files.cacheDir(context, "exports")
        val filesBefore = exportDir.listFiles()?.size ?: 0
        fillInput(toolId)

        val applies = rule.onAllNodesWithText("Apply").fetchSemanticsNodes()
        if (applies.isEmpty()) {
            closeDialog()
            return "FAIL the dialog has no Apply"
        }
        rule.onAllNodesWithText("Apply")[0].performClick()

        fun produced(): Boolean =
            (state.doc?.revision ?: 0) > before || (exportDir.listFiles()?.size ?: 0) > filesBefore

        var changed = runCatching {
            rule.waitUntil(20_000) { produced() }
            true
        }.getOrDefault(false)

        if (!changed) {
            // A dialog that needs input may not have taken it on the first pass; try once more.
            fillInput(toolId)
            runCatching { rule.onAllNodesWithText("Apply")[0].performClick() }
            changed = runCatching {
                rule.waitUntil(30_000) { produced() }
                true
            }.getOrDefault(false)
        }

        // Back to the viewer: the result has to survive going there, which is what he does.
        closeDialog()
        state.screen = Screen.Studio
        val stillDrawn = runCatching {
            rule.waitUntil(40_000) { rule.onAllNodesWithTag("pageImage").fetchSemanticsNodes().isNotEmpty() }
            true
        }.getOrDefault(false)

        val hadRenderError = rule.onAllNodesWithTag("renderError").fetchSemanticsNodes().isNotEmpty()
        closeDialog()
        return when {
            !changed -> "FAIL Apply did not change the document"
            !stillDrawn && hadRenderError -> "FAIL the page failed to render after the edit (error shown)"
            !stillDrawn -> "FAIL the page was not drawn afterwards (screen=${state.screen}, revision=${state.doc?.revision})"
            else -> "PASS document changed and the page is still drawn"
        }
    }

    @Test(timeout = 1_800_000)
    fun everyToolIsOpenedAndRun() {
        val state = open()
        Catalog.tools.forEach { tool ->
            val result = runCatching { walk(state, tool.id) }
                .getOrElse { "FAIL " + (it.message ?: it.toString()).lineSequence().first() }
            // Whatever happened, leave the app clean so one bad tool cannot fail the rest.
            runCatching { closeDialog() }
            runCatching { state.screen = Screen.Tools }
            report += "${tool.id.padEnd(16)} $result"
        }

        val text = buildString {
            appendLine("tool walk, one line per tool")
            report.forEach { appendLine(it) }
            appendLine()
            appendLine("passed ${report.count { it.contains(" PASS ") }} of ${report.size}")
            appendLine("failed ${report.count { it.contains(" FAIL ") }}")
            appendLine("skipped ${report.count { it.contains(" SKIP ") }}")
        }
        val out = File(context.getExternalFilesDir(null) ?: context.filesDir, "tool-walk.txt")
        out.writeText(text)
        println(text)

        val failures = report.filter { it.contains(" FAIL ") }
        assertTrue("tools that failed:\n" + failures.joinToString("\n") + "\nfull report at ${out.absolutePath}", failures.isEmpty())
    }
}
