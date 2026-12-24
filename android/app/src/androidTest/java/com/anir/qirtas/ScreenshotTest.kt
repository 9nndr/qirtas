package com.anir.qirtas

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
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

/**
 * Captures the screenshots the README shows, from the real screens with a real document open.
 * The files land in the app's external files directory so CI can pull them out.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {

    @get:Rule
    val rule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun reset() {
        Prefs.init(context)
        Recents.init(context)
        Recents.save(context, emptyList())
        Prefs.scrollMode = false
        Prefs.language = "ar"
    }

    private fun shotsDir(): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "shots").apply { mkdirs() }

    private fun save(name: String) {
        rule.waitForIdle()
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        File(shotsDir(), name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test(timeout = 240_000)
    fun captureTheMainScreens() {
        val dir = File(context.cacheDir, "shots-doc").apply { mkdirs() }
        val file = File(dir, "qirtas-guide.pdf")
        if (!file.exists()) Engine.sample(file, 12)

        val state = AppState(context)
        rule.setContent { QirtasTheme(paperTheme = state.paper) { Root(state) } }
        rule.waitForIdle()
        save("01-home.png")

        state.openPath(file.absolutePath)
        rule.waitForIdle()
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("rendering").fetchSemanticsNodes().isEmpty() }
        save("02-viewer.png")

        rule.onNodeWithTag("toolsButton").performClick()
        rule.waitForIdle()
        save("03-tools.png")

        rule.onNodeWithTag("toolsGrid")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("tool_watermark"))
        rule.onNodeWithTag("tool_watermark").performClick()
        rule.waitForIdle()
        save("04-tool.png")
    }
}
