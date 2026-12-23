package com.anir.qirtas.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.anir.qirtas.data.Files
import com.anir.qirtas.engine.Engine
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun OrganizeScreen(state: AppState) {
    val palette = LocalPalette.current
    val doc = state.doc
    val context = LocalContext.current
    if (doc == null) {
        Column(Modifier.fillMaxSize().background(palette.bg)) {
            AppBar(title = state.t("organize"), onBack = { state.screen = Screen.Studio })
            EmptyState(state.t("no_document")) {}
        }
        return
    }

    var order by remember(doc.revision) { mutableStateOf((1..doc.pageCount).toList()) }
    val rotations = remember(doc.revision) { mutableStateMapOf<Int, Int>() }
    val selected = remember(doc.revision) { mutableStateMapOf<Int, Boolean>() }
    val thumbs = remember(doc.revision) { mutableStateMapOf<Int, android.graphics.Bitmap>() }

    LaunchedEffect(doc.revision, order) {
        withContext(Dispatchers.IO) {
            order.forEach { page ->
                if (thumbs[page] == null) {
                    runCatching {
                        val out = File(Files.cacheDir(context, "thumbs"), "t_${doc.revision}_$page.png")
                        Engine.render(doc.current, page, 0.45f, out)
                        BitmapFactory.decodeFile(out.absolutePath)?.let { thumbs[page] = it }
                    }
                }
            }
        }
    }

    fun applyOrder() {
        state.run {
            doc.edit("organize") { from, to ->
                Engine.organize(from, order.map { it to (rotations[it] ?: 0) }, to)
            }
            state.done(state.t("tool_done"))
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        AppBar(title = state.t("organize"), onBack = { state.screen = Screen.Studio }) {
            Text("${order.size}", color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelMedium)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.xxs),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            GhostButton(state.t("rotate_ccw"), Modifier.weight(1f)) {
                order.filter { selected[it] == true }.forEach { page ->
                    rotations[page] = ((rotations[page] ?: 0) - 90 + 360) % 360
                }
                applyOrder()
            }
            GhostButton(state.t("rotate_cw"), Modifier.weight(1f)) {
                order.filter { selected[it] == true }.forEach { page ->
                    rotations[page] = ((rotations[page] ?: 0) + 90) % 360
                }
                applyOrder()
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.xxs),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            GhostButton(state.t("delete_page"), Modifier.weight(1f), tint = palette.accent) {
                val drop = order.filter { selected[it] == true }
                if (drop.isNotEmpty() && drop.size < order.size) {
                    order = order.filter { it !in drop }
                    applyOrder()
                }
            }
            GhostButton(state.t("duplicate_page"), Modifier.weight(1f)) {
                val picks = order.filter { selected[it] == true }
                if (picks.isNotEmpty()) {
                    val next = order.toMutableList()
                    picks.forEach { page -> next.add(next.indexOf(page) + 1, page) }
                    order = next
                    applyOrder()
                }
            }
            GhostButton(state.t("insert_blank"), Modifier.weight(1f)) {
                state.run {
                    doc.edit("blank") { from, to -> Engine.insertBlank(from, state.page, to) }
                    state.done(state.t("tool_done"))
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.xxs),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            GhostButton(state.t("select_all"), Modifier.weight(1f)) {
                order.forEach { selected[it] = true }
            }
            GhostButton(state.t("clear_selection"), Modifier.weight(1f)) {
                selected.clear()
            }
            GhostButton(state.t("extract"), Modifier.weight(1f)) {
                val picks = order.filter { selected[it] == true }
                if (picks.isNotEmpty()) {
                    state.run {
                        val out = workingFile(state, "extract")
                        Engine.organize(doc.current, picks.map { it to (rotations[it] ?: 0) }, out)
                        state.openNew(out, "extract.pdf")
                    }
                }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(Space.sm),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(order) { index, page ->
                val isSelected = selected[page] == true
                val shape = RoundedCornerShape(10.dp)
                Column(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (isSelected) palette.accent.copy(alpha = 0.14f) else palette.card)
                        .border(1.dp, if (isSelected) palette.accent else palette.line, shape)
                        .clickable { selected[page] = !isSelected }
                        .padding(Space.xs),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(6.dp)).background(palette.cardHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = thumbs[page]
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Spacer(Modifier.height(Space.xxs))
                    Text(
                        text = "$page" + if ((rotations[page] ?: 0) != 0) " · ${rotations[page]}°" else "",
                        color = palette.muted,
                        style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
fun SpacesScreen(state: AppState) {
    val palette = LocalPalette.current
    var files by remember { mutableStateOf(listOf<File>()) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Triple<File, Int, String>>>(emptyList()) }
    val picker = rememberFilePicker(state) { file -> files = files + file }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        AppBar(title = state.t("spaces"), onBack = { state.screen = Screen.Home })
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            GhostButton(state.t("add_files"), Modifier.weight(1f)) { picker() }
            PrimaryButton(state.t("search"), Modifier.weight(1f), enabled = files.isNotEmpty() && query.isNotBlank()) {
                state.run {
                    val hits = mutableListOf<Triple<File, Int, String>>()
                    files.forEach { file ->
                        runCatching { Engine.search(file, query) }.getOrNull()?.forEach { hit ->
                            hits.add(Triple(file, hit.page, hit.snippet))
                        }
                    }
                    results = hits
                }
            }
        }
        Column(modifier = Modifier.padding(horizontal = Space.md)) {
            Field(state.t("search_in_files"), query, { query = it })
        }
        Text(
            text = "${files.size} · ${results.size} ${state.t("results")}",
            color = palette.muted,
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = Space.md, vertical = Space.xs),
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(1),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(results) { _, item ->
                val (file, page, snippet) = item
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.card)
                        .clickable {
                            state.openNew(file, Files.displayName(file))
                            state.page = page
                        }
                        .padding(Space.md),
                ) {
                    Text(Files.displayName(file), color = palette.text, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                    Text("${state.t("page")} $page", color = palette.accent, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(Space.xxs))
                    Text(snippet, color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
