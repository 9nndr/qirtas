package com.anir.qirtas.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.anir.qirtas.data.Files
import com.anir.qirtas.data.Prefs
import com.anir.qirtas.data.Recents
import com.anir.qirtas.engine.Engine
import com.anir.qirtas.engine.PageElements
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Runs one engine render off the main thread on its own worker, so a render that never returns
 * cannot block the renders that follow it.
 */
private val renderPool = java.util.concurrent.Executors.newCachedThreadPool()

private suspend fun renderOnWorker(block: () -> android.graphics.Bitmap?): android.graphics.Bitmap? =
    suspendCancellableCoroutine { continuation ->
        renderPool.execute {
            val result = runCatching { block() }.getOrNull()
            if (continuation.isActive) continuation.resume(result)
        }
    }

private enum class Mode { VIEW, REGION, DRAW, NOTE, TEXT, ADD_TEXT }

private enum class RegionAction { HIGHLIGHT, REDACT, STAMP, IMAGE, SIGNATURE }

@Composable
fun StudioScreen(state: AppState, onTool: (String) -> Unit) {
    val palette = LocalPalette.current
    val doc = state.doc
    val context = LocalContext.current
    // Arrows follow the reading direction: in Arabic "previous" is on the right.
    val rtl = LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl

    if (doc == null) {
        Column(
            modifier = Modifier.fillMaxSize().background(palette.bg).padding(Space.lg),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(state.t("no_document"), color = palette.muted)
        }
        return
    }

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var mode by remember { mutableStateOf(Mode.VIEW) }
    var selection by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var strokes by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
    var regionAction by remember { mutableStateOf<RegionAction?>(null) }
    var regionDialog by remember { mutableStateOf(false) }
    var elements by remember { mutableStateOf<PageElements?>(null) }
    var editTextBlock by remember { mutableStateOf<com.anir.qirtas.engine.TextBlock?>(null) }
    var editImageBlock by remember { mutableStateOf<com.anir.qirtas.engine.ImageBlock?>(null) }
    var notePoint by remember { mutableStateOf<Offset?>(null) }
    var textPoint by remember { mutableStateOf<Offset?>(null) }
    var signatureFile by remember { mutableStateOf<File?>(null) }
    var signatureDialog by remember { mutableStateOf(false) }
    var stampDialog by remember { mutableStateOf(false) }
    var zoom by rememberSaveable { mutableStateOf(state.zoom) }
    var panX by rememberSaveable { mutableStateOf(0f) }
    var panY by rememberSaveable { mutableStateOf(0f) }
    var fitPage by rememberSaveable { mutableStateOf(false) }
    var zoomMenu by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    var scrollMode by remember { mutableStateOf(Prefs.scrollMode) }
    var rendering by remember { mutableStateOf(true) }
    var renderError by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableStateOf(0) }
    var renderScale by remember { mutableStateOf(2f) }
    var thumbPath by remember { mutableStateOf<String?>(null) }
    var jumpOpen by remember { mutableStateOf(false) }
    val picker = rememberImagePicker(state) { file -> signatureFile = file; mode = Mode.REGION; regionAction = RegionAction.SIGNATURE }
    val saveCopy = rememberSaver(state, doc.displayName) { name -> state.done("${state.t("saved_to")} $name") }

    LaunchedEffect(state.pendingMode) {
        when (state.pendingMode) {
            "add_text" -> mode = Mode.ADD_TEXT
            "note" -> mode = Mode.NOTE
            "region" -> mode = Mode.REGION
            "draw" -> mode = Mode.DRAW
            "text" -> mode = Mode.TEXT
        }
        if (state.pendingMode != null) state.pendingMode = null
    }

    // Render at the resolution the current zoom needs, so a zoomed page stays sharp instead of
    // showing an upscaled bitmap. A page already rendered is reused as-is, so coming back from
    // another screen never re-renders and never shows a spinner.
    val wantedScale = (2f * zoom).coerceIn(2f, 4f)
    val pageKey = "${doc.current.absolutePath}|${doc.revision}|${state.page}|$wantedScale"
    LaunchedEffect(pageKey, retryTick) {
        val cached = state.cachedPage(pageKey)
        if (cached != null) {
            bitmap = cached
            rendering = false
            renderError = null
            if (mode != Mode.TEXT) elements = null
            return@LaunchedEffect
        }
        if (wantedScale > renderScale) kotlinx.coroutines.delay(200)
        rendering = true
        renderError = null
        val page = state.page
        val scale = wantedScale
        val file = doc.current
        // A render that never comes back must not leave the screen on a spinner forever.
        val frame = withTimeoutOrNull(20_000) {
            renderOnWorker {
                runCatching {
                    val dir = Files.cacheDir(context, "render")
                    val out = File(dir, "page_${page}_${file.lastModified()}_${scale}.png")
                    val tmp = File(dir, "page_${page}_${file.lastModified()}_${scale}.part.png")
                    if (tmp.exists()) tmp.delete()
                    val rendered = Engine.render(file, page, scale, tmp)
                    val bitmap = BitmapFactory.decodeFile(tmp.absolutePath)
                    // A decoder will happily hand back half a PNG. Only accept a page whose pixels
                    // match the size the engine says it produced, so a page is never left half drawn.
                    val complete = bitmap != null &&
                        bitmap.width >= rendered.width - 1 &&
                        bitmap.height >= rendered.height - 1
                    if (complete) {
                        if (out.exists()) out.delete()
                        tmp.renameTo(out)
                        bitmap
                    } else {
                        tmp.delete()
                        null
                    }
                }.getOrNull()
            }
        }
        if (frame != null) {
            state.cachePage(pageKey, frame)
            bitmap = frame
            // A small copy of the page he stopped on, for the recent list.
            thumbPath = Recents.writeThumb(context, state.openedPath ?: doc.current.absolutePath, frame) ?: thumbPath
            renderError = null
        } else {
            renderError = state.t("render_failed")
        }
        renderScale = scale
        rendering = false
        if (mode != Mode.TEXT) elements = null
    }

    // Where he is now, kept for the recent list and for reopening the file later.
    LaunchedEffect(state.page, zoom, scrollMode, thumbPath) {
        if (!scrollMode) state.rememberPosition(state.page, 0, zoom, false, thumbPath)
    }

    // A new page starts fitted, never zoomed into the middle of the previous page. The page he
    // stopped on when he last read this file is the exception: that zoom is restored on purpose.
    var lastPage by remember { mutableStateOf(state.page) }
    LaunchedEffect(state.page, scrollMode) {
        if (!scrollMode && state.page != lastPage) {
            zoom = 1f
            panX = 0f
            panY = 0f
        }
        lastPage = state.page
    }

    LaunchedEffect(mode, state.page, doc.revision) {
        if (mode == Mode.TEXT) {
            elements = withContext(Dispatchers.IO) { runCatching { Engine.pageElements(doc.current, state.page) }.getOrNull() }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        AppBar(
            title = doc.displayName,
            onBack = { state.screen = Screen.Home },
        ) {
            // The tools live one tap away, in the bar, not behind an overflow.
            IconButton(
                onClick = {
                    state.origin = Screen.Studio
                    state.screen = Screen.Tools
                },
                modifier = Modifier.testTag("toolsButton"),
            ) {
                Icon(Icons.Rounded.Apps, contentDescription = state.t("all_tools"), tint = palette.accent)
            }
            IconButton(onClick = { doc.undo() }, enabled = doc.canUndo) {
                Icon(Icons.Rounded.Undo, contentDescription = state.t("undo"), tint = if (doc.canUndo) palette.text else palette.muted)
            }
            IconButton(onClick = { doc.redo() }, enabled = doc.canRedo) {
                Icon(Icons.Rounded.Redo, contentDescription = state.t("redo"), tint = if (doc.canRedo) palette.text else palette.muted)
            }
            IconButton(
                onClick = { jumpOpen = true },
                modifier = Modifier.testTag("jumpButton"),
            ) {
                Icon(Icons.Rounded.Numbers, contentDescription = state.t("jump_page"), tint = palette.text)
            }
            Box {
                IconButton(onClick = { moreOpen = true }, modifier = Modifier.testTag("moreButton")) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = state.t("more"), tint = palette.text)
                }
                DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(state.t("view_mode")) },
                        modifier = Modifier.testTag("viewMode"),
                        onClick = {
                            scrollMode = !scrollMode
                            Prefs.scrollMode = scrollMode
                            panX = 0f
                            panY = 0f
                            moreOpen = false
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(state.t("save_as")) },
                        onClick = { moreOpen = false; saveCopy() },
                    )
                    DropdownMenuItem(
                        text = { Text(state.t("share")) },
                        onClick = { moreOpen = false; Files.share(context, doc.current, "application/pdf") },
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${state.t("page")} ${state.page} ${state.t("of")} ${doc.pageCount}",
                color = palette.muted,
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                modifier = Modifier.weight(1f),
            )
            ModeChip(state.t("mode_view"), mode == Mode.VIEW) { mode = Mode.VIEW }
            ModeChip(state.t("mode_text"), mode == Mode.TEXT) { mode = Mode.TEXT }
            ModeChip(state.t("mode_region"), mode == Mode.REGION) { mode = Mode.REGION }
            ModeChip(state.t("mode_draw"), mode == Mode.DRAW) { mode = Mode.DRAW }
            ModeChip(state.t("mode_note"), mode == Mode.NOTE) { mode = Mode.NOTE }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (rendering) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = Space.sm).size(18.dp).testTag("rendering"),
                    strokeWidth = 2.dp,
                    color = palette.accent,
                )
            }
            renderError?.let { problem ->
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(Space.lg).testTag("renderError"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(problem, color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(Space.sm))
                    PrimaryButton(state.t("retry"), modifier = Modifier.testTag("renderRetry")) {
                        retryTick += 1
                    }
                }
            }
            if (scrollMode) {
                ContinuousPages(
                    state = state,
                    doc = doc,
                    zoom = zoom,
                    panX = panX,
                    fitPage = fitPage,
                    initialOffset = state.pendingOffset,
                    onZoom = { zoom = it },
                    onPan = { panX = it },
                    onPosition = { page, offset -> state.rememberPosition(page, offset, zoom, true, thumbPath) },
                )
            } else {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize().clipToBounds().testTag("pageArea"),
            ) {
                val density = LocalDensity.current
                val viewportW = constraints.maxWidth.toFloat()
                val viewportH = constraints.maxHeight.toFloat()
                val bmp = bitmap
                val aspect = if (bmp != null && bmp.width > 0) bmp.height.toFloat() / bmp.width else 1.4f
                // 100% is the chosen fit: the page width, or the whole page inside the window.
                val baseW = if (fitPage) minOf(viewportW, viewportH / aspect) else viewportW
                val baseH = baseW * aspect

                fun clampFor(x: Float, y: Float, z: Float): Offset {
                    val mx = ((baseW * z - viewportW) / 2f).coerceAtLeast(0f)
                    val my = ((baseH * z - viewportH) / 2f).coerceAtLeast(0f)
                    return Offset(x.coerceIn(-mx, mx), y.coerceIn(-my, my))
                }

                // Zoom keeping the point under the fingers where it is.
                fun zoomAt(target: Float, localX: Float, localY: Float) {
                    val z = target.coerceIn(1f, 8f)
                    val cx = localX - baseW / 2f
                    val cy = localY - baseH / 2f
                    val next = clampFor(panX + cx * (zoom - z), panY + cy * (zoom - z), z)
                    zoom = z
                    panX = next.x
                    panY = next.y
                }

                LaunchedEffect(zoom, fitPage, viewportW, viewportH) {
                    val next = clampFor(panX, panY, zoom)
                    panX = next.x
                    panY = next.y
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(with(density) { baseW.toDp() }, with(density) { baseH.toDp() })
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = panX
                            translationY = panY
                        }
                        .background(Color.White)
                        .pointerInput(mode, doc.revision, state.page, fitPage, viewportW, viewportH) {
                            if (mode == Mode.REGION || mode == Mode.DRAW) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        if (mode == Mode.REGION) {
                                            selection = androidx.compose.ui.geometry.Rect(start.x / size.width, start.y / size.height, start.x / size.width, start.y / size.height)
                                        } else {
                                            strokes = strokes + listOf(listOf(start))
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        val p = change.position
                                        if (mode == Mode.REGION) {
                                            val s = selection
                                            if (s != null) {
                                                selection = androidx.compose.ui.geometry.Rect(
                                                    minOf(s.left, p.x / size.width),
                                                    minOf(s.top, p.y / size.height),
                                                    maxOf(s.right, p.x / size.width),
                                                    maxOf(s.bottom, p.y / size.height),
                                                )
                                            }
                                        } else {
                                            strokes = strokes.dropLast(1) + listOf(strokes.last() + p)
                                        }
                                    },
                                    onDragEnd = {
                                        if (mode == Mode.REGION) {
                                            if (selection != null) regionDialog = true
                                        } else {
                                            val done = strokes
                                            if (done.isNotEmpty()) {
                                                state.run {
                                                    doc.edit("ink") { from, to ->
                                                        val norm = done.map { stroke ->
                                                            stroke.map { p -> (p.x / size.width) to (p.y / size.height) }
                                                        }
                                                        Engine.ink(from, state.page, norm, 2.2f, Triple(0.85f, 0.15f, 0.2f), to)
                                                    }
                                                }
                                            }
                                            strokes = emptyList()
                                        }
                                    },
                                )
                            } else {
                                detectTapGestures(
                                    onDoubleTap = { pos ->
                                        if (mode == Mode.VIEW) {
                                            if (zoom > 1.02f) {
                                                fitPage = false
                                                zoom = 1f
                                                panX = 0f
                                                panY = 0f
                                            } else {
                                                zoomAt(2.5f, pos.x, pos.y)
                                            }
                                        }
                                    },
                                    onTap = { pos ->
                                        val nx = pos.x / size.width
                                        val ny = pos.y / size.height
                                        when (mode) {
                                            Mode.NOTE -> notePoint = Offset(nx, ny)
                                            Mode.ADD_TEXT -> textPoint = Offset(nx, ny)
                                            Mode.TEXT -> {
                                                val el = elements
                                                val block = el?.texts?.firstOrNull {
                                                    nx >= it.x && nx <= it.x + it.width && ny >= it.y && ny <= it.y + it.height
                                                }
                                                if (block != null) {
                                                    editTextBlock = block
                                                } else {
                                                    val image = el?.images?.firstOrNull {
                                                        nx >= it.x && nx <= it.x + it.width && ny >= it.y && ny <= it.y + it.height
                                                    }
                                                    if (image != null) editImageBlock = image
                                                }
                                            }
                                            else -> Unit
                                        }
                                    },
                                )
                            }
                        }
                        .pointerInput(mode, doc.revision, state.page, fitPage, viewportW, viewportH) {
                            if (mode != Mode.REGION && mode != Mode.DRAW) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    var multi = false
                                    var travelled = 0f
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.changes.none { it.pressed }) break
                                        if (event.changes.size > 1) multi = true
                                        val zc = event.calculateZoom()
                                        val pc = event.calculatePan()
                                        if (multi || zc != 1f) {
                                            if (zc != 1f) {
                                                val c = event.calculateCentroid(useCurrent = true)
                                                val z = (zoom * zc).coerceIn(1f, 8f)
                                                val ax = if (c == Offset.Unspecified) baseW / 2f else c.x
                                                val ay = if (c == Offset.Unspecified) baseH / 2f else c.y
                                                val cx = ax - baseW / 2f
                                                val cy = ay - baseH / 2f
                                                val next = clampFor(panX + cx * (zoom - z) + pc.x, panY + cy * (zoom - z) + pc.y, z)
                                                zoom = z
                                                panX = next.x
                                                panY = next.y
                                            } else if (zoom > 1.02f) {
                                                val next = clampFor(panX + pc.x, panY + pc.y, zoom)
                                                panX = next.x
                                                panY = next.y
                                            }
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        } else {
                                            travelled += pc.x
                                            if (zoom > 1.02f) {
                                                val next = clampFor(panX + pc.x, panY + pc.y, zoom)
                                                panX = next.x
                                                panY = next.y
                                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                            }
                                        }
                                    }
                                    // Turning pages by swipe only when the page is not zoomed in;
                                    // zoomed in, a drag moves the page.
                                    if (!multi && zoom <= 1.02f && mode == Mode.VIEW) {
                                        if (travelled < -90f && state.page < doc.pageCount) state.page += 1
                                        if (travelled > 90f && state.page > 1) state.page -= 1
                                    }
                                }
                            }
                        },
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize().testTag("pageImage"),
                        )
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        selection?.let { r ->
                            drawRect(
                                color = Color(0x33E5484D),
                                topLeft = Offset(r.left * size.width, r.top * size.height),
                                size = Size((r.right - r.left) * size.width, (r.bottom - r.top) * size.height),
                            )
                            drawRect(
                                color = Color(0xFFE5484D),
                                topLeft = Offset(r.left * size.width, r.top * size.height),
                                size = Size((r.right - r.left) * size.width, (r.bottom - r.top) * size.height),
                                style = Stroke(width = 2f),
                            )
                        }
                        strokes.forEach { stroke ->
                            for (i in 1 until stroke.size) {
                                drawLine(
                                    color = Color(0xFFD93A3F),
                                    start = stroke[i - 1],
                                    end = stroke[i],
                                    strokeWidth = 4f,
                                )
                            }
                        }
                    }
                }
            }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().background(palette.surface).padding(horizontal = Space.xs, vertical = Space.xxs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = { if (state.page > 1) state.page -= 1 },
                    enabled = state.page > 1,
                    modifier = Modifier.size(40.dp).testTag("prevPage"),
                ) {
                    Text(
                        if (rtl) "›" else "‹",
                        color = if (state.page > 1) palette.text else palette.muted.copy(alpha = 0.4f),
                        style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
                    )
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .testTag("pageCounter")
                            .clip(RoundedCornerShape(20.dp))
                            .background(palette.card)
                            .clickable { jumpOpen = true }
                            .padding(horizontal = Space.md, vertical = Space.xs),
                    ) {
                        Text(
                            text = "${state.t("page")} ${state.page} ${state.t("of")} ${doc.pageCount}",
                            color = palette.text,
                            maxLines = 1,
                            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                IconButton(
                    onClick = { if (state.page < doc.pageCount) state.page += 1 },
                    enabled = state.page < doc.pageCount,
                    modifier = Modifier.size(40.dp).testTag("nextPage"),
                ) {
                    Text(
                        if (rtl) "‹" else "›",
                        color = if (state.page < doc.pageCount) palette.text else palette.muted.copy(alpha = 0.4f),
                        style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = {
                        val z = (zoom / 1.25f).coerceIn(1f, 8f)
                        val k = z / zoom
                        zoom = z
                        panX *= k
                        panY *= k
                    },
                    enabled = zoom > 1.001f,
                    modifier = Modifier.size(40.dp).testTag("zoomOut"),
                ) {
                    Text("−", color = if (zoom > 1.001f) palette.text else palette.muted.copy(alpha = 0.4f))
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .testTag("zoomLevel")
                            .clip(RoundedCornerShape(20.dp))
                            .background(palette.card)
                            .clickable { zoomMenu = true }
                            .padding(horizontal = Space.md, vertical = Space.xs),
                    ) {
                        Text(
                            text = "${(zoom * 100).roundToInt()}%",
                            color = palette.text,
                            maxLines = 1,
                            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                        )
                    }
                    DropdownMenu(expanded = zoomMenu, onDismissRequest = { zoomMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(state.t("fit_width")) },
                            onClick = {
                                fitPage = false
                                zoom = 1f
                                panX = 0f
                                panY = 0f
                                zoomMenu = false
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(state.t("fit_page")) },
                            onClick = {
                                fitPage = true
                                zoom = 1f
                                panX = 0f
                                panY = 0f
                                zoomMenu = false
                            },
                        )
                    }
                }
                IconButton(
                    onClick = {
                        val z = (zoom * 1.25f).coerceIn(1f, 8f)
                        val k = z / zoom
                        zoom = z
                        panX *= k
                        panY *= k
                    },
                    enabled = zoom < 7.99f,
                    modifier = Modifier.size(40.dp).testTag("zoomIn"),
                ) {
                    Text("+", color = if (zoom < 7.99f) palette.text else palette.muted.copy(alpha = 0.4f))
                }
                IconButton(
                    onClick = { state.screen = Screen.Organize },
                    modifier = Modifier.size(40.dp).testTag("organizeButton"),
                ) {
                    Icon(Icons.Rounded.GridView, contentDescription = state.t("organize"), tint = palette.text)
                }
            }
        }
    }

    if (jumpOpen) {
        var value by remember { mutableStateOf(state.page.toString()) }
        ToolDialog(title = state.t("jump_page"), onDismiss = { jumpOpen = false }) {
            Field("${state.t("page")} 1–${doc.pageCount}", value, { input -> value = input.filter { it.isDigit() } }, numeric = true, tag = "jumpField")
            Spacer(Modifier.height(Space.sm))
            PrimaryButton(state.t("apply"), modifier = Modifier.testTag("jumpApply")) {
                val target = value.toIntOrNull()
                if (target != null) {
                    state.page = target.coerceIn(1, doc.pageCount)
                }
                jumpOpen = false
            }
        }
    }

    if (regionDialog) {
        val action = regionAction
        ToolDialog(title = state.t("mode_region"), onDismiss = { regionDialog = false; selection = null }) {
            val options = listOf(
                Triple(RegionAction.HIGHLIGHT, state.t("highlight"), Icons.Rounded.Highlight),
                Triple(RegionAction.REDACT, state.t("redact"), Icons.Rounded.Delete),
                Triple(RegionAction.STAMP, state.t("stamp"), Icons.Rounded.Edit),
                Triple(RegionAction.IMAGE, state.t("insert_image"), Icons.Rounded.PhotoLibrary),
                Triple(RegionAction.SIGNATURE, state.t("sign"), Icons.Rounded.Draw),
            )
            options.forEach { (id, label, icon) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Space.xs)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.card)
                        .pointerInput(id) {
                            detectTapGestures {
                                when (id) {
                                    RegionAction.HIGHLIGHT -> {
                                        val r = selection
                                        if (r != null) state.run {
                                            doc.edit("highlight") { from, to ->
                                                Engine.highlight(from, state.page, r.left, r.top, r.right - r.left, r.bottom - r.top, Triple(1f, 0.9f, 0.2f), to)
                                            }
                                            state.done(state.t("tool_done"))
                                        }
                                    }
                                    RegionAction.REDACT -> {
                                        val r = selection
                                        if (r != null) state.run {
                                            doc.edit("redact") { from, to ->
                                                Engine.redact(from, state.page, r.left, r.top, r.right - r.left, r.bottom - r.top, to)
                                            }
                                            state.done(state.t("tool_done"))
                                        }
                                    }
                                    RegionAction.STAMP -> stampDialog = true
                                    RegionAction.IMAGE -> picker()
                                    RegionAction.SIGNATURE -> signatureDialog = true
                                }
                                regionDialog = false
                            }
                        }
                        .padding(Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(Space.sm))
                    Text(label, color = palette.text, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                }
            }
            if (action == RegionAction.SIGNATURE && signatureFile != null) {
                Text(state.t("place_signature"), color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
            }
        }
    }

    if (signatureDialog) {
        SignatureDialog(state) { png ->
            signatureFile = png
            signatureDialog = false
            mode = Mode.REGION
            regionAction = RegionAction.SIGNATURE
        }
    }

    if (stampDialog) {
        var label by remember { mutableStateOf("APPROVED") }
        ToolDialog(title = state.t("stamp"), onDismiss = { stampDialog = false }) {
            Field(state.t("text"), label, { label = it })
            Spacer(Modifier.height(Space.sm))
            PrimaryButton(state.t("apply")) {
                val r = selection
                if (r != null) state.run {
                    doc.edit("stamp") { from, to ->
                        Engine.stamp(from, state.page, label, r.left, r.top, r.right - r.left, r.bottom - r.top, Triple(0.1f, 0.55f, 0.25f), to)
                    }
                    state.done(state.t("tool_done"))
                }
                stampDialog = false
                selection = null
            }
        }
    }

    // Region placement for a picked image or signature.
    if (mode == Mode.REGION && (regionAction == RegionAction.SIGNATURE || regionAction == RegionAction.IMAGE) && selection != null && !regionDialog) {
        val r = selection!!
        val file = signatureFile
        ToolDialog(title = if (regionAction == RegionAction.SIGNATURE) state.t("sign") else state.t("insert_image"), onDismiss = { selection = null }) {
            Text(state.t("select_region"), color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(Space.sm))
            PrimaryButton(state.t("apply")) {
                if (file != null) state.run {
                    doc.edit("place") { from, to ->
                        if (regionAction == RegionAction.SIGNATURE) {
                            Engine.sign(from, state.page, file, r.left, r.top, r.right - r.left, r.bottom - r.top, to)
                        } else {
                            Engine.insertImage(from, state.page, file, r.left, r.top, r.right - r.left, r.bottom - r.top, to)
                        }
                    }
                    state.done(state.t("tool_done"))
                }
                selection = null
            }
        }
    }

    if (notePoint != null) {
        var comment by remember { mutableStateOf("") }
        ToolDialog(title = state.t("sticky_note"), onDismiss = { notePoint = null }) {
            Field(state.t("comment"), comment, { comment = it })
            Spacer(Modifier.height(Space.sm))
            PrimaryButton(state.t("apply"), enabled = comment.isNotBlank()) {
                val p = notePoint!!
                state.run {
                    doc.edit("note") { from, to ->
                        Engine.stickyNote(from, state.page, "ANIR", comment, p.x, p.y, to)
                    }
                    state.done(state.t("tool_done"))
                }
                notePoint = null
            }
        }
    }

    if (textPoint != null) {
        var text by remember { mutableStateOf("") }
        var size by remember { mutableStateOf(14f) }
        ToolDialog(title = state.t("add_text"), onDismiss = { textPoint = null }) {
            Field(state.t("text"), text, { text = it })
            SliderRow(state.t("font_size"), size, 8f..48f, { size = it })
            Spacer(Modifier.height(Space.sm))
            PrimaryButton(state.t("apply"), enabled = text.isNotBlank()) {
                val p = textPoint!!
                state.run {
                    doc.edit("text") { from, to ->
                        Engine.addText(from, state.page, text, p.x, p.y, size, Triple(0.1f, 0.1f, 0.12f), to)
                    }
                    state.done(state.t("tool_done"))
                }
                textPoint = null
            }
        }
    }

    editTextBlock?.let { block ->
        var text by remember(block.opIndex) { mutableStateOf(block.text) }
        var bold by remember(block.opIndex) { mutableStateOf(block.bold) }
        ToolDialog(title = state.t("edit_text"), onDismiss = { editTextBlock = null }) {
            Field(state.t("text"), text, { text = it }, singleLine = false, minLines = 3)
            ToggleRow("Bold", bold) { bold = it }
            Spacer(Modifier.height(Space.sm))
            PrimaryButton(state.t("apply")) {
                state.run {
                    doc.edit("edit_text") { from, to ->
                        Engine.editText(from, state.page, block.opIndex, text, null, null, null, null, bold, to)
                    }
                    state.done(state.t("tool_done"))
                }
                editTextBlock = null
            }
        }
    }

    editImageBlock?.let { image ->
        val imagePicker = rememberImagePicker(state) { file ->
            state.run {
                doc.edit("replace_image") { from, to ->
                    Engine.replaceImage(from, state.page, image.name, file, to)
                }
                state.done(state.t("tool_done"))
            }
            editImageBlock = null
        }
        ToolDialog(title = state.t("edit_image"), onDismiss = { editImageBlock = null }) {
            Text(image.name, color = LocalPalette.current.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(Space.sm))
            PrimaryButton(state.t("insert_image")) { imagePicker() }
            Spacer(Modifier.height(Space.xs))
            GhostButton(state.t("delete"), tint = LocalPalette.current.accent) {
                state.run {
                    doc.edit("delete_image") { from, to -> Engine.deleteImage(from, state.page, image.opIndex, to) }
                    state.done(state.t("tool_done"))
                }
                editImageBlock = null
            }
        }
    }
}

@Composable
private fun ModeChip(label: String, active: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .padding(start = Space.xs)
            .clip(shape)
            .background(if (active) palette.accent.copy(alpha = 0.18f) else palette.card)
            .border(1.dp, if (active) palette.accent else palette.line, shape)
            .pointerInput(label) { detectTapGestures { onClick() } }
            .padding(horizontal = Space.sm, vertical = Space.xxs),
    ) {
        Text(
            text = label,
            color = if (active) palette.accent else palette.muted,
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Draw or type a signature; the result is a transparent PNG the engine stamps with /SMask. */
@Composable
fun SignatureDialog(state: AppState, onReady: (File) -> Unit) {
    val palette = LocalPalette.current
    var points by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
    var typed by remember { mutableStateOf("") }

    ToolDialog(title = state.t("sign"), onDismiss = { onReady(File("/dev/null")) }) {
        Text(state.t("draw_signature"), color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White)
                .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { p -> points = points + listOf(listOf(p)) },
                        onDrag = { change, _ -> points = points.dropLast(1) + listOf(points.last() + change.position) },
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                points.forEach { stroke ->
                    for (i in 1 until stroke.size) {
                        drawLine(Color(0xFF15151A), stroke[i - 1], stroke[i], strokeWidth = 3.5f)
                    }
                }
            }
        }
        Spacer(Modifier.height(Space.sm))
        Field(state.t("type_signature"), typed, { typed = it })
        Spacer(Modifier.height(Space.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            GhostButton(state.t("clear")) { points = emptyList(); typed = "" }
            PrimaryButton(state.t("apply")) {
                val dir = Files.cacheDir(state.context, "signatures")
                val file = File(dir, "signature_${System.currentTimeMillis()}.png")
                val bmp = Bitmap.createBitmap(600, 220, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                canvas.drawColor(android.graphics.Color.TRANSPARENT)
                val paint = android.graphics.Paint().apply {
                    color = android.graphics.Color.BLACK
                    strokeWidth = 6f
                    isAntiAlias = true
                    style = android.graphics.Paint.Style.STROKE
                }
                val boxW = 600f / 380f
                val boxH = 220f / 150f
                points.forEach { stroke ->
                    for (i in 1 until stroke.size) {
                        canvas.drawLine(
                            stroke[i - 1].x * boxW,
                            stroke[i - 1].y * boxH,
                            stroke[i].x * boxW,
                            stroke[i].y * boxH,
                            paint,
                        )
                    }
                }
                if (typed.isNotBlank()) {
                    val textPaint = android.graphics.Paint().apply {
                        color = android.graphics.Color.BLACK
                        textSize = 64f
                        isAntiAlias = true
                    }
                    canvas.drawText(typed, 24f, 130f, textPaint)
                }
                file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                onReady(file)
            }
        }
    }
}
