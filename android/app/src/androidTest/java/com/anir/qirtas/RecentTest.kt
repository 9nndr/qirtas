package com.anir.qirtas

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anir.qirtas.data.Prefs
import com.anir.qirtas.data.Recents
import com.anir.qirtas.engine.Engine
import com.anir.qirtas.ui.AppState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The recent list: every opened file is remembered with the exact place in it, survives the app
 * being killed, and keeps missing files visible instead of dropping them.
 */
@RunWith(AndroidJUnit4::class)
class RecentTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun reset() {
        Prefs.init(context)
        Recents.init(context)
        Recents.save(context, emptyList())
    }

    private fun sample(pages: Int): File {
        val dir = File(context.cacheDir, "recent-test").apply { mkdirs() }
        val file = File(dir, "doc_$pages.pdf")
        if (!file.exists()) Engine.sample(file, pages)
        return file
    }

    @Test(timeout = 120_000)
    fun openingAFileRecordsItOnceAndReopeningUpdatesIt() {
        val file = sample(20)
        val state = AppState(context)
        state.openNew(file, "doc.pdf")
        assertEquals(1, state.recents.size)
        assertEquals("doc.pdf", state.recents.first().name)

        state.openNew(file, "doc.pdf")
        assertEquals(1, state.recents.size)
    }

    @Test(timeout = 120_000)
    fun theExactPlaceSurvivesAnAppRestart() {
        val file = sample(20)
        val first = AppState(context)
        first.openNew(file, "doc.pdf")
        first.rememberPosition(page = 12, offset = 480, zoom = 2.5f, scroll = true)

        // A new AppState reads the stored list, the way the app does after being killed.
        val afterRestart = AppState(context)
        assertEquals(1, afterRestart.recents.size)
        val entry = afterRestart.recents.first()
        assertEquals(12, entry.page)
        assertEquals(480, entry.offset)
        assertEquals(2.5f, entry.zoom, 0.01f)
        assertTrue(entry.scroll)
        assertTrue(entry.updatedAt > 0L)

        // Opening it from the list puts him back on that page, at that zoom and offset.
        afterRestart.openPath(file.absolutePath)
        assertEquals(12, afterRestart.page)
        assertEquals(2.5f, afterRestart.zoom, 0.01f)
        assertEquals(480, afterRestart.pendingOffset)
        assertEquals(true, Prefs.scrollMode)
    }

    @Test(timeout = 120_000)
    fun aMovedFileStaysInTheListAndCanBePointedAtAgain() {
        val file = sample(6)
        val state = AppState(context)
        state.openNew(file, "doc.pdf")
        val moved = File(file.parentFile, "moved_${file.name}")
        assertTrue(file.renameTo(moved))

        val afterRestart = AppState(context)
        afterRestart.openPath(file.absolutePath)
        assertEquals(1, afterRestart.recents.size)
        assertNotNull(afterRestart.error)

        afterRestart.relink(file.absolutePath, moved.absolutePath)
        assertEquals(moved.absolutePath, afterRestart.recents.first().path)
        assertEquals(moved.absolutePath, afterRestart.openedPath)
    }

    @Test(timeout = 120_000)
    fun anEntryCanBeRemoved() {
        val file = sample(4)
        val state = AppState(context)
        state.openNew(file, "doc.pdf")
        assertEquals(1, state.recents.size)
        state.forget(file.absolutePath)
        assertEquals(0, state.recents.size)
        assertEquals(0, AppState(context).recents.size)
    }
}
