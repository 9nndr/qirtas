package com.anir.qirtas

import androidx.compose.ui.test.assertIsDisplayed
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** With a real document open: the tools work on it, and going back returns to it. */
@RunWith(AndroidJUnit4::class)
class ToolsEntryTest {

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
        val dir = File(context.cacheDir, "tools-entry").apply { mkdirs() }
        val file = File(dir, "manual.pdf")
        if (!file.exists()) Engine.sample(file, 8)
        val state = AppState(context)
        state.openPath(file.absolutePath)
        rule.setContent { QirtasTheme(paperTheme = state.paper) { Root(state) } }
        rule.waitForIdle()
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("rendering").fetchSemanticsNodes().isEmpty() }
        return state
    }

    @Test(timeout = 180_000)
    fun theToolbarOpensTheToolListScopedToTheOpenDocument() {
        open()
        rule.onNodeWithTag("toolsButton").assertIsDisplayed()
        rule.onNodeWithTag("toolsButton").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("activeDocument").assertIsDisplayed()
        rule.onNodeWithText("manual.pdf", substring = true).assertExists()
    }

    @Test(timeout = 180_000)
    fun aToolOpensStraightOnTheOpenDocumentWithoutAPrompt() {
        open()
        rule.onNodeWithTag("toolsButton").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("tool_edit").performClick()
        rule.waitForIdle()

        // No asking for a document: he is already in the viewer with the text mode armed.
        rule.onNodeWithTag("toolOpenFile").assertDoesNotExist()
        rule.onNodeWithText("Open the document", substring = true).assertDoesNotExist()
        rule.onNodeWithTag("pageCounter").assertIsDisplayed()
        rule.onNodeWithTag("pageCounter").assertTextEquals("Page 1 of 8")
    }

    @Test(timeout = 180_000)
    fun backFromTheToolListReturnsToTheDocumentAtTheSamePage() {
        val state = open()
        state.page = 5
        rule.waitForIdle()
        rule.onNodeWithTag("pageCounter").assertTextEquals("Page 5 of 8")

        rule.onNodeWithTag("toolsButton").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("activeDocument").assertIsDisplayed()

        rule.onNodeWithTag("backButton").performClick()
        rule.waitForIdle()
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("rendering").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithTag("pageCounter").assertTextEquals("Page 5 of 8")
        rule.onNodeWithText("manual.pdf", substring = true).assertExists()
    }
}
