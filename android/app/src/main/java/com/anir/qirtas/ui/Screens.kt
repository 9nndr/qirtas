package com.anir.qirtas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowForward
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
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import java.io.File

fun iconFor(tool: String): ImageVector = when (tool) {
    "edit" -> Icons.Rounded.Edit
    "add_text" -> Icons.Rounded.NoteAdd
    "comment" -> Icons.Rounded.Article
    "highlight" -> Icons.Rounded.Highlight
    "draw" -> Icons.Rounded.Draw
    "stamp" -> Icons.Rounded.Star
    "watermark" -> Icons.Rounded.Star
    "insert_image" -> Icons.Rounded.Image
    "export_docx" -> Icons.Rounded.Description
    "export_md" -> Icons.Rounded.TextSnippet
    "export_html" -> Icons.Rounded.Code
    "export_images" -> Icons.Rounded.PhotoLibrary
    "images_to_pdf" -> Icons.Rounded.PictureAsPdf
    "create_template" -> Icons.Rounded.Article
    "combine" -> Icons.Rounded.CallSplit
    "organize" -> Icons.Rounded.GridView
    "split" -> Icons.Rounded.CallSplit
    "burst" -> Icons.Rounded.CallSplit
    "compress" -> Icons.Rounded.Compress
    "crop" -> Icons.Rounded.Crop
    "insert_blank" -> Icons.Rounded.NoteAdd
    "bates" -> Icons.Rounded.FormatListNumbered
    "sign" -> Icons.Rounded.Draw
    "forms" -> Icons.Rounded.Assignment
    "protect" -> Icons.Rounded.Lock
    "unlock" -> Icons.Rounded.LockOpen
    "redact" -> Icons.Rounded.VisibilityOff
    "sanitize" -> Icons.Rounded.DeleteSweep
    "compare" -> Icons.Rounded.Compare
    "preflight" -> Icons.Rounded.CheckCircle
    "bookmarks" -> Icons.Rounded.Bookmark
    "text" -> Icons.Rounded.TextSnippet
    "spaces" -> Icons.Rounded.Folder
    "summary" -> Icons.Rounded.Summarize
    else -> Icons.Rounded.Description
}

@Composable
fun HomeScreen(state: AppState, onOpen: () -> Unit, onTool: (String) -> Unit) {
    val palette = LocalPalette.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.bg),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(Space.md),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.t("app_name"),
                        style = androidx.compose.material3.MaterialTheme.typography.headlineLarge,
                        color = palette.text,
                    )
                    Text(
                        text = state.t("tagline"),
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        color = palette.muted,
                    )
                }
                TextButton(onClick = { state.screen = Screen.Settings }) {
                    Icon(Icons.Rounded.Settings, contentDescription = state.t("settings"), tint = palette.muted)
                }
            }
        }

        item {
            val shape = RoundedCornerShape(18.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Space.md)
                    .clip(shape)
                    .background(palette.accent.copy(alpha = 0.12f))
                    .border(1.dp, palette.accent.copy(alpha = 0.35f), shape)
                    .padding(Space.lg),
            ) {
                Text(
                    text = state.t("hero"),
                    style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
                    color = palette.text,
                )
                Spacer(Modifier.height(Space.md))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    PrimaryButton(text = state.t("open_file"), onClick = onOpen, modifier = Modifier.weight(1f))
                    GhostButton(text = state.t("all_tools"), onClick = { state.screen = Screen.Tools }, modifier = Modifier.weight(1f))
                }
            }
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
                                    ToolTile(iconFor(id), state.t(tool.titleKey)) { onTool(id) }
                                }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        item { SectionLabel(state.t("recent_files")) }
        if (state.recent.isEmpty()) {
            item { EmptyState(state.t("empty_state")) {} }
        } else {
            items(state.recent) { path ->
                val file = File(path)
                val exists = file.exists()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Space.xxs)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.card)
                        .clickable(enabled = exists) { state.openPath(path) }
                        .padding(Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Space.sm))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Files.displayName(file),
                            color = if (exists) palette.text else palette.muted,
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (exists) "${file.length() / 1024} KB" else "—",
                            color = palette.muted,
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                        )
                    }
                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = palette.muted, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
fun AllToolsScreen(state: AppState, onTool: (String) -> Unit) {
    val palette = LocalPalette.current
    var query by remember { mutableStateOf(state.toolsFilter) }
    var category by remember { mutableStateOf(state.toolCategory) }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        AppBar(
            title = state.t("all_tools"),
            onBack = { state.screen = Screen.Home },
        ) {
            Text(
                text = Catalog.tools.size.toString(),
                color = palette.muted,
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
            )
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(state.t("search_tools"), style = androidx.compose.material3.MaterialTheme.typography.bodySmall) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.muted, modifier = Modifier.size(17.dp)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md).testTag("toolSearch"),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Space.md, vertical = Space.sm),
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
            contentPadding = androidx.compose.foundation.layout.PaddingValues(Space.md),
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
    var langOpen by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf<String?>(null) }
    var updateInfo by remember { mutableStateOf<String?>(null) }
    var updateUrl by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        AppBar(title = state.t("settings"), onBack = { state.screen = Screen.Home })
        LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(Space.md)) {
            item {
                CardBox(modifier = Modifier.fillMaxWidth()) {
                    Text(state.t("theme"), color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(Space.sm))
                    ChoiceRow(
                        options = listOf("dark" to state.t("dark"), "paper" to state.t("paper")),
                        selected = if (state.paper) "paper" else "dark",
                        onSelect = { state.choosePaper(it == "paper") },
                    )
                }
            }
            item {
                Spacer(Modifier.height(Space.sm))
                CardBox(modifier = Modifier.fillMaxWidth(), onClick = { langOpen = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(state.t("language"), color = palette.text, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                            Text(state.lang.label, color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                        }
                        Text("${I18n.count()}", color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                    }
                }
            }
            item {
                Spacer(Modifier.height(Space.sm))
                CardBox(modifier = Modifier.fillMaxWidth()) {
                    ToggleRow(state.t("invert_paper"), state.invert) { state.invert = it; com.anir.qirtas.data.Prefs.invertPaper = it }
                    Text(
                        text = state.t("engine_check"),
                        color = palette.text,
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                state.run {
                                    val dir = Files.cacheDir(state.context, "selftest")
                                    val result = com.anir.qirtas.engine.Engine.selfTest(dir)
                                    checkResult = "${result.passed}/${result.total}"
                                }
                            }
                            .padding(vertical = Space.sm),
                    )
                    if (checkResult != null) {
                        Text(checkResult!!, color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                    }
                }
            }
            item {
                Spacer(Modifier.height(Space.sm))
                CardBox(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = state.t("check_updates"),
                        color = palette.text,
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                state.run {
                                    val release = com.anir.qirtas.update.Updater.latest()
                                    updateInfo = when {
                                        release == null -> state.t("tool_failed")
                                        com.anir.qirtas.update.Updater.isNewer(release.version, com.anir.qirtas.update.Updater.currentVersion()) ->
                                            "${state.t("update_available")}: ${release.version}"
                                        else -> state.t("up_to_date")
                                    }
                                    updateUrl = release?.apkUrl
                                }
                            }
                            .padding(vertical = Space.xs),
                    )
                    updateInfo?.let { info ->
                        Text(info, color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                        updateUrl?.let { url ->
                            Spacer(Modifier.height(Space.xs))
                            GhostButton(state.t("share"), modifier = Modifier.fillMaxWidth()) {
                                com.anir.qirtas.update.Updater.openDownload(state.context, url)
                            }
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(Space.sm))
                CardBox(modifier = Modifier.fillMaxWidth()) {
                    Text(state.t("version"), color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                    Text(
                        text = com.anir.qirtas.update.Updater.currentVersion(),
                        color = palette.text,
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    )
                }
            }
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
                    Text(lang.label, color = palette.text, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    if (lang == state.lang) {
                        Text("✓", color = palette.accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
