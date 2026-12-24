import io

base = '/workspace/qirtas/android/app/src/main/java/com/anir/qirtas/'

# ---------------- QirtasApp ----------------
p = base + 'QirtasApp.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace('import com.anir.qirtas.data.Prefs\n', 'import com.anir.qirtas.data.Prefs\nimport com.anir.qirtas.data.Recents\n', 1)
s = s.replace('        Prefs.init(this)\n', '        Prefs.init(this)\n        Recents.init(this)\n', 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- i18n ----------------
p = base + 'ui/I18n.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace('        "recent_empty" to "The files you open will show up here",\n',
              '        "recent_empty" to "The files you open will show up here",\n'
              '        "recent_missing" to "File not found - pick it again",\n'
              '        "recent_locate" to "Find file",\n'
              '        "recent_remove" to "Remove from list",\n'
              '        "recent_most" to "Most recent",\n', 1)
s = s.replace('        "recent_empty" to "الملفات اللي هتفتحها هتظهر هنا",\n',
              '        "recent_empty" to "الملفات اللي هتفتحها هتظهر هنا",\n'
              '        "recent_missing" to "الملف مش موجود · حدده تاني",\n'
              '        "recent_locate" to "حدد الملف",\n'
              '        "recent_remove" to "شيله من القائمة",\n'
              '        "recent_most" to "الأحدث",\n', 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- Home recents ----------------
p = base + 'ui/Screens.kt'
s = io.open(p, encoding='utf-8').read()

start = s.index('        item { SectionLabel(state.t("recent_files")) }')
end = s.index('        item { Spacer(Modifier.height(Space.xl)) }')
new = '''        item { SectionLabel(state.t("recent_files")) }
        if (state.recents.isEmpty()) {
            item {
                GroupCard {
                    Text(
                        text = state.t("recent_empty"),
                        color = palette.muted,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().padding(Space.lg),
                    )
                }
            }
        } else {
            itemsIndexed(state.recents) { index, entry ->
                val file = File(entry.path)
                val exists = file.exists()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Space.xs)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.card)
                        .clickable(enabled = exists) { state.openPath(entry.path) }
                        .padding(horizontal = Space.sm, vertical = Space.sm)
                        .testTag("recent_$index"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(58.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.cardHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        val thumb = entry.thumb?.let { BitmapFactory.decodeFile(it) }
                        if (thumb != null) {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                tint = palette.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(Space.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.name,
                            color = if (exists) palette.text else palette.muted,
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (exists) {
                                "${state.t("page")} ${entry.page} · ${readTime(entry.updatedAt)}"
                            } else {
                                state.t("recent_missing")
                            },
                            color = if (exists) palette.muted else palette.accent,
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                        if (exists && index == 0) {
                            Text(
                                text = state.t("recent_most"),
                                color = palette.accent,
                                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                modifier = Modifier.testTag("recentMost"),
                            )
                        }
                    }
                    if (!exists) {
                        IconButton(
                            onClick = {
                                pendingRelink = entry.path
                                relinkPicker()
                            },
                            modifier = Modifier.testTag("recentLocate_$index"),
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = state.t("recent_locate"), tint = palette.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(
                        onClick = { state.forget(entry.path) },
                        modifier = Modifier.testTag("recentRemove_$index"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = state.t("recent_remove"), tint = palette.muted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
'''
s = s[:start] + new + s[end:]

# pendingRelink state + picker at the top of HomeScreen
old = '''@Composable
fun HomeScreen(state: AppState, onOpen: () -> Unit, onTool: (String) -> Unit) {
    val palette = LocalPalette.current'''
new = '''/** Short, language-neutral stamp for the last time a document was read. */
private fun readTime(ts: Long): String {
    if (ts <= 0L) return ""
    val then = java.util.Calendar.getInstance().apply { timeInMillis = ts }
    val now = java.util.Calendar.getInstance()
    val sameDay = then.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR) &&
        then.get(java.util.Calendar.DAY_OF_YEAR) == now.get(java.util.Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "HH:mm" else "d MMM"
    return java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).format(java.util.Date(ts))
}

@Composable
fun HomeScreen(state: AppState, onOpen: () -> Unit, onTool: (String) -> Unit) {
    val palette = LocalPalette.current
    var pendingRelink by remember { mutableStateOf<String?>(null) }
    val relinkPicker = rememberFilePicker(state) { file ->
        val old = pendingRelink
        pendingRelink = null
        if (old != null) state.relink(old, file.absolutePath)
    }'''
assert old in s
s = s.replace(old, new, 1)

# imports used by the new rows
s = s.replace('import androidx.compose.foundation.layout.width\n',
              'import androidx.compose.foundation.layout.width\nimport androidx.compose.foundation.layout.height\n', 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('screens patched')
