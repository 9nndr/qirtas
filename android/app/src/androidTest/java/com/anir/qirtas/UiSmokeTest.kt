package com.anir.qirtas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Walks the main screens so a dead button or a crash on navigation fails the build. */
@RunWith(AndroidJUnit4::class)
class UiSmokeTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeShowsAndAllToolsOpens() {
        rule.waitForIdle()
        rule.onNodeWithText("Qirtas").assertExists()
        rule.onAllNodesWithText("All tools")[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Search tools").assertIsDisplayed()
        rule.onAllNodesWithText("Edit PDF")[0].assertExists()
    }

    @Test
    fun settingsOpenAndLanguageListShows() {
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Language").assertExists()
        rule.onNodeWithText("English").assertExists()
    }

    @Test
    fun everyFormToolOpensItsDialog() {
        rule.waitForIdle()
        rule.onAllNodesWithText("All tools")[0].performClick()
        rule.waitForIdle()
        val tools = listOf(
            "compress", "crop", "watermark", "protect", "unlock", "sanitize",
            "preflight", "bookmarks", "text", "summary", "compare", "split", "combine",
        )
        tools.forEach { id ->
            rule.onNodeWithTag("toolsGrid").performScrollToNode(hasTestTag("tool_$id"))
            rule.waitForIdle()
            rule.onNodeWithTag("tool_$id").performClick()
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Close").assertExists()
            rule.onNodeWithContentDescription("Close").performClick()
            rule.waitForIdle()
        }
    }
}
