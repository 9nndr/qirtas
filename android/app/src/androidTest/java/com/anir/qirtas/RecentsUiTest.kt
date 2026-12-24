package com.anir.qirtas

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anir.qirtas.data.Prefs
import com.anir.qirtas.data.Recents
import com.anir.qirtas.engine.Engine
import com.anir.qirtas.ui.AppState
import com.anir.qirtas.ui.QirtasTheme
import com.anir.qirtas.ui.Screen
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The home list end to end: the row carries where he stopped, and tapping it puts him back there.
 */
@RunWith(AndroidJUnit4::class)
class RecentsUiTest {

    @get:Rule
    val rule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun reset() {
        Prefs.init(context)
        Recents.init(context)
        Recents.save(context, emptyList())
        Prefs.scrollMode = false
    }

    @Test(timeout = 180_000)
    fun theRowShowsWhereHeStoppedAndReopensThere() {
        val dir = File(context.cacheDir, "recents-ui").apply { mkdirs() }
        val file = File(dir, "book.pdf")
        if (!file.exists()) Engine.sample(file, 20)

        val state = AppState(context)
        state.openNew(file, "book.pdf")
        rule.setContent { QirtasTheme(paperTheme = state.paper) { Root(state) } }
        rule.waitForIdle()

        // Read a little: page 9 at 200%.
        state.page = 9
        rule.waitForIdle()
        rule.onNodeWithTag("zoomIn").performClick()
        rule.onNodeWithTag("zoomIn").performClick()
        rule.onNodeWithTag("zoomIn").performClick()
        rule.waitForIdle()

        // Back to the home screen: the row is there, with the page he stopped on.
        state.screen = Screen.Home
        rule.waitForIdle()
        rule.onNodeWithTag("recent_0").assertExists()
        rule.onNodeWithText("Most recent", substring = true).assertExists()
        rule.onNodeWithText("Page 9", substring = true).assertExists()

        // A fresh state, as after the app is closed and started again.
        val reopened = AppState(context)
        assertEquals(9, reopened.recents.first().page)
        assertEquals(1.95f, reopened.recents.first().zoom, 0.2f)

        // Tapping the row opens the document at that page and that zoom.
        state.screen = Screen.Home
        rule.waitForIdle()
        rule.onNodeWithTag("recent_0").performClick()
        rule.waitForIdle()
        rule.waitUntil(20_000) {
            rule.onAllNodesWithTag("rendering").fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithTag("pageCounter").assertTextEquals("Page 9 of 20")
        rule.onNodeWithTag("zoomLevel").assertTextEquals("195%")
    }
}
