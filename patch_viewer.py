import io, re

p = '/workspace/qirtas/android/app/src/main/java/com/anir/qirtas/ui/Studio.kt'
s = io.open(p, encoding='utf-8').read()

# ---------------- imports ----------------
anchor = 'import androidx.compose.foundation.gestures.detectTapGestures\n'
add_imports = (
    'import androidx.compose.foundation.gestures.awaitEachGesture\n'
    'import androidx.compose.foundation.gestures.awaitFirstDown\n'
    'import androidx.compose.foundation.gestures.calculateCentroid\n'
    'import androidx.compose.foundation.gestures.calculatePan\n'
    'import androidx.compose.foundation.gestures.calculateZoom\n'
)
assert anchor in s
s = s.replace(anchor, anchor + add_imports, 1)

more = 'import androidx.compose.ui.text.style.TextOverflow\n'
assert more in s
s = s.replace(more, more + (
    'import androidx.compose.ui.draw.clipToBounds\n'
    'import androidx.compose.ui.graphics.graphicsLayer\n'
    'import androidx.compose.ui.input.pointer.positionChanged\n'
    'import androidx.compose.ui.platform.LocalDensity\n'
), 1)

rt = 'import androidx.compose.runtime.remember\n'
assert rt in s
s = s.replace(rt, rt + 'import androidx.compose.runtime.saveable.rememberSaveable\n', 1)

ms = 'import androidx.compose.material3.Icon\n'
if ms in s:
    s = s.replace(ms, 'import androidx.compose.material3.DropdownMenu\nimport androidx.compose.material3.DropdownMenuItem\n' + ms, 1)

rnd = 'import java.io.File\n'
assert rnd in s
s = s.replace(rnd, rnd + 'import kotlin.math.roundToInt\n', 1)

# ---------------- state ----------------
old_state = '''    var zoom by remember { mutableStateOf(1f) }
    var rendering by remember { mutableStateOf(true) }
    var jumpOpen by remember { mutableStateOf(false) }
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
'''
new_state = '''    var zoom by rememberSaveable { mutableStateOf(1f) }
    var panX by rememberSaveable { mutableStateOf(0f) }
    var panY by rememberSaveable { mutableStateOf(0f) }
    var fitPage by rememberSaveable { mutableStateOf(false) }
    var zoomMenu by remember { mutableStateOf(false) }
    var rendering by remember { mutableStateOf(true) }
    var renderScale by remember { mutableStateOf(2f) }
    var jumpOpen by remember { mutableStateOf(false) }
'''
assert old_state in s
s = s.replace(old_state, new_state, 1)

# ---------------- render effect ----------------
old_render = '''    LaunchedEffect(doc.revision, state.page) {
        rendering = true
        val page = state.page
        val frame = withContext(Dispatchers.IO) {
            runCatching {
                val out = File(Files.cacheDir(context, "render"), "page_${page}_${doc.revision}.png")
                Engine.render(doc.current, page, 2.0f, out)
                BitmapFactory.decodeFile(out.absolutePath)
            }.getOrNull()
        }
        if (frame != null) bitmap = frame
        rendering = false
        elements = null
    }
'''
new_render = '''    // Render at the resolution the current zoom needs, so a zoomed page stays sharp instead of
    // showing an upscaled bitmap. Zooming out never re-renders, and a short delay keeps a pinch smooth.
    val wantedScale = (2f * zoom).coerceIn(2f, 4f)
    LaunchedEffect(doc.revision, state.page, wantedScale) {
        if (wantedScale > renderScale) kotlinx.coroutines.delay(200)
        rendering = true
        val page = state.page
        val scale = wantedScale
        val frame = withContext(Dispatchers.IO) {
            runCatching {
                val out = File(Files.cacheDir(context, "render"), "page_${page}_${doc.revision}_${scale}.png")
                Engine.render(doc.current, page, scale, out)
                BitmapFactory.decodeFile(out.absolutePath)
            }.getOrNull()
        }
        if (frame != null) bitmap = frame
        renderScale = scale
        rendering = false
        elements = null
    }

    // A new page starts fitted, never zoomed into the middle of the previous page.
    LaunchedEffect(state.page) {
        zoom = 1f
        panX = 0f
        panY = 0f
    }
'''
assert old_render in s
s = s.replace(old_render, new_render, 1)

# ---------------- page area ----------------
start_marker = '            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {'
end_marker = '        Row(\n            modifier = Modifier.fillMaxWidth().background(palette.surface)'
i = s.index(start_marker)
j = s.index(end_marker)

new_area = '''            BoxWithConstraints(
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
                            modifier = Modifier.fillMaxSize(),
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

'''
s = s[:i] + new_area + s[j:]

# ---------------- bottom bar ----------------
bar_start = s.index(end_marker)
bar_end = s.index('\n    if (jumpOpen) {')
new_bar = '''        Column(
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
                        "‹",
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
                        "›",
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
'''
s = s[:bar_start] + new_bar + s[bar_end:]

io.open(p, 'w', encoding='utf-8').write(s)
print('patched', len(s))
