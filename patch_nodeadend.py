import io

base = '/workspace/qirtas/android/app/src/main/java/com/anir/qirtas/'

# ---------------- Catalog: placement map in one place ----------------
p = base + 'ui/Catalog.kt'
s = io.open(p, encoding='utf-8').read()
old = '    fun byId(id: String): Tool? = tools.firstOrNull { it.id == id }'
new = '''    fun byId(id: String): Tool? = tools.firstOrNull { it.id == id }

    /** Tools that work by tapping or dragging on the page, and the viewer mode they need. */
    val placement: Map<String, String> = mapOf(
        "add_text" to "add_text",
        "comment" to "note",
        "highlight" to "region",
        "redact" to "region",
        "stamp" to "region",
        "sign" to "region",
        "insert_image" to "region",
        "draw" to "draw",
        "edit" to "text",
    )

    fun modeFor(id: String): String? = placement[id]'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- i18n ----------------
p = base + 'ui/I18n.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace('        "tool_hint" to "This tool works on the open document.",\n',
              '        "tool_hint" to "This tool works on the open document.",\n'
              '        "pick_to_start" to "Pick a document to work on. Everything stays on this phone.",\n'
              '        "open_document" to "Open the document",\n'
              '        "use_recent" to "Or continue one of these",\n', 1)
s = s.replace('        "tool_hint" to "الأداة دي بتشتغل على المستند المفتوح.",\n',
              '        "tool_hint" to "الأداة دي بتشتغل على المستند المفتوح.",\n'
              '        "pick_to_start" to "اختار مستند تشتغل عليه. كل حاجة بتفضل على التليفون.",\n'
              '        "open_document" to "افتح المستند",\n'
              '        "use_recent" to "أو كمّل واحد من دول",\n', 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- Tools: the dead end becomes a way forward ----------------
p = base + 'ui/Tools.kt'
s = io.open(p, encoding='utf-8').read()
old = '''        "compare" -> CompareTool(state, onClose)
        "images_to_pdf" -> ImagesToPdfTool(state, onClose)
        else -> {
            ToolDialog(state.t(Catalog.byId(toolId)?.titleKey ?: toolId), onClose) {
                Text(state.t("tool_hint"), color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            }
        }
    }
}'''
new = '''        "compare" -> CompareTool(state, onClose)
        "images_to_pdf" -> ImagesToPdfTool(state, onClose)
        else -> StartOnDocumentTool(state, Catalog.byId(toolId)?.titleKey ?: toolId, toolId, onClose)
    }
}

/**
 * A tool that needs a document always has a way forward: open the one that is already open, or
 * pick a file, or continue a recent one. No dialog that can only be closed.
 */
@Composable
private fun StartOnDocumentTool(state: AppState, titleKey: String, toolId: String, onClose: () -> Unit) {
    val palette = LocalPalette.current
    val ready: () -> Unit = {
        val mode = Catalog.modeFor(toolId)
        if (mode != null) state.pendingMode = mode
        state.screen = Screen.Studio
        onClose()
    }
    val picker = rememberFilePicker(state) { file ->
        state.openNew(file, com.anir.qirtas.data.Files.displayName(file))
        ready()
    }

    ToolDialog(state.t(titleKey), onClose) {
        if (state.doc != null) {
            Text(
                text = state.t("tool_hint"),
                color = palette.muted,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(Space.md))
            PrimaryButton(state.t("open_document"), modifier = Modifier.fillMaxWidth()) { ready() }
        } else {
            Text(
                text = state.t("pick_to_start"),
                color = palette.muted,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(Space.md))
            PrimaryButton(state.t("open_file"), modifier = Modifier.fillMaxWidth().testTag("toolOpenFile")) {
                picker()
            }
            val choices = state.recents.filter { File(it.path).exists() }.take(3)
            if (choices.isNotEmpty()) {
                Spacer(Modifier.height(Space.md))
                Text(state.t("use_recent"), color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                choices.forEachIndexed { index, entry ->
                    Spacer(Modifier.height(Space.xs))
                    GroupCard {
                        SettingRow(
                            title = entry.name,
                            subtitle = "${state.t("page")} ${entry.page}",
                            onClick = {
                                state.openPath(entry.path)
                                ready()
                            },
                            modifier = Modifier.testTag("toolRecent_$index"),
                        ) { Chevron() }
                    }
                }
            }
        }
    }
}'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- Root: tools open the panel instead of erroring ----------------
p = base + 'MainActivity.kt'
s = io.open(p, encoding='utf-8').read()
old = '''        val placement = mapOf(
            "add_text" to "add_text",
            "comment" to "note",
            "highlight" to "region",
            "redact" to "region",
            "stamp" to "region",
            "sign" to "region",
            "insert_image" to "region",
            "draw" to "draw",
            "edit" to "text",
        )
'''
assert old in s
s = s.replace(old, '', 1)
old = '''        val openTool: (String) -> Unit = { id ->
            val mode = placement[id]
            if (mode != null && state.doc != null) {
                state.pendingMode = mode
                state.screen = Screen.Studio
            } else if (mode != null) {
                state.error = state.t("no_document")
            } else {
                activeTool = id
            }
        }'''
new = '''        val openTool: (String) -> Unit = { id ->
            val mode = com.anir.qirtas.ui.Catalog.modeFor(id)
            if (mode != null && state.doc != null) {
                state.pendingMode = mode
                state.screen = Screen.Studio
            } else {
                // No document yet: the tool's dialog offers to open one, then carries on.
                activeTool = id
            }
        }'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('patched')
