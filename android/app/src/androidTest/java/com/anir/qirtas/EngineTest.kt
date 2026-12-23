package com.anir.qirtas

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anir.qirtas.engine.Engine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs every engine operation on the device. If a tool can throw or do nothing, this test fails
 * before the build is delivered.
 */
@RunWith(AndroidJUnit4::class)
class EngineTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun everyEngineOperationWorksOnDevice() {
        val dir = File(context.cacheDir, "instrumented").apply { deleteRecursively(); mkdirs() }
        val result = Engine.selfTest(dir)
        val failures = result.steps.filter { !it.second }
        assertTrue(
            "failed steps: " + failures.joinToString { "${it.first} -> ${it.third}" },
            failures.isEmpty(),
        )
        assertEquals(result.total, result.passed)
        assertTrue("expected at least 35 engine steps", result.total >= 35)
    }

    @Test
    fun engineReportsItsVersion() {
        assertTrue(Engine.version().isNotBlank())
    }

    @Test
    fun sampleDocumentHasExpectedPages() {
        val dir = File(context.cacheDir, "instrumented2").apply { mkdirs() }
        val pdf = File(dir, "sample.pdf")
        Engine.sample(pdf, 3)
        val meta = Engine.inspect(pdf)
        assertEquals(3, meta.pageCount)
        assertTrue(meta.sizeBytes > 0)
    }

    @Test
    fun renderProducesAPng() {
        val dir = File(context.cacheDir, "instrumented3").apply { mkdirs() }
        val pdf = File(dir, "sample.pdf")
        Engine.sample(pdf, 2)
        val png = File(dir, "page.png")
        val rendered = Engine.render(pdf, 1, 1.5f, png)
        assertTrue(rendered.width > 100)
        assertTrue(png.exists() && png.length() > 1000)
    }

    @Test
    fun textAndSearchRoundTrip() {
        val dir = File(context.cacheDir, "instrumented4").apply { mkdirs() }
        val pdf = File(dir, "sample.pdf")
        Engine.sample(pdf, 2)
        val text = Engine.text(pdf)
        assertTrue(text.isNotBlank())
        val hits = Engine.search(pdf, "Sample")
        assertTrue(hits.isNotEmpty())
    }
}
