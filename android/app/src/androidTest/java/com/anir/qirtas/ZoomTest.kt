package com.anir.qirtas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.doubleClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anir.qirtas.data.Prefs
import com.anir.qirtas.data.Recents
import com.anir.qirtas.engine.Engine
import com.anir.qirtas.ui.AppState
import com.anir.qirtas.ui.QirtasTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Zoom, pan and the two reading layouts, exercised through the real viewer. */
@RunWith(AndroidJUnit4::class)
class ZoomTest {

    @get:Rule
    val rule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun open(pages: Int, scroll: Boolean) {
        Prefs.init(context)
        Prefs.scrollMode = scroll
        Recents.init(context)
        Recents.save(context, emptyList())
        val dir = File(context.cacheDir, "zoom").apply { mkdirs() }
        val file = File(dir, "doc_$pages.pdf")
        if (!file.exists()) Engine.sample(file, pages)
        assertEquals(pages, Engine.inspect(file).pageCount)

        val state = AppState(context)
        state.openPath(file.absolutePath)
        rule.setContent { QirtasTheme(paperTheme = state.paper) { Root(state) } }
        rule.waitForIdle()
    }

    private fun settle() {
        rule.waitUntil(20_000) {
            rule.onAllNodesWithTag("rendering").fetchSemanticsNodes().isEmpty()
        }
        rule.waitForIdle()
    }

    private fun labelGone(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()

    @Test(timeout = 180_000)
    fun zoomButtonsChangeTheLevelAndShowIt() {
        open(3, scroll = false)
        settle()
        rule.onNodeWithTag("zoomLevel").assertTextEquals("100%")
        rule.onNodeWithTag("zoomOut").performClick()
        rule.waitForIdle()
        // Already at fit, so zooming out cannot go below 100%.
        rule.onNodeWithTag("zoomLevel").assertTextEquals("100%")
        rule.onNodeWithTag("zoomIn").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("zoomLevel").assertTextEquals("125%")
        rule.onNodeWithTag("zoomIn").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("zoomLevel").assertTextEquals("156%")
    }

    @Test(timeout = 180_000)
    fun doubleTapZoomsInAndBackToFit() {
        open(3, scroll = false)
        settle()
        rule.onNodeWithTag("pageArea").performTouchInput { doubleClick() }
        rule.waitForIdle()
        rule.onNodeWithTag("zoomLevel").assertTextEquals("250%")
        rule.onNodeWithTag("pageArea").performTouchInput { doubleClick() }
        rule.waitForIdle()
        rule.onNodeWithTag("zoomLevel").assertTextEquals("100%")
    }

    @Test(timeout = 180_000)
    fun pinchZoomsThePage() {
        open(3, scroll = false)
        settle()
        rule.onNodeWithTag("pageArea").performTouchInput {
            val cx = width / 2f
            val cy = height / 2f
            pinch(
                start0 = androidx.compose.ui.geometry.Offset(cx - 40f, cy),
                end0 = androidx.compose.ui.geometry.Offset(cx - 160f, cy),
                start1 = androidx.compose.ui.geometry.Offset(cx + 40f, cy),
                end1 = androidx.compose.ui.geometry.Offset(cx + 160f, cy),
            )
        }
        rule.waitForIdle()
        org.junit.Assert.assertTrue("pinch did not change the zoom", labelGone("100%"))
    }

    @Test(timeout = 180_000)
    fun theLayoutToggleSwitchesBetweenOnePageAndContinuousAndKeepsThePlace() {
        open(30, scroll = true)
        settle()
        // Continuous: the page list is the scroller.
        rule.onAllNodesWithTag("pageList").fetchSemanticsNodes().isNotEmpty()

        // Jump to page 7, then switch to one page at a time: the same page stays on screen.
        rule.onNodeWithTag("jumpButton").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("jumpField").performTextClearance()
        rule.onNodeWithTag("jumpField").performTextInput("7")
        rule.onNodeWithTag("jumpApply").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("pageCounter").assertTextEquals("Page 7 of 30")

        rule.onNodeWithTag("moreButton").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("viewMode").performClick()
        rule.waitForIdle()
        settle()
        rule.onNodeWithTag("pageArea").assertIsDisplayed()
        rule.onNodeWithTag("pageCounter").assertTextEquals("Page 7 of 30")

        // Back to continuous: still on page 7.
        rule.onNodeWithTag("moreButton").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("viewMode").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("pageCounter").assertTextEquals("Page 7 of 30")
    }

    @Test(timeout = 180_000)
    fun scrollingTheListMovesThePageCounter() {
        open(40, scroll = true)
        settle()
        rule.onNodeWithTag("pageCounter").assertTextEquals("Page 1 of 40")
        rule.onNodeWithTag("pageList").performTouchInput {
            swipeUp(startY = height * 0.9f, endY = height * 0.1f, durationMillis = 400)
        }
        rule.waitForIdle()
        rule.waitUntil(20_000) {
            rule.onAllNodesWithText("Page 1 of 40").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test(timeout = 180_000)
    fun tappingAPageInTheOrganiserOpensThatPageInTheViewer() {
        open(12, scroll = false)
        settle()
        rule.onNodeWithTag("organizeButton").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("page_6").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("pageCounter").assertTextEquals("Page 6 of 12")
    }
}
