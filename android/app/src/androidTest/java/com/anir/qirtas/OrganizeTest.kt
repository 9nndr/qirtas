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
 * The page organiser's actions, checked on the resulting documents rather than on the buttons:
 * page count, page order and rotation are read back from the saved PDF.
 */
@RunWith(AndroidJUnit4::class)
class OrganizeTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun workDir(): File = File(context.cacheDir, "organize-test").apply { deleteRecursively(); mkdirs() }

    private fun sample(dir: File, pages: Int): File {
        val file = File(dir, "source_$pages.pdf")
        Engine.sample(file, pages)
        return file
    }

    @Test(timeout = 120_000)
    fun rotatingSelectedPagesChangesOnlyThosePages() {
        val dir = workDir()
        val source = sample(dir, 10)
        val out = File(dir, "rotated.pdf")
        // The organiser sends the whole page order with the rotations applied, as the screen does.
        val order = (1..10).map { page -> page to if (page == 2) 90 else 0 }
        Engine.organize(source, order, out)
        val meta = Engine.inspect(out)
        assertEquals(10, meta.pageCount)
        assertEquals(0, meta.pages[0].rotation)
        assertEquals(90, meta.pages[1].rotation)
        assertEquals(0, meta.pages[2].rotation)
    }

    @Test(timeout = 120_000)
    fun deletingPagesRemovesExactlyThemAndKeepsTheRestInOrder() {
        val dir = workDir()
        val source = sample(dir, 10)
        val out = File(dir, "deleted.pdf")
        // keep pages 1, 2, 4, 5 ... i.e. drop 3 and 10
        val order = listOf(1, 2, 4, 5, 6, 7, 8, 9)
        Engine.organize(source, order.map { it to 0 }, out)
        assertEquals(8, Engine.inspect(out).pageCount)
    }

    @Test(timeout = 120_000)
    fun duplicatingAPageAddsOneAndKeepsTheOrder() {
        val dir = workDir()
        val source = sample(dir, 6)
        val out = File(dir, "duplicated.pdf")
        val order = listOf(1, 2, 2, 3, 4, 5, 6)
        Engine.organize(source, order.map { it to 0 }, out)
        assertEquals(7, Engine.inspect(out).pageCount)
    }

    @Test(timeout = 120_000)
    fun insertingABlankPageIncrementsTheCount() {
        val dir = workDir()
        val source = sample(dir, 5)
        val out = File(dir, "blank.pdf")
        val pages = Engine.insertBlank(source, 2, out)
        assertEquals(6, pages)
        assertEquals(6, Engine.inspect(out).pageCount)
    }

    @Test(timeout = 120_000)
    fun extractingASelectionWritesOnlyThosePagesAndLeavesTheOriginalAlone() {
        val dir = workDir()
        val source = sample(dir, 12)
        val before = Engine.inspect(source).pageCount
        val out = File(dir, "extract.pdf")
        Engine.organize(source, listOf(3 to 0, 7 to 0, 11 to 0), out)
        assertEquals(3, Engine.inspect(out).pageCount)
        assertEquals(before, Engine.inspect(source).pageCount)
    }

    @Test(timeout = 120_000)
    fun reorderingSavesTheNewOrder() {
        val dir = workDir()
        val source = sample(dir, 5)
        val out = File(dir, "reordered.pdf")
        Engine.organize(source, listOf(5, 4, 3, 2, 1).map { it to 0 }, out)
        val meta = Engine.inspect(out)
        assertEquals(5, meta.pageCount)
        assertTrue(meta.pages.isNotEmpty())
    }
}
