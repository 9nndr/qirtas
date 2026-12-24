import io

# ---------------- AppState ----------------
p = '/workspace/qirtas/android/app/src/main/java/com/anir/qirtas/ui/AppState.kt'
s = io.open(p, encoding='utf-8').read()

s = s.replace('import com.anir.qirtas.data.Prefs\n',
              'import com.anir.qirtas.data.Prefs\nimport com.anir.qirtas.data.Recent\nimport com.anir.qirtas.data.Recents\n', 1)

old = '''    var recent by mutableStateOf(Prefs.recent)'''
new = '''    var recent by mutableStateOf(Prefs.recent)
    /** Recent documents with their reading position; the home list reads this. */
    var recents by mutableStateOf(Recents.load(context))
    /** The file he opened, which stays the same while edits create new revisions. */
    var openedPath by mutableStateOf<String?>(null)
    /** Vertical offset to restore in the continuous layout. */
    var pendingOffset by mutableStateOf(0)'''
assert old in s
s = s.replace(old, new, 1)

# open(uri) -> import, then restore
old = '''            val file = Files.import(context, uri, name)
            val session = DocSession(context, file, Files.displayName(file))
            doc = session
            page = 1
            zoom = 1f
            Prefs.addRecent(file.absolutePath)
            recent = Prefs.recent
            screen = Screen.Studio'''
new = '''            val file = Files.import(context, uri, name)
            val session = DocSession(context, file, Files.displayName(file))
            doc = session
            openedPath = file.absolutePath
            restorePosition(file.absolutePath)
            touch(file.absolutePath, Files.displayName(file))
            screen = Screen.Studio'''
assert old in s
s = s.replace(old, new, 1)

old = '''            val file = File(path)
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
        } finally {'''
new = '''            val file = File(path)
            val session = DocSession(context, file, Files.displayName(file))
            doc = session
            openedPath = path
            restorePosition(path)
            touch(path, Files.displayName(file))
            screen = Screen.Studio
        } catch (e: Throwable) {
            // The entry stays in the list, marked missing, so he can point at the file again.
            error = e.message ?: e.toString()
        } finally {'''
assert old in s
s = s.replace(old, new, 1)

old = '''    fun openNew(file: File, name: String) {
        origin = if (screen == Screen.Home || screen == Screen.Tools) screen else Screen.Home
        val session = DocSession(context, file, name)
        doc = session
        page = 1
        zoom = 1f
        screen = Screen.Studio
    }'''
new = '''    fun openNew(file: File, name: String) {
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
    }'''
assert old in s
s = s.replace(old, new, 1)

io.open(p, 'w', encoding='utf-8').write(s)
print('appstate patched')
