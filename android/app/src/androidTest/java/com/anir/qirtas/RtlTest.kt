package com.anir.qirtas

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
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

/** In Arabic the page arrows, the labels and the reading order follow the right-to-left layout. */
@RunWith(AndroidJUnit4::class)
class RtlTest {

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

    private fun open(language: String) {
        Prefs.language = language
        val dir = File(context.cacheDir, "rtl").apply { mkdirs() }
        val file = File(dir, "doc.pdf")
        if (!file.exists()) Engine.sample(file, 10)
        val state = AppState(context)
        state.openPath(file.absolutePath)
        rule.setContent {
            QirtasTheme(paperTheme = state.paper) {
                // The same direction and language the app itself provides.
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalLayoutDirection provides
                        if (state.lang.rtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr,
                    com.anir.qirtas.ui.LocalLang provides state.lang,
                ) {
                    Root(state)
                }
            }
        }
        rule.waitForIdle()
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("rendering").fetchSemanticsNodes().isEmpty() }
    }

    @Test(timeout = 180_000)
    fun arabicMirrorsThePageArrowsAndTheCounter() {
        open("ar")
        // "Previous" sits on the right in Arabic, so it carries the right-pointing caret.
        rule.onNodeWithTag("prevPage").assertTextEquals("›")
        rule.onNodeWithTag("nextPage").assertTextEquals("‹")
        rule.onNodeWithTag("pageCounter").assertTextEquals("صفحة 1 من 10")
    }

    @Test(timeout = 180_000)
    fun englishKeepsTheLeftToRightArrows() {
        open("en")
        rule.onNodeWithTag("prevPage").assertTextEquals("‹")
        rule.onNodeWithTag("nextPage").assertTextEquals("›")
        rule.onNodeWithTag("pageCounter").assertTextEquals("Page 1 of 10")
    }
}
