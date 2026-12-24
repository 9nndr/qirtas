package com.anir.qirtas

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anir.qirtas.data.Files
import com.anir.qirtas.engine.Engine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Does a document the engine watermarked still render? This is the question behind the watermark
 * failure in the tool walk: the edit succeeded but the viewer never got a page back.
 */
@RunWith(AndroidJUnit4::class)
class WatermarkRenderTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test(timeout = 180_000)
    fun aWatermarkedDocumentStillRenders() {
        val dir = File(context.cacheDir, "wm-check").apply { mkdirs() }
        val source = File(dir, "source.pdf")
        Engine.sample(source, 12)

        val marked = File(dir, "marked.pdf")
        Engine.watermark(source, "QIRTAS", 0.16f, 64f, marked)
        assertTrue("watermark produced no file", marked.exists() && marked.length() > 0)
        assertEquals(12, Engine.inspect(marked).pageCount)

        val out = File(Files.cacheDir(context, "wm-check"), "page1.png")
        val rendered = Engine.render(marked, 1, 2f, out)
        assertTrue("render produced no file", out.exists() && out.length() > 0)

        val bitmap = BitmapFactory.decodeFile(out.absolutePath)
        assertNotNull("the rendered page did not decode", bitmap)
        bitmap!!
        assertTrue("rendered page is empty", bitmap.width > 0 && bitmap.height > 0)
        // The decoded pixels must match what the engine said it produced, the same check the viewer makes.
        assertTrue(
            "decoded ${bitmap.width}x${bitmap.height} but the engine reported ${rendered.width}x${rendered.height}",
            bitmap.width >= rendered.width - 1 && bitmap.height >= rendered.height - 1,
        )
    }

    @Test(timeout = 180_000)
    fun aPlainDocumentRendersForComparison() {
        val dir = File(context.cacheDir, "wm-check2").apply { mkdirs() }
        val source = File(dir, "plain.pdf")
        Engine.sample(source, 12)
        val out = File(Files.cacheDir(context, "wm-check2"), "page1.png")
        val rendered = Engine.render(source, 1, 2f, out)
        val bitmap = BitmapFactory.decodeFile(out.absolutePath)
        assertNotNull(bitmap)
        assertTrue(bitmap!!.width >= rendered.width - 1 && bitmap.height >= rendered.height - 1)
    }
}
