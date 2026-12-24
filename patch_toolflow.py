import io

base = '/workspace/qirtas/android/app/src/main/java/com/anir/qirtas/'

# ---------------- Root: tools screen uses the same entry point; back returns where he came from ----------------
p = base + 'MainActivity.kt'
s = io.open(p, encoding='utf-8').read()
old = '            Screen.Tools -> AllToolsScreen(state = state, onTool = { id -> activeTool = id })'
new = '            Screen.Tools -> AllToolsScreen(state = state, onTool = openTool)'
assert old in s
s = s.replace(old, new, 1)

old = '''                activeTool != null -> activeTool = null
                state.screen == Screen.Studio -> state.screen = state.origin
                else -> state.screen = Screen.Home'''
new = '''                activeTool != null -> activeTool = null
                state.screen == Screen.Studio -> state.screen = state.origin
                state.screen == Screen.Tools -> state.screen = state.origin
                else -> state.screen = Screen.Home'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- AppBar: tag the back button ----------------
p = base + 'ui/Ui.kt'
s = io.open(p, encoding='utf-8').read()
old = '''            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = palette.text)
            }'''
new = '''            IconButton(onClick = onBack, modifier = Modifier.testTag("backButton")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = palette.text)
            }'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- Studio: remember where the tools list was opened from ----------------
p = base + 'ui/Studio.kt'
s = io.open(p, encoding='utf-8').read()
old = '''                onClick = { state.screen = Screen.Tools },'''
new = '''                onClick = {
                    state.origin = Screen.Studio
                    state.screen = Screen.Tools
                },'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- Home: same for the browse-all row, and the tools list goes back where it came from ----------------
p = base + 'ui/Screens.kt'
s = io.open(p, encoding='utf-8').read()
old = '''                    title = state.t("browse_all"),
                    onClick = { state.screen = Screen.Tools },'''
new = '''                    title = state.t("browse_all"),
                    onClick = {
                        state.origin = Screen.Home
                        state.screen = Screen.Tools
                    },'''
assert old in s
s = s.replace(old, new, 1)
old = '''        AppBar(title = state.t("all_tools"), onBack = { state.screen = Screen.Home }) {'''
new = '''        AppBar(title = state.t("all_tools"), onBack = { state.screen = state.origin }) {'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- Tools: a tool with a document open never asks for one ----------------
p = base + 'ui/Tools.kt'
s = io.open(p, encoding='utf-8').read()

old = '''@Composable
private fun StartOnDocumentTool(state: AppState, titleKey: String, toolId: String, onClose: () -> Unit) {
    val palette = LocalPalette.current
    val ready: () -> Unit = {
        val mode = Catalog.modeFor(toolId)
        if (mode != null) state.pendingMode = mode
        state.screen = Screen.Studio
        onClose()
    }'''
new = '''@Composable
private fun StartOnDocumentTool(state: AppState, titleKey: String, toolId: String, onClose: () -> Unit) {
    val palette = LocalPalette.current
    val ready: () -> Unit = {
        val mode = Catalog.modeFor(toolId)
        if (mode != null) {
            state.pendingMode = mode
            state.screen = Screen.Studio
        } else {
            when (toolId) {
                "organize" -> state.screen = Screen.Organize
                "spaces" -> state.screen = Screen.Spaces
                else -> state.screen = Screen.Studio
            }
        }
        onClose()
    }

    // A document is already open: go straight there, with no prompt in between.
    if (state.doc != null) {
        LaunchedEffect(toolId) { ready() }
        return
    }'''
assert old in s
s = s.replace(old, new, 1)

# the doc-open branch inside the dialog is now unreachable; keep only the picker path
old = '''    ToolDialog(state.t(titleKey), onClose) {
        if (state.doc != null) {
            Text(
                text = state.t("tool_hint"),
                color = palette.muted,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(Space.md))
            PrimaryButton(state.t("open_document"), modifier = Modifier.fillMaxWidth()) { ready() }
        } else {
            Text('''
new = '''    ToolDialog(state.t(titleKey), onClose) {
        run {
            Text('''
assert old in s
s = s.replace(old, new, 1)

# exports get a form of their own instead of falling through
old = '''        "compare" -> CompareTool(state, onClose)'''
new = '''        "export_docx", "export_md", "export_html" -> {
            ToolDialog(state.t(Catalog.byId(toolId)?.titleKey ?: toolId), onClose) {
                Text(
                    text = state.t("export_hint"),
                    color = palette.muted,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(Space.md))
                PrimaryButton(state.t("apply"), enabled = doc != null, modifier = Modifier.fillMaxWidth().testTag("exportApply")) {
                    if (doc == null) return@PrimaryButton
                    state.run {
                        val ext = when (toolId) {
                            "export_docx" -> "docx"
                            "export_md" -> "md"
                            else -> "html"
                        }
                        val out = File(Files.cacheDir(state.context, "exports"), "export_${System.currentTimeMillis()}.$ext")
                        out.parentFile?.mkdirs()
                        val count = when (toolId) {
                            "export_docx" -> Engine.exportDocx(doc.current, out)
                            "export_md" -> Engine.exportMarkdown(doc.current, out)
                            else -> Engine.exportHtml(doc.current, out)
                        }
                        state.done("${state.t("saved_to")} ${out.name} ($count)")
                        Files.share(state.context, out, Files.mimeFor(out))
                    }
                    onClose()
                }
            }
        }

        "compare" -> CompareTool(state, onClose)'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- i18n ----------------
p = base + 'ui/I18n.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace('        "open_document" to "Open the document",\n',
              '        "open_document" to "Open the document",\n'
              '        "export_hint" to "Exports the open document to a file you can share.",\n', 1)
s = s.replace('        "open_document" to "افتح المستند",\n',
              '        "open_document" to "افتح المستند",\n'
              '        "export_hint" to "بيصدّر المستند المفتوح لملف تقدر تشاركه.",\n', 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('patched')
