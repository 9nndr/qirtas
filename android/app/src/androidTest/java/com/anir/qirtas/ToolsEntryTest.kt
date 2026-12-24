package com.anir.qirtas

import androidx.compose.ui.test.assertIsDisplayed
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

/** The tools are one tap from an open document, and they run on it. */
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
        val state = open()
        rule.onNodeWithTag("toolsButton").assertIsDisplayed()
        rule.onNodeWithTag("toolsButton").performClick()
        rule.waitForIdle()
        // The list says which document it is working on.
        rule.onNodeWithTag("activeDocument").assertIsDisplayed()
        rule.onNodeWithText("manual.pdf", substring = true).assertExists()
        // And a tool from here runs on that document rather than asking for one.
        rule.onNodeWithTag("tool_edit").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Open the document", substring = true).assertExists()
        rule.onNodeWithTag("toolOpenFile").assertDoesNotExist()
        rule.onNodeWithText("Open the document", substring = true).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("pageCounter").assertExists()
    }
}
