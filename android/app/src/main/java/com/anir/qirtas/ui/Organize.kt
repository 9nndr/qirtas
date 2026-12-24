package com.anir.qirtas.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import com.anir.qirtas.data.Files
import com.anir.qirtas.engine.Engine
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Page organiser. The working state (order, rotations, selection) is the source of truth on this
 * screen; every action writes a new revision of the document through the engine and then re-reads
 * the page count, so what is shown and what is saved can never disagree.
 */
@OptIn(ExperimentalFoundationApi::class)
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

    // Stable for as long as this screen is open, so engine edits do not wipe the selection.
    val sessionKey = remember { doc.current.absolutePath }
    var order by remember(sessionKey) { mutableStateOf((1..doc.pageCount).toList()) }
    val rotations = remember(sessionKey) { mutableStateMapOf<Int, Int>() }
    // Keyed by position in `order`, not by page number: a duplicated page would otherwise make two
    // tiles share one selection and act twice.
    val selected = remember(sessionKey) { mutableStateMapOf<Int, Boolean>() }
    val thumbs = remember(sessionKey) { mutableStateMapOf<Int, android.graphics.Bitmap>() }
    var confirmDelete by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf<Int?>(null) }
    var dragDy by remember { mutableStateOf(0f) }

    /**
     * Thumbnails are drawn by the tiles that are actually on screen, not for the whole document in
     * one go: a 200 page file used to render 200 images and hold them all in memory at once.
     */
    suspend fun thumbFor(page: Int) {
        if (thumbs[page] != null) return
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val out = Files.renderTarget(context, "thumbs", "t_${doc.revision}_$page.png", keep = 40)
                Engine.render(doc.current, page, 0.4f, out)
                BitmapFactory.decodeFile(out.absolutePath)
            }.getOrNull()
        } ?: return
        if (thumbs.size > 60) {
            thumbs.keys.filter { it != page }.take(thumbs.size - 40).forEach { thumbs.remove(it) }
        }
        thumbs[page] = bmp
    }

    fun selectedIndices(): List<Int> = order.indices.filter { selected[it] == true }

    fun selection(): List<Int> = selectedIndices().map { order[it] }

    /** Writes the current order and rotations to a new revision of the document. */
    fun saveOrder(tag: String, newOrder: List<Int>, newRotations: Map<Int, Int>, message: String) {
        state.run {
            val out = File(Files.dir(context, "docs"), "${System.currentTimeMillis()}_$tag.pdf")
            Engine.organize(doc.current, newOrder.map { it to (newRotations[it] ?: 0) }, out)
            doc.replaceWith(out)
            thumbs.clear()
            order = newOrder
            selected.clear()
            rotations.clear()
            rotations.putAll(newRotations)
            state.done(message)
        }
    }

    fun rotate(delta: Int) {
        val picks = selection().ifEmpty { listOf(state.page.coerceIn(1, doc.pageCount)) }
        val next = rotations.toMutableMap()
        picks.forEach { page -> next[page] = (((next[page] ?: 0) + delta) % 360 + 360) % 360 }
        saveOrder("rotate", order, next, "${state.t("rotate_cw")} · ${picks.size}")
    }

    fun remove() {
        val drop = selectedIndices()
        if (drop.isEmpty()) {
            state.error = state.t("select_pages_first")
            return
        }
        if (drop.size >= order.size) {
            state.error = state.t("cannot_delete_all")
            return
        }
        val next = order.filterIndexed { index, _ -> index !in drop }
        selected.clear()
        saveOrder("delete", next, rotations.toMap(), "${state.t("delete_page")} · ${drop.size}")
    }

    fun duplicate() {
        val picks = selectedIndices()
        if (picks.isEmpty()) {
            state.error = state.t("select_pages_first")
            return
        }
        val next = mutableListOf<Int>()
        order.forEachIndexed { index, page ->
            next.add(page)
            if (selected[index] == true) next.add(page)
        }
        saveOrder("duplicate", next, rotations.toMap(), "${state.t("duplicate_page")} · ${picks.size}")
    }

    fun insertBlank() {
        state.run {
            val out = File(Files.dir(context, "docs"), "${System.currentTimeMillis()}_blank.pdf")
            Engine.insertBlank(doc.current, state.page.coerceIn(1, doc.pageCount), out)
            doc.replaceWith(out)
            thumbs.clear()
            order = (1..doc.pageCount).toList()
            state.done(state.t("insert_blank"))
        }
    }

    fun extract() {
        val picks = selection()
        if (picks.isEmpty()) {
            state.error = state.t("select_pages_first")
            return
        }
        state.run {
            val out = File(Files.cacheDir(context, "exports"), "extract_${System.currentTimeMillis()}.pdf")
            out.parentFile?.mkdirs()
            Engine.organize(doc.current, picks.map { it to (rotations[it] ?: 0) }, out)
            state.done("${state.t("saved_to")} ${out.name} (${picks.size})")
            Files.share(context, out, "application/pdf")
        }
    }

    var jumpOpen by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        AppBar(title = state.t("organize"), onBack = { state.screen = Screen.Studio }) {
            Text(
                text = "${state.page}/${order.size}" + if (selection().isNotEmpty()) " · ${selection().size}" else "",
                color = palette.muted,
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                modifier = Modifier.testTag("organizeCount"),
            )
            IconButton(
                onClick = { jumpOpen = true },
                modifier = Modifier.testTag("organizeJump"),
            ) {
                Icon(Icons.Rounded.Numbers, contentDescription = state.t("jump_page"), tint = palette.text)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.xxs),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            GhostButton(state.t("rotate_ccw"), Modifier.weight(1f)) { rotate(-90) }
            GhostButton(state.t("rotate_cw"), Modifier.weight(1f)) { rotate(90) }
            GhostButton(state.t("delete_page"), Modifier.weight(1f)) { confirmDelete = true }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.xxs),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            GhostButton(state.t("duplicate_page"), Modifier.weight(1f)) { duplicate() }
            GhostButton(state.t("insert_blank"), Modifier.weight(1f)) { insertBlank() }
            GhostButton(state.t("extract"), Modifier.weight(1f)) { extract() }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.xxs),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            GhostButton(state.t("select_all"), Modifier.weight(1f)) { order.indices.forEach { selected[it] = true } }
            GhostButton(state.t("clear_selection"), Modifier.weight(1f)) { selected.clear() }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(start = Space.sm, end = Space.sm, top = Space.xs, bottom = Space.lg),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            state = gridState,
            modifier = Modifier.fillMaxSize().testTag("pagesGrid"),
        ) {
            itemsIndexed(order) { index, page ->
                LaunchedEffect(page, doc.revision) { thumbFor(page) }
                val isSelected = selected[index] == true
                val shape = RoundedCornerShape(10.dp)
                Column(
                    modifier = Modifier
                        .testTag("page_$page")
                        .clip(shape)
                        .background(if (isSelected) palette.accent.copy(alpha = 0.16f) else palette.card)
                        .border(1.dp, if (isSelected) palette.accent else palette.line, shape)
                        .combinedClickable(
                            onClick = {
                                // A tap opens that page in the viewer.
                                state.page = page
                                state.screen = Screen.Studio
                            },
                            onLongClick = {
                                if (selected[index] == true) selected.remove(index) else selected[index] = true
                            },
                        )
                        .pointerInput(order) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { dragging = index; dragDy = 0f },
                                onDrag = { _, drag ->
                                    dragDy += drag.y
                                    val steps = (dragDy / 160f).roundToInt()
                                    if (steps != 0) {
                                        val from = dragging ?: return@detectDragGesturesAfterLongPress
                                        val to = (from + steps).coerceIn(0, order.size - 1)
                                        if (to != from) {
                                            val next = order.toMutableList()
                                            val moved = next.removeAt(from)
                                            next.add(to, moved)
                                            order = next
                                            dragging = to
                                            dragDy = 0f
                                        }
                                    }
                                },
                                onDragEnd = {
                                    dragging = null
                                    saveOrder("reorder", order, rotations.toMap(), state.t("tool_done"))
                                },
                                onDragCancel = { dragging = null },
                            )
                        }
                        .padding(Space.xs),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.74f).clip(RoundedCornerShape(6.dp)).background(palette.cardHigh),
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
                        Box(modifier = Modifier.align(Alignment.TopEnd)) {
                            IconButton(
                                onClick = {
                                    if (selected[index] == true) selected.remove(index) else selected[index] = true
                                },
                                modifier = Modifier.size(30.dp).testTag("select_$page"),
                            ) {
                                Icon(
                                    if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = state.t("select_page"),
                                    tint = if (isSelected) palette.accent else palette.muted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(Space.xxs))
                    Text(
                        text = "$page" + if ((rotations[page] ?: 0) != 0) " · ${rotations[page]}°" else "",
                        color = if (isSelected) palette.accent else palette.muted,
                        style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }

    if (jumpOpen) {
        var value by remember { mutableStateOf(state.page.toString()) }
        ToolDialog(title = state.t("jump_page"), onDismiss = { jumpOpen = false }) {
            Field("${state.t("page")} 1–${order.size}", value, { input -> value = input.filter { it.isDigit() } }, numeric = true, tag = "organizeJumpField")
            Spacer(Modifier.height(Space.sm))
            PrimaryButton(state.t("apply"), modifier = Modifier.testTag("organizeJumpApply")) {
                val target = value.toIntOrNull()
                if (target != null) {
                    val page = target.coerceIn(1, order.size)
                    state.page = page
                    jumpOpen = false
                    scope.launch { gridState.animateScrollToItem((page - 1).coerceAtLeast(0)) }
                } else {
                    jumpOpen = false
                }
            }
        }
    }

    if (confirmDelete) {
        ToolDialog(title = state.t("delete_page"), onDismiss = { confirmDelete = false }) {
            Text(
                text = "${state.t("delete_page")}: ${selection().size}",
                color = palette.muted,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(Space.md))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                GhostButton(state.t("cancel"), Modifier.weight(1f)) { confirmDelete = false }
                PrimaryButton(state.t("delete"), Modifier.weight(1f)) {
                    confirmDelete = false
                    remove()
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
            contentPadding = PaddingValues(Space.md),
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
