package com.anir.qirtas.ui

import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.IconButton
import android.graphics.BitmapFactory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.InsertPageBreak
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Approval
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anir.qirtas.data.Files
import com.anir.qirtas.engine.Engine
import com.anir.qirtas.update.Updater
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun iconFor(tool: String): ImageVector = when (tool) {
    // One family for every tool: Material Rounded, filled, drawn at the same optical size in the
    // tile, and one icon per meaning so no two tools look alike.
    "edit" -> Icons.Rounded.Edit
    "add_text" -> Icons.Rounded.NoteAdd
    "comment" -> Icons.Rounded.StickyNote2
    "highlight" -> Icons.Rounded.Highlight
    "draw" -> Icons.Rounded.Draw
    "stamp" -> Icons.Rounded.Approval
    "watermark" -> Icons.Rounded.BrandingWatermark
    "insert_image" -> Icons.Rounded.Image
    "export_docx" -> Icons.Rounded.Description
    "export_md" -> Icons.Rounded.TextSnippet
    "export_html" -> Icons.Rounded.Code
    "export_images" -> Icons.Rounded.PhotoLibrary
    "images_to_pdf" -> Icons.Rounded.PictureAsPdf
    "create_template" -> Icons.Rounded.Assignment
    "combine" -> Icons.Rounded.MergeType
    "organize" -> Icons.Rounded.GridView
    "split" -> Icons.Rounded.CallSplit
    "burst" -> Icons.Rounded.DynamicFeed
    "compress" -> Icons.Rounded.Compress
    "crop" -> Icons.Rounded.Crop
    "insert_blank" -> Icons.Rounded.InsertPageBreak
    "bates" -> Icons.Rounded.FormatListNumbered
    "sign" -> Icons.Rounded.Gesture
    "forms" -> Icons.Rounded.CheckBox
    "protect" -> Icons.Rounded.Lock
    "unlock" -> Icons.Rounded.LockOpen
    "redact" -> Icons.Rounded.Block
    "sanitize" -> Icons.Rounded.CleaningServices
    "compare" -> Icons.Rounded.Compare
    "preflight" -> Icons.Rounded.FactCheck
    "bookmarks" -> Icons.Rounded.Bookmark
    "text" -> Icons.Rounded.TextFields
    "spaces" -> Icons.Rounded.Folder
    "summary" -> Icons.Rounded.Summarize
    else -> Icons.Rounded.Description
}

/** Short, language-neutral stamp for the last time a document was read. */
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
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.bg),
        contentPadding = PaddingValues(
            start = Space.lg,
            end = Space.lg,
            top = Space.md,
            bottom = Space.xl + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
        ),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = state.t("app_name"),
                    modifier = Modifier.weight(1f),
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(
                    onClick = { state.screen = Screen.Settings },
                    modifier = Modifier.testTag("settingsButton"),
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = state.t("settings"),
                        tint = palette.muted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(Space.lg))
            Text(
                text = state.t("hero"),
                style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                color = palette.text,
            )
            Spacer(Modifier.height(Space.md))
            val shape = RoundedCornerShape(14.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(palette.accent)
                    .clickable { onOpen() }
                    .padding(vertical = Space.md + 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    tint = palette.onAccent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(Space.sm))
                Text(
                    text = state.t("open_file"),
                    color = palette.onAccent,
                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(Space.sm))
            Text(
                text = state.t("open_hint"),
                color = palette.muted,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
        }

        item { SectionLabel(state.t("suggested_tools")) }
        item {
            val suggested = listOf("organize", "compress", "sign", "export_docx", "preflight", "spaces")
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                suggested.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        row.forEach { id ->
                            val tool = Catalog.byId(id)
                            if (tool != null) {
                                Box(modifier = Modifier.weight(1f)) {
                                    ToolTile(iconFor(id), state.t(tool.titleKey), tag = "home_$id") { onTool(id) }
                                }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(Space.md))
            GroupCard {
                SettingRow(
                    title = state.t("browse_all"),
                    onClick = {
                        state.origin = Screen.Home
                        state.screen = Screen.Tools
                    },
                ) { Chevron() }
            }
        }

        item { SectionLabel(state.t("recent_files")) }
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
                        // Decoding on every recomposition of the row made a long recent list janky;
                        // the bitmap is now decoded once, off the main thread.
                        val thumb by produceState<android.graphics.Bitmap?>(null, entry.thumb) {
                            value = withContext(Dispatchers.IO) {
                                entry.thumb?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
                            }
                        }
                        val thumbBitmap = thumb
                        if (thumbBitmap != null) {
                            androidx.compose.foundation.Image(
                                bitmap = thumbBitmap.asImageBitmap(),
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
        item { Spacer(Modifier.height(Space.xl)) }
    }
}

@Composable
fun AllToolsScreen(state: AppState, onTool: (String) -> Unit) {
    val palette = LocalPalette.current
    var query by remember { mutableStateOf(state.toolsFilter) }
    var category by remember { mutableStateOf(state.toolCategory) }

    androidx.activity.compose.BackHandler(enabled = query.isNotEmpty() || category != "all") {
        if (query.isNotEmpty()) query = "" else category = "all"
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        AppBar(title = state.t("all_tools"), onBack = { state.screen = state.origin }) {
            Text(
                text = Catalog.tools.size.toString(),
                color = palette.muted,
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
            )
        }
        state.doc?.let { open ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Space.md, vertical = Space.xxs)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.card)
                    .padding(horizontal = Space.sm, vertical = Space.xs)
                    .testTag("activeDocument"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Description, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(Space.xs))
                Text(
                    text = "${state.t("active_document")} ${open.displayName} · ${state.t("page")} ${state.page}",
                    color = palette.muted,
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Space.md, vertical = Space.xs)
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.card)
                .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                .padding(horizontal = Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.muted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(Space.sm))
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = androidx.compose.material3.MaterialTheme.typography.bodyMedium.copy(color = palette.text),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(palette.accent),
                modifier = Modifier.weight(1f).testTag("toolSearch"),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            text = state.t("search_tools"),
                            color = palette.muted,
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        )
                    }
                    inner()
                },
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Space.sm)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Space.md),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            val chips = listOf("all" to state.t("all_tools")) + Catalog.categories.map { it to categoryLabel(state, it) }
            chips.forEach { (id, label) ->
                val active = category == id
                val shape = RoundedCornerShape(20.dp)
                Box(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (active) palette.accent.copy(alpha = 0.18f) else palette.card)
                        .border(1.dp, if (active) palette.accent else palette.line, shape)
                        .clickable { category = id }
                        .padding(horizontal = Space.sm, vertical = Space.xs),
                ) {
                    Text(
                        text = label,
                        color = if (active) palette.accent else palette.muted,
                        style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
        }
        val visible = Catalog.tools.filter { tool ->
            (category == "all" || tool.category == category) &&
                (query.isBlank() || state.t(tool.titleKey).contains(query, true) || tool.id.contains(query, true))
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(start = Space.md, end = Space.md, top = Space.xs, bottom = Space.lg),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize().testTag("toolsGrid"),
        ) {
            items(visible) { tool ->
                ToolTile(iconFor(tool.id), state.t(tool.titleKey), tag = "tool_${tool.id}") { onTool(tool.id) }
            }
        }
    }
}

fun categoryLabel(state: AppState, key: String): String = when (key) {
    Catalog.EDIT -> if (state.lang == Lang.AR) "تعديل" else "Edit"
    Catalog.CREATE -> if (state.lang == Lang.AR) "إنشاء" else "Create"
    Catalog.ORGANIZE -> if (state.lang == Lang.AR) "ترتيب" else "Organize"
    Catalog.SECURE -> if (state.lang == Lang.AR) "تأمين" else "Secure"
    Catalog.REVIEW -> if (state.lang == Lang.AR) "فحص" else "Review"
    else -> if (state.lang == Lang.AR) "ملفات متعددة" else "Multi-file"
}

@Composable
fun SettingsScreen(state: AppState) {
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    var langOpen by remember { mutableStateOf(false) }
    var updateState by remember { mutableStateOf<String?>(null) }
    var updateUrl by remember { mutableStateOf<String?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var engineState by remember { mutableStateOf<String?>(null) }
    var checkingEngine by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        AppBar(title = state.t("settings"), onBack = { state.screen = Screen.Home })
        LazyColumn(
            contentPadding = PaddingValues(
                start = Space.md,
                end = Space.md,
                top = Space.md,
                bottom = Space.xl + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
        ) {

            item { SectionLabel(state.t("appearance")) }
            item {
                GroupCard {
                    Box(modifier = Modifier.padding(start = Space.lg, end = Space.lg, top = Space.sm, bottom = Space.sm)) {
                        ChoiceRow(
                            options = listOf("dark" to state.t("dark"), "paper" to state.t("paper")),
                            selected = if (state.paper) "paper" else "dark",
                            onSelect = { state.choosePaper(it == "paper") },
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(Space.sm))
                GroupCard {
                    SettingRow(
                        title = state.t("invert_paper"),
                        subtitle = if (state.invert) state.t("invert") else null,
                    ) {
                        Switch(
                            checked = state.invert,
                            onCheckedChange = {
                                state.invert = it
                                com.anir.qirtas.data.Prefs.invertPaper = it
                            },
                            colors = androidx.compose.material3.SwitchDefaults.colors(
                                checkedThumbColor = palette.onAccent,
                                checkedTrackColor = palette.accent,
                                uncheckedThumbColor = palette.muted,
                                uncheckedTrackColor = palette.cardHigh,
                                uncheckedBorderColor = palette.line,
                            ),
                        )
                    }
                }
            }

            item { SectionLabel(state.t("language")) }
            item {
                GroupCard {
                    SettingRow(
                        title = state.t("language_current"),
                        subtitle = state.lang.label,
                        onClick = { langOpen = true },
                    ) { Chevron() }
                }
            }

            item { SectionLabel(state.t("check_updates")) }
            item {
                GroupCard {
                    SettingRow(
                        title = state.t("check_updates"),
                        subtitle = updateState,
                        onClick = {
                            if (checkingUpdate) return@SettingRow
                            checkingUpdate = true
                            updateState = state.t("update_checking")
                            updateUrl = null
                            scope.launch {
                                val release = withContext(Dispatchers.IO) { runCatching { Updater.latest() }.getOrNull() }
                                val check = Updater.evaluate(Updater.installedCode(), Updater.currentVersion(), release)
                                checkingUpdate = false
                                updateState = when (check) {
                                    is Updater.Check.UpToDate ->
                                        "${state.t("up_to_date")} (${check.current})"
                                    is Updater.Check.Available -> {
                                        updateUrl = check.url
                                        "${state.t("update_available")}: ${check.version}"
                                    }
                                    is Updater.Check.Failed -> state.t("update_failed")
                                }
                            }
                        },
                    ) {
                        if (checkingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = palette.accent,
                            )
                        } else {
                            Chevron()
                        }
                    }
                    updateUrl?.let { url ->
                        Box(modifier = Modifier.padding(start = Space.lg, end = Space.lg, bottom = Space.md)) {
                            PrimaryButton(state.t("download"), modifier = Modifier.fillMaxWidth()) {
                                Updater.openDownload(state.context, url)
                            }
                        }
                    }
                }
            }

            item { SectionLabel(state.t("engine_check")) }
            item {
                GroupCard {
                    SettingRow(
                        title = state.t("engine_check"),
                        subtitle = engineState,
                        onClick = {
                            if (checkingEngine) return@SettingRow
                            checkingEngine = true
                            engineState = state.t("engine_running")
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching { Engine.selfTest(Files.cacheDir(state.context, "selftest")) }
                                }
                                checkingEngine = false
                                val test = result.getOrNull()
                                engineState = when {
                                    test == null -> state.t("engine_failed")
                                    test.passed == test.total ->
                                        "${state.t("engine_ok")} (${test.passed}/${test.total})"
                                    else -> "${state.t("engine_failed")} (${test.passed}/${test.total})"
                                }
                            }
                        },
                    ) {
                        if (checkingEngine) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = palette.accent,
                            )
                        } else {
                            Chevron()
                        }
                    }
                }
            }

            item { SectionLabel(state.t("cli_console")) }
            item {
                GroupCard {
                    SettingRow(
                        title = state.t("cli_console"),
                        subtitle = state.t("cli_hint"),
                        onClick = { state.screen = Screen.Console },
                    ) { Chevron() }
                }
            }

            item { SectionLabel(state.t("mcp_server")) }
            item {
                GroupCard {
                    SettingRow(
                        title = state.t("mcp_server"),
                        subtitle = if (com.anir.qirtas.mcp.McpServer.running) state.t("mcp_on") else state.t("mcp_off"),
                        onClick = { state.screen = Screen.Mcp },
                    ) { Chevron() }
                }
            }

            item { SectionLabel(state.t("version")) }
            item {
                GroupCard {
                    SettingRow(title = state.t("app_name"), subtitle = state.t("version")) {
                        Text(
                            text = Updater.currentVersion(),
                            color = palette.muted,
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(Space.xl)) }
        }
    }

    if (langOpen) {
        ToolDialog(title = state.t("language"), onDismiss = { langOpen = false }) {
            Lang.ALL.forEach { lang ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { state.chooseLang(lang); langOpen = false }
                        .padding(vertical = Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        lang.label,
                        color = palette.text,
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (lang == state.lang) {
                        Text("✓", color = palette.accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
