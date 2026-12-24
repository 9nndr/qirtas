package com.anir.qirtas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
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

/** Paging on a long document, through the real viewer. */
@RunWith(AndroidJUnit4::class)
class PagingTest {

    @get:Rule
    val rule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun openDocument(pages: Int) {
        Prefs.init(context)
        Prefs.scrollMode = false
        Recents.init(context)
        Recents.save(context, emptyList())
        val dir = File(context.cacheDir, "paging").apply { mkdirs() }
        val file = File(dir, "long_$pages.pdf")
        if (!file.exists()) Engine.sample(file, pages)
        assertEquals(pages, Engine.inspect(file).pageCount)

        val state = AppState(context)
        state.openPath(file.absolutePath)
        rule.setContent { QirtasTheme(paperTheme = state.paper) { Root(state) } }
        rule.waitForIdle()
        // The page bitmap is rendered off the main thread; wait until it has landed.
        rule.waitUntil(20_000) {
            rule.onAllNodesWithTag("rendering").fetchSemanticsNodes().isEmpty()
        }
        rule.waitForIdle()
    }

    private fun counter() = rule.onNodeWithTag("pageCounter")

    /** Taps a control and waits for the counter to reach [expected]; a tap lost to a recomposition is retried. */
    private fun tapUntil(tag: String, expected: String) {
        repeat(3) {
            rule.onNodeWithTag(tag).assertIsDisplayed()
            rule.onNodeWithTag(tag).performClick()
            rule.waitForIdle()
            if (rule.onAllNodesWithText(expected).fetchSemanticsNodes().isNotEmpty()) return
        }
        counter().assertTextEquals(expected)
    }

    @Test(timeout = 180_000)
    fun arrowsMoveThroughAHundredPagesAndTheCounterAgrees() {
        openDocument(120)
        counter().assertTextEquals("Page 1 of 120")
        rule.onNodeWithTag("nextPage").assertIsDisplayed()

        tapUntil("nextPage", "Page 2 of 120")

        rule.onNodeWithTag("nextPage").performClick()
        rule.onNodeWithTag("nextPage").performClick()
        rule.waitForIdle()
        counter().assertTextEquals("Page 4 of 120")

        tapUntil("prevPage", "Page 3 of 120")
    }

    @Test(timeout = 180_000)
    fun jumpToPageWorksAndBoundsAreRespected() {
        openDocument(120)

        counter().performClick()
        rule.waitForIdle()
        val field = rule.onNodeWithTag("jumpField")
        field.performTextClearance()
        field.performTextInput("77")
        rule.onNodeWithTag("jumpApply").performClick()
        rule.waitForIdle()
        counter().assertTextEquals("Page 77 of 120")

        // Out-of-range input must land on the last page, not crash or go past it.
        counter().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("jumpField").performTextClearance()
        rule.onNodeWithTag("jumpField").performTextInput("9999")
        rule.onNodeWithTag("jumpApply").performClick()
        rule.waitForIdle()
        counter().assertTextEquals("Page 120 of 120")

        // First page: the previous arrow cannot go further.
        counter().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("jumpField").performTextClearance()
        rule.onNodeWithTag("jumpField").performTextInput("1")
        rule.onNodeWithTag("jumpApply").performClick()
        rule.waitForIdle()
        counter().assertTextEquals("Page 1 of 120")
        rule.onNodeWithTag("prevPage").assertIsNotEnabled()
    }

    @Test(timeout = 180_000)
    fun swipingChangesThePage() {
        openDocument(30)
        counter().assertTextEquals("Page 1 of 30")

        rule.onNodeWithTag("pageArea").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        counter().assertTextEquals("Page 2 of 30")

        rule.onNodeWithTag("pageArea").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        counter().assertTextEquals("Page 3 of 30")

        rule.onNodeWithTag("pageArea").performTouchInput { swipeRight() }
        rule.waitForIdle()
        counter().assertTextEquals("Page 2 of 30")
    }
}
