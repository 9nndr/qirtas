package com.anir.qirtas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
        rule.onNodeWithText("Qirtas").assertIsDisplayed()
        rule.onAllNodesWithText("All tools")[0].performClick()
        rule.onNodeWithText("Search tools").assertIsDisplayed()
        rule.onAllNodesWithText("Compress")[0].assertIsDisplayed()
    }

    @Test
    fun settingsOpenAndLanguageListShows() {
        rule.onAllNodesWithText("Settings")[0].performClick()
        rule.onNodeWithText("Language").assertIsDisplayed()
        rule.onNodeWithText("English").assertIsDisplayed()
    }
}
