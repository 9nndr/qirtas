package com.anir.qirtas.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.anir.qirtas.data.Files
import com.anir.qirtas.data.Prefs
import com.anir.qirtas.data.Recent
import com.anir.qirtas.data.Recents
import com.anir.qirtas.engine.Engine
import com.anir.qirtas.engine.PdfMeta
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

sealed class Screen {
    data object Home : Screen()
    data object Tools : Screen()
    data object Studio : Screen()
    data object Organize : Screen()
    data object Spaces : Screen()
    data object Settings : Screen()
    data object Console : Screen()
    data object Mcp : Screen()
    data object About : Screen()
}

/** An open document: the working copy plus its undo and redo history. */
class DocSession(val context: Context, initial: File, val displayName: String) {

    var current by mutableStateOf(initial)
        private set

    var meta by mutableStateOf(Engine.inspect(initial))
        private set

    var revision by mutableStateOf(0)
        private set

    private val undoStack = ArrayDeque<File>()
    private val redoStack = ArrayDeque<File>()
    private var counter = 0

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    private fun nextFile(tag: String): File {
        counter += 1
        return File(Files.dir(context, "docs"), "${System.currentTimeMillis()}_${tag}_$counter.pdf")
    }

    /**
     * Runs one engine operation that reads the open document and writes a new revision.
     * The previous revision stays on the undo stack, so every edit is reversible.
     */
    fun edit(tag: String, block: (File, File) -> Unit) {
        val out = nextFile(tag)
        block(current, out)
        undoStack.addLast(current)
        while (undoStack.size > 25) undoStack.removeFirst()
        redoStack.clear()
        current = out
        meta = Engine.inspect(out)
        revision += 1
    }

    fun replaceWith(file: File) {
        undoStack.addLast(current)
        redoStack.clear()
        current = file
        meta = Engine.inspect(file)
        revision += 1
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(current)
        current = previous
        meta = Engine.inspect(previous)
        revision += 1
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(current)
        current = next
        meta = Engine.inspect(next)
        revision += 1
    }

    val pageCount: Int get() = meta.pageCount
}

/**
 * Everything the screens read and write. Kept deliberately small: one open document, one
 * navigation stack, one place where long engine work is serialised.
 */
class AppState(val context: Context) {

    /**
     * Work that outlives the screen that started it. A tool dialog closes as soon as Apply is
     * pressed, so a scope tied to the dialog would cancel the export it just began.
     */
    val work: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var screen by mutableStateOf<Screen>(Screen.Home)
    var lang by mutableStateOf(if (Prefs.language.isBlank()) defaultLang() else Lang.fromCode(Prefs.language))
    var paper by mutableStateOf(Prefs.theme == "paper")
    var invert by mutableStateOf(Prefs.invertPaper)
    var doc by mutableStateOf<DocSession?>(null)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)
    var page by mutableStateOf(1)
    var zoom by mutableStateOf(1f)
    var recent by mutableStateOf(Prefs.recent)
    /** Recent documents with their reading position; the home list reads this. */
    var recents by mutableStateOf(Recents.load(context))
    /** The file he opened, which stays the same while edits create new revisions. */
    var openedPath by mutableStateOf<String?>(null)
    /** Vertical offset to restore in the continuous layout. */
    var pendingOffset by mutableStateOf(0)

    /**
     * Rendered pages, kept outside the screen so leaving the viewer for the tools list and coming
     * back shows the same page immediately instead of rendering it again.
     */
    private val pageCache = LinkedHashMap<String, android.graphics.Bitmap>()
    private var pageCacheBytes = 0L

    fun cachedPage(key: String): android.graphics.Bitmap? = pageCache[key]

    /**
     * A full page bitmap at 2x is several megabytes, so the cache is bounded by memory as well as
     * by count; an unbounded one takes the app down after a few pages.
     */
    fun cachePage(key: String, bitmap: android.graphics.Bitmap) {
        val bytes = bitmap.allocationByteCount.toLong().coerceAtLeast(1L)
        pageCache[key]?.let { pageCacheBytes -= it.allocationByteCount.toLong() }
        pageCache[key] = bitmap
        pageCacheBytes += bytes
        while (pageCache.size > 4 || pageCacheBytes > 24L * 1024 * 1024) {
            val oldest = pageCache.keys.firstOrNull() ?: break
            if (oldest == key) break
            pageCache.remove(oldest)?.let { pageCacheBytes -= it.allocationByteCount.toLong() }
        }
    }

    /** Drops cached pages for a document, after an edit changed its content. */
    fun forgetPages() {
        pageCache.clear()
        pageCacheBytes = 0
    }
    var toolsFilter by mutableStateOf("")
    var toolCategory by mutableStateOf("all")
    var pendingMode by mutableStateOf<String?>(null)
    var origin by mutableStateOf<Screen>(Screen.Home)

    private fun defaultLang(): Lang {
        val device = java.util.Locale.getDefault().language
        return Lang.fromCode(device).takeIf { it.code == device } ?: Lang.AR
    }

    fun chooseLang(value: Lang) {
        lang = value
        Prefs.language = value.code
    }

    fun choosePaper(value: Boolean) {
        paper = value
        Prefs.theme = if (value) "paper" else "dark"
    }

    fun t(key: String): String = I18n.t(lang, key)

    /**
     * The session survives the process being killed: the document, the page and the zoom come back
     * instead of dropping him on the home screen with his file closed.
     */
    fun saveSession(out: android.os.Bundle) {
        out.putString("session_path", openedPath)
        out.putString(
            "session_screen",
            when (screen) {
                Screen.Studio -> "studio"
                Screen.Organize -> "organize"
                Screen.Tools -> "tools"
                Screen.Settings -> "settings"
                else -> "home"
            },
        )
        out.putInt("session_page", page)
        out.putFloat("session_zoom", zoom)
    }

    fun restoreSession(saved: android.os.Bundle?) {
        if (saved == null) return
        val path = saved.getString("session_path")
        if (path.isNullOrBlank() || !File(path).exists()) return
        openPath(path)
        val session = doc ?: return
        page = saved.getInt("session_page", 1).coerceIn(1, session.pageCount.coerceAtLeast(1))
        zoom = saved.getFloat("session_zoom", 1f)
        screen = when (saved.getString("session_screen")) {
            "organize" -> Screen.Organize
            "tools" -> Screen.Tools
            "settings" -> Screen.Settings
            "home" -> Screen.Home
            else -> Screen.Studio
        }
    }

    fun open(uri: Uri, name: String?) {
        origin = if (screen == Screen.Home || screen == Screen.Tools) screen else Screen.Home
        busy = true
        error = null
        try {
            val file = Files.import(context, uri, name)
            val session = DocSession(context, file, Files.displayName(file))
            doc = session
            openedPath = file.absolutePath
            restorePosition(file.absolutePath)
            touch(file.absolutePath, Files.displayName(file))
            screen = Screen.Studio
        } catch (e: Throwable) {
            error = e.message ?: e.toString()
        } finally {
            busy = false
        }
    }

    fun openPath(path: String) {
        origin = if (screen == Screen.Home || screen == Screen.Tools) screen else Screen.Home
        busy = true
        error = null
        try {
            val file = File(path)
            val session = DocSession(context, file, Files.displayName(file))
            doc = session
            openedPath = path
            restorePosition(path)
            touch(path, Files.displayName(file))
            screen = Screen.Studio
        } catch (e: Throwable) {
            // The entry stays in the list, marked missing, so he can point at the file again.
            error = e.message ?: e.toString()
        } finally {
            busy = false
        }
    }

    fun openNew(file: File, name: String) {
        origin = if (screen == Screen.Home || screen == Screen.Tools) screen else Screen.Home
        val session = DocSession(context, file, name)
        doc = session
        openedPath = file.absolutePath
        restorePosition(file.absolutePath)
        touch(file.absolutePath, name)
        screen = Screen.Studio
    }

    /** Puts the reader back exactly where he stopped in this file. */
    private fun restorePosition(path: String) {
        val entry = recents.firstOrNull { it.path == path }
        if (entry == null) {
            page = 1
            zoom = 1f
            pendingOffset = 0
            return
        }
        page = entry.page.coerceIn(1, doc?.pageCount?.coerceAtLeast(1) ?: entry.page)
        zoom = entry.zoom
        pendingOffset = entry.offset
        Prefs.scrollMode = entry.scroll
    }

    /** Records the document as recently opened, without losing the position already stored. */
    private fun touch(path: String, name: String) {
        upsert(
            Recent(
                path = path,
                name = name,
                page = page,
                offset = pendingOffset,
                zoom = zoom,
                scroll = Prefs.scrollMode,
                updatedAt = System.currentTimeMillis(),
                thumb = recents.firstOrNull { it.path == path }?.thumb,
            ),
        )
    }

    /** Saves where he is now. Called as he reads, throttled so it costs nothing noticeable. */
    fun rememberPosition(page: Int, offset: Int, zoom: Float, scroll: Boolean, thumb: String? = null) {
        val path = openedPath ?: return
        val name = doc?.displayName ?: File(path).name
        val existing = recents.firstOrNull { it.path == path }
        val now = System.currentTimeMillis()
        if (existing != null && existing.page == page && existing.offset == offset &&
            kotlin.math.abs(existing.zoom - zoom) < 0.001f && existing.scroll == scroll &&
            (thumb == null || existing.thumb == thumb) && now - existing.updatedAt < 1500
        ) {
            return
        }
        upsert(
            Recent(
                path = path,
                name = name,
                page = page,
                offset = offset,
                zoom = zoom,
                scroll = scroll,
                updatedAt = now,
                thumb = thumb ?: existing?.thumb,
            ),
        )
    }

    private fun upsert(entry: Recent) {
        val next = (listOf(entry) + recents.filter { it.path != entry.path }).take(24)
        recents = next
        Recents.save(context, next)
        recent = next.map { it.path }
    }

    fun forget(path: String) {
        Recents.dropThumb(context, path)
        val next = recents.filter { it.path != path }
        recents = next
        Recents.save(context, next)
        recent = next.map { it.path }
        if (openedPath == path) openedPath = null
    }

    /** Points an entry at the file after he picked it again from somewhere else. */
    fun relink(oldPath: String, newPath: String) {
        val entry = recents.firstOrNull { it.path == oldPath } ?: return
        val next = recents.map {
            if (it.path == oldPath) it.copy(path = newPath, name = Files.displayName(File(newPath))) else it
        }
        recents = next
        Recents.save(context, next)
        recent = next.map { it.path }
        if (openedPath == oldPath) openedPath = newPath
        openPath(newPath)
        if (entry.page > 1) page = entry.page
    }

    fun run(block: () -> Unit) {
        busy = true
        error = null
        try {
            block()
        } catch (e: Throwable) {
            error = e.message ?: e.toString()
        } finally {
            busy = false
        }
    }

    fun done(text: String) {
        message = text
    }

    fun dismissMessage() {
        message = null
        error = null
    }
}
