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
        rule.mainClock.advanceTimeBy(300)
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
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithTag("activeDocument").assertIsDisplayed()
        rule.onNodeWithTag("backButton").performClick()
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("pageImage").fetchSemanticsNodes().isNotEmpty() }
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
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithTag("toolsGrid").performScrollToNode(hasTestTag("tool_compress"))
        rule.onNodeWithTag("tool_compress").performClick()
        rule.mainClock.advanceTimeBy(300)
        assertTrue(
            "compress asked for a document while one is open",
            rule.onAllNodesWithTag("toolOpenFile").fetchSemanticsNodes().isEmpty(),
        )
        rule.onNodeWithText("Apply").performClick()
        rule.mainClock.advanceTimeBy(300)
        assertTrue("compress did not change the document", state.doc!!.revision > revisionBefore)
    }

    @Test(timeout = 600_000)
    fun everyToolOpensOnTheOpenDocumentWithoutAPrompt() {
        val state = open()
        val problems = mutableListOf<String>()
        Catalog.tools.forEach { tool ->
            // Always start from the tools list with the document open, whatever the last tool left.
            // waitForIdle would block on the page spinner, so every step waits for a condition.
            val closes = rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes()
            if (closes.isNotEmpty()) {
                rule.onAllNodesWithContentDescription("Close")[0].performClick()
                rule.mainClock.advanceTimeBy(200)
            }
            state.screen = com.anir.qirtas.ui.Screen.Tools
            rule.waitUntil(15_000) { rule.onAllNodesWithTag("toolsGrid").fetchSemanticsNodes().isNotEmpty() }

            rule.onNodeWithTag("toolsGrid").performScrollToNode(hasTestTag("tool_${tool.id}"))
            rule.onNodeWithTag("tool_${tool.id}").performClick()
            rule.waitUntil(15_000) {
                rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isNotEmpty() ||
                    rule.onAllNodesWithTag("pageCounter").fetchSemanticsNodes().isNotEmpty()
            }
            if (rule.onAllNodesWithTag("toolOpenFile").fetchSemanticsNodes().isNotEmpty()) {
                problems += "${tool.id}: asked for a document"
            }
        }
        assertTrue("document ${state.doc?.displayName} / tools: $problems", problems.isEmpty())
    }
}
