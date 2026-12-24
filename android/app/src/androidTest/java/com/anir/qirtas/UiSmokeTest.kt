package com.anir.qirtas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Interface smoke test: the app starts, the home screen renders, the tool directory opens, a tool
 * opens, and settings with the language list opens. Every engine operation is covered separately
 * by EngineTest, which runs the whole pipeline on the device.
 */
@RunWith(AndroidJUnit4::class)
class UiSmokeTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test(timeout = 120_000)
    fun homeShowsAndAllToolsOpens() {
        rule.waitForIdle()
        rule.onNodeWithText("Paperbat").assertExists()
        rule.onNodeWithText("Browse all 34 PDF tools").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Search tools").assertIsDisplayed()
        rule.onAllNodesWithText("Edit PDF")[0].assertExists()
    }

    @Test(timeout = 120_000)
    fun settingsOpenAndLanguageListShows() {
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Language").assertExists()
        rule.onNodeWithText("English").assertExists()
    }

    @Test(timeout = 120_000)
    fun openingAToolWithNoDocumentOffersToOpenOne() {
        rule.waitForIdle()
        rule.onNodeWithText("Browse all 34 PDF tools").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("tool_edit").performClick()
        rule.waitForIdle()
        // The dialog must offer a way forward, not just a close button.
        rule.onNodeWithTag("toolOpenFile").assertIsDisplayed()
        rule.onNodeWithText("Open file", substring = true).assertExists()
    }

    @Test(timeout = 120_000)
    fun suggestedToolOpensItsDialog() {
        rule.waitForIdle()
        rule.onAllNodesWithText("Compress")[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Close").assertExists()
        rule.onNodeWithContentDescription("Close").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Paperbat").assertExists()
    }
}
