package com.anir.qirtas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anir.qirtas.data.Prefs
import com.anir.qirtas.data.Recents
import com.anir.qirtas.engine.Engine
import com.anir.qirtas.ui.AppState
import com.anir.qirtas.ui.Catalog
import com.anir.qirtas.ui.QirtasTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The flow he filmed: open a document, open the tools list, come back, run a tool. The page must
 * still be drawn, and every tool must open on the document instead of asking for one.
 */
@RunWith(AndroidJUnit4::class)
class ToolsRoundTripTest {

    @get:Rule
    val rule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun reset() {
        Prefs.init(context)
        Recents.init(context)
        Recents.save(context, emptyList())
        Prefs.scrollMode = false
        Prefs.language = "en"
    }

    private fun open(): AppState {
        val dir = File(context.cacheDir, "round-trip").apply { mkdirs() }
        val file = File(dir, "guide.pdf")
        if (!file.exists()) Engine.sample(file, 10)
        val state = AppState(context)
        state.openPath(file.absolutePath)
        rule.setContent { QirtasTheme(paperTheme = state.paper) { Root(state) } }
        rule.waitForIdle()
        rule.waitUntil(30_000) { rule.onAllNodesWithTag("pageImage").fetchSemanticsNodes().isNotEmpty() }
        return state
    }

    @Test(timeout = 240_000)
    fun thePageSurvivesTheToolsListAndAToolStillRuns() {
        val state = open()
        rule.onNodeWithTag("pageImage").assertIsDisplayed()
        val revisionBefore = state.doc!!.revision

        // Out to the tools list and back: the page is still the drawn page, with no spinner.
        rule.onNodeWithTag("toolsButton").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("activeDocument").assertIsDisplayed()
        rule.onNodeWithTag("backButton").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("pageImage").assertIsDisplayed()
        assertTrue(
            "the viewer went back to a spinner after the round trip",
            rule.onAllNodesWithTag("rendering").fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            "the viewer showed a render error after the round trip",
            rule.onAllNodesWithTag("renderError").fetchSemanticsNodes().isEmpty(),
        )

        // And a tool still runs on that document.
        rule.onNodeWithTag("toolsButton").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("toolsGrid").performScrollToNode(hasTestTag("tool_compress"))
        rule.onNodeWithTag("tool_compress").performClick()
        rule.waitForIdle()
        assertTrue(
            "compress asked for a document while one is open",
            rule.onAllNodesWithTag("toolOpenFile").fetchSemanticsNodes().isEmpty(),
        )
        rule.onNodeWithText("Apply").performClick()
        rule.waitForIdle()
        assertTrue("compress did not change the document", state.doc!!.revision > revisionBefore)
    }

    @Test(timeout = 600_000)
    fun everyToolOpensOnTheOpenDocumentWithoutAPrompt() {
        val state = open()
        val problems = mutableListOf<String>()
        Catalog.tools.forEach { tool ->
            // Back to a known state: the tools list with the document open.
            if (rule.onAllNodesWithTag("toolsGrid").fetchSemanticsNodes().isEmpty()) {
                if (rule.onAllNodesWithTag("toolsButton").fetchSemanticsNodes().isNotEmpty()) {
                    rule.onNodeWithTag("toolsButton").performClick()
                    rule.waitForIdle()
                }
            }
            rule.onNodeWithTag("toolsGrid").performScrollToNode(hasTestTag("tool_${tool.id}"))
            rule.onNodeWithTag("tool_${tool.id}").performClick()
            rule.waitForIdle()
            if (rule.onAllNodesWithTag("toolOpenFile").fetchSemanticsNodes().isNotEmpty()) {
                problems += "${tool.id}: asked for a document"
            }
            if (rule.onAllNodesWithTag("activeDocument").fetchSemanticsNodes().isEmpty() &&
                rule.onAllNodesWithTag("toolsGrid").fetchSemanticsNodes().isEmpty()
            ) {
                problems += "${tool.id}: left the tools screen without opening anything"
            }
            // Close whatever opened, or come back from the viewer.
            val closes = rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes()
            if (closes.isNotEmpty()) {
                rule.onAllNodesWithContentDescription("Close")[0].performClick()
                rule.waitForIdle()
            } else if (rule.onAllNodesWithTag("toolsButton").fetchSemanticsNodes().isNotEmpty()) {
                rule.onNodeWithTag("toolsButton").performClick()
                rule.waitForIdle()
            }
        }
        assertTrue("document ${state.doc?.displayName} / tools: $problems", problems.isEmpty())
    }
}
