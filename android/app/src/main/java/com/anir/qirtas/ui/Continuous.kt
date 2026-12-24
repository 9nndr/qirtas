package com.anir.qirtas.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextAlign
import com.anir.qirtas.ui.Space
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.anir.qirtas.data.Files
import com.anir.qirtas.engine.Engine
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Continuous reading: every page stacked under the previous one, scrolled vertically the way a
 * normal reader works. Pages are only rendered while they are on screen, at the resolution the
 * current zoom needs.
 */
@Composable
fun ContinuousPages(
    state: AppState,
    doc: DocSession,
    zoom: Float,
    panX: Float,
    fitPage: Boolean,
    initialOffset: Int,
    onZoom: (Float) -> Unit,
    onPan: (Float) -> Unit,
    onPosition: (page: Int, offset: Int) -> Unit,
) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (state.page - 1).coerceAtLeast(0),
        initialFirstVisibleItemScrollOffset = initialOffset,
    )

    // The counter follows whichever page is on screen.
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                if (state.page != index + 1) state.page = index + 1
                onPosition(index + 1, offset)
            }
    }

    // A jump, an arrow or a switch from the paged view scrolls the list to that page.
    LaunchedEffect(state.page) {
        val target = (state.page - 1).coerceIn(0, (doc.pageCount - 1).coerceAtLeast(0))
        if (listState.firstVisibleItemIndex != target) listState.scrollToItem(target)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().clipToBounds()) {
        val viewportW = constraints.maxWidth.toFloat()
        val viewportH = constraints.maxHeight.toFloat()
        val maxPan = ((viewportW * zoom - viewportW) / 2f).coerceAtLeast(0f)
        val currentPan = panX.coerceIn(-maxPan, maxPan)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("pageList")
                .pointerInput(zoom, viewportW) {
                    // Pinch zooms the page width; one finger still scrolls the list vertically.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var multi = false
                        var dx = 0f
                        var dy = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                            if (event.changes.size > 1) {
                                multi = true
                                val zc = event.calculateZoom()
                                val pc = event.calculatePan()
                                if (zc != 1f) onZoom((zoom * zc).coerceIn(1f, 8f))
                                if (pc.x != 0f) onPan(currentPan + pc.x)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (zoom > 1.02f) {
                                val pc = event.calculatePan()
                                dx += pc.x
                                dy += pc.y
                                // Only take the gesture when it is clearly sideways, so the list
                                // keeps its own vertical scrolling.
                                if (abs(dx) > abs(dy) && abs(dx) > 8f) {
                                    onPan(currentPan + pc.x)
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        }
                        if (!multi) {
                            dx = 0f
                            dy = 0f
                        }
                    }
                },
        ) {
            items(doc.pageCount) { index ->
                val page = index + 1
                val scale = (1.5f * zoom).coerceIn(1.5f, 3f)
                var bmp by remember(page, doc.revision) { mutableStateOf<Bitmap?>(null) }
                var failed by remember(page, doc.revision) { mutableStateOf(false) }
                var attempt by remember(page, doc.revision) { mutableStateOf(0) }
                LaunchedEffect(page, doc.revision, scale, attempt) {
                    if (bmp == null) delay(120)
                    // A render that never comes back used to leave this page blank for ever, with
                    // nothing on screen to say so and no way to try again.
                    val frame = withTimeoutOrNull(25_000) {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val out = Files.renderTarget(
                                    context,
                                    "render",
                                    "scroll_${page}_${doc.revision}_${scale}.png",
                                    keep = 12,
                                )
                                Engine.render(doc.current, page, scale, out)
                                BitmapFactory.decodeFile(out.absolutePath)
                            }.getOrNull()
                        }
                    }
                    failed = frame == null
                    if (frame != null) bmp = frame
                }
                val aspect = bmp?.let { if (it.width > 0) it.height.toFloat() / it.width else 1.414f } ?: 1.414f
                val pageWidth = (if (fitPage) minOf(viewportW, viewportH / aspect) else viewportW) * zoom
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(with(density) { pageWidth.toDp() })
                            .aspectRatio(1f / aspect)
                            .offset { IntOffset(currentPan.roundToInt(), 0) }
                            .background(Color.White)
                            .testTag("page_$page"),
                    ) {
                        bmp?.let {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (failed && bmp == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("pageError_$page")
                                    .pointerInput(page, attempt) {
                                        detectTapGestures { attempt += 1 }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = state.t("render_failed"),
                                    color = palette.muted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(Space.md),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
