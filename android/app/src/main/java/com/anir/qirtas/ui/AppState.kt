package com.anir.qirtas.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.anir.qirtas.data.Files
import com.anir.qirtas.data.Prefs
import com.anir.qirtas.engine.Engine
import com.anir.qirtas.engine.PdfMeta
import java.io.File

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

    fun open(uri: Uri, name: String?) {
        origin = if (screen == Screen.Home || screen == Screen.Tools) screen else Screen.Home
        busy = true
        error = null
        try {
            val file = Files.import(context, uri, name)
            val session = DocSession(context, file, Files.displayName(file))
            doc = session
            page = 1
            zoom = 1f
            Prefs.addRecent(file.absolutePath)
            recent = Prefs.recent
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
            page = 1
            zoom = 1f
            Prefs.addRecent(path)
            recent = Prefs.recent
            screen = Screen.Studio
        } catch (e: Throwable) {
            error = e.message ?: e.toString()
            Prefs.recent = Prefs.recent.filter { it != path }
            recent = Prefs.recent
        } finally {
            busy = false
        }
    }

    fun openNew(file: File, name: String) {
        origin = if (screen == Screen.Home || screen == Screen.Tools) screen else Screen.Home
        val session = DocSession(context, file, name)
        doc = session
        page = 1
        zoom = 1f
        screen = Screen.Studio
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
