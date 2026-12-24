import io

# ---------- Continuous.kt fixes ----------
p = '/workspace/qirtas/android/app/src/main/java/com/anir/qirtas/ui/Continuous.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace('import androidx.compose.foundation.layout.fillMaxWidth\n',
              'import androidx.compose.foundation.layout.fillMaxWidth\nimport androidx.compose.foundation.layout.offset\n', 1)
s = s.replace('import androidx.compose.ui.graphics.asImageBitmap\n',
              'import androidx.compose.ui.graphics.Color\nimport androidx.compose.ui.graphics.asImageBitmap\n', 1)
s = s.replace('.background(if (palette.paper) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.White)',
              '.background(Color.White)')
io.open(p, 'w', encoding='utf-8').write(s)

# ---------- Prefs ----------
p = '/workspace/qirtas/android/app/src/main/java/com/anir/qirtas/data/Prefs.kt'
s = io.open(p, encoding='utf-8').read()
old = '''    var updateCheckEnabled: Boolean'''
new = '''    /** Reading layout: true = pages stacked and scrolled, false = one page at a time. */
    var scrollMode: Boolean
        get() = sp.getBoolean("scroll_mode", true)
        set(value) = sp.edit().putBoolean("scroll_mode", value).apply()

    var updateCheckEnabled: Boolean'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------- i18n ----------
p = '/workspace/qirtas/android/app/src/main/java/com/anir/qirtas/ui/I18n.kt'
s = io.open(p, encoding='utf-8').read()
en = '        "zoom_fit" to "Fit",\n'
assert en in s
s = s.replace(en, en + (
    '        "fit_width" to "Fit width",\n'
    '        "fit_page" to "Fit page",\n'
    '        "scroll_mode" to "Continuous scroll",\n'
    '        "paged_mode" to "One page at a time",\n'
), 1)
ar = '        "zoom_fit" to "ملاءمة",\n'
assert ar in s
s = s.replace(ar, ar + (
    '        "fit_width" to "ملاءمة العرض",\n'
    '        "fit_page" to "ملاءمة الصفحة",\n'
    '        "scroll_mode" to "تمرير متصل",\n'
    '        "paged_mode" to "صفحة واحدة",\n'
), 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------- Studio.kt wiring ----------
p = '/workspace/qirtas/android/app/src/main/java/com/anir/qirtas/ui/Studio.kt'
s = io.open(p, encoding='utf-8').read()

old = 'import com.anir.qirtas.data.Files\n'
assert old in s
s = s.replace(old, old + 'import com.anir.qirtas.data.Prefs\n', 1)

old = '''    var zoomMenu by remember { mutableStateOf(false) }'''
new = '''    var zoomMenu by remember { mutableStateOf(false) }
    var scrollMode by remember { mutableStateOf(Prefs.scrollMode) }'''
assert old in s
s = s.replace(old, new, 1)

# page change resets the zoom only in the one-page layout
old = '''    // A new page starts fitted, never zoomed into the middle of the previous page.
    LaunchedEffect(state.page) {
        zoom = 1f
        panX = 0f
        panY = 0f
    }'''
new = '''    // A new page starts fitted, never zoomed into the middle of the previous page.
    LaunchedEffect(state.page, scrollMode) {
        if (!scrollMode) {
            zoom = 1f
            panX = 0f
            panY = 0f
        }
    }'''
assert old in s
s = s.replace(old, new, 1)

# toggle in the top bar
old = '''        ) {
            IconButton(onClick = { doc.undo() }, enabled = doc.canUndo) {'''
new = '''        ) {
            IconButton(
                onClick = {
                    scrollMode = !scrollMode
                    Prefs.scrollMode = scrollMode
                    panX = 0f
                    panY = 0f
                },
                modifier = Modifier.testTag("viewMode"),
            ) {
                Icon(
                    if (scrollMode) Icons.Rounded.ViewAgenda else Icons.Rounded.ViewStream,
                    contentDescription = if (scrollMode) state.t("paged_mode") else state.t("scroll_mode"),
                    tint = palette.text,
                )
            }
            IconButton(onClick = { doc.undo() }, enabled = doc.canUndo) {'''
assert old in s
s = s.replace(old, new, 1)

# the two reading layouts
old = '''            BoxWithConstraints(
                modifier = Modifier.fillMaxSize().clipToBounds().testTag("pageArea"),
            ) {'''
new = '''            if (scrollMode) {
                ContinuousPages(
                    state = state,
                    doc = doc,
                    zoom = zoom,
                    panX = panX,
                    fitPage = fitPage,
                    onZoom = { zoom = it },
                    onPan = { panX = it },
                )
            } else {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize().clipToBounds().testTag("pageArea"),
            ) {'''
assert old in s
s = s.replace(old, new, 1)

old = '''            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().background(palette.surface)'''
new = '''            }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().background(palette.surface)'''
assert old in s
s = s.replace(old, new, 1)

io.open(p, 'w', encoding='utf-8').write(s)
print('wired')
