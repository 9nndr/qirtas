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
import com.anir.qirtas.ui.entryFor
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

    @Test(timeout = 120_000)
    fun everyToolHasSomewhereToGoWhenADocumentIsOpen() {
        val state = open()
        val stuck = Catalog.tools.filter { entryFor(it.id, true) == null }.map { it.id }
        assertTrue("tools that would ask for a document that is open: $stuck", stuck.isEmpty())
        // And with no document, every one of them asks, which is the only time it should.
        val silent = Catalog.tools.filter { entryFor(it.id, false) != null }.map { it.id }
        assertTrue("tools that would open with no document at all: $silent", silent.isEmpty())
        assertEquals(34, Catalog.tools.size)
        assertEquals(state.doc != null, true)
    }
}
