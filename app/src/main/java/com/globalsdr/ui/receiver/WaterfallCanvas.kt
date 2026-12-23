/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import com.globalsdr.data.protocol.WaterfallPalette
import com.globalsdr.domain.model.DemodMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun WaterfallCanvas(
    viewModel: ReceiverViewModel,
    centerHz: Long,
    spanHz: Long,
    onTune: (Long) -> Unit,
    onPan: (Long) -> Unit,
    onZoom: (Float, Long) -> Unit,
    onCenterStrongest: () -> Unit,
    onPanEnd: () -> Unit,
    onMarkerTune: (Long) -> Unit = {},
    onMarkerTuneEnd: () -> Unit = {},
    fineTuning: Boolean,
    frequencyHz: Long,
    filterBandwidthHz: Int = 0,
    onBandwidthChange: (Int) -> Unit = {},
    onBandwidthEnd: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableIntStateOf(0) }
    val currentCenterHz by rememberUpdatedState(centerHz)
    val currentSpanHz by rememberUpdatedState(spanHz)
    val currentWidthPx by rememberUpdatedState(widthPx)
    val currentFrequencyHz by rememberUpdatedState(frequencyHz)
    val currentBandwidthHz by rememberUpdatedState(filterBandwidthHz)
    val rows = viewModel.waterfallRows
    val binsAreDb = viewModel.waterfallBinsAreDb
    val renderer = remember { WaterfallRenderer() }
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    var lastReset by remember { mutableIntStateOf(-1) }
    val density = LocalDensity.current
    val markerHitPx = with(density) { MARKER_HIT_DP.dp.toPx() }
    val bandwidthHitPx = with(density) { BANDWIDTH_HIT_DP.dp.toPx() }

    // Incremental: the renderer keeps one bitmap and shifts it in place, so a
    // new frame costs about one row instead of rebuilding the whole 200-row
    // buffer (the old full rebuild plus 3x3 median measured ~36ms/frame here).
    LaunchedEffect(viewModel.waterfallVersion, viewModel.waterfallReset, binsAreDb, viewModel.displayOffsetDb) {
        if (viewModel.waterfallReset != lastReset) {
            lastReset = viewModel.waterfallReset
            renderer.reset()
            image = renderer.image
            return@LaunchedEffect
        }
        val snapshot = rows.toList()
        val changed = withContext(Dispatchers.Default) {
            renderer.render(snapshot, binsAreDb, viewModel.displayOffsetDb, viewModel.waterfallVersion)
        }
        if (changed) image = renderer.image
    }

    Box(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.weight(1f)) {
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .onSizeChanged { widthPx = it.width }
                        .pointerInput(Unit) {
                            val widthPx = size.width
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (dragBandwidthIfHit(
                                        down.id,
                                        down.position.x,
                                        widthPx,
                                        currentCenterHz,
                                        currentSpanHz,
                                        currentFrequencyHz,
                                        currentBandwidthHz,
                                        bandwidthHitPx,
                                        markerHitPx,
                                        onBandwidthChange,
                                        onBandwidthEnd,
                                    )
                                ) {
                                    return@awaitEachGesture
                                }
                                if (dragMarkerIfHit(down.id, down.position.x, widthPx, markerHitPx, currentCenterHz, currentSpanHz, currentFrequencyHz, onMarkerTune, onMarkerTuneEnd)) {
                                    return@awaitEachGesture
                                }
                                var startX = down.position.x
                                var startY = down.position.y
                                // Anchor the pan on the frequency under the finger,
                                // not on the display centre: the receiver centre is
                                // fixed on OpenWebRX, and this keeps the marker from
                                // jumping when a background drag starts.
                                var startCenter = SpectrumMapping.freqAt(
                                    currentCenterHz,
                                    currentSpanHz,
                                    currentWidthPx,
                                    startX,
                                )
                                var startSpan = currentSpanHz
                                var startWidth = currentWidthPx
                                var startFine = fineTuning
                                var dragging = false
                                var horizontal = false
                                var pinch = false
                                var pinchLastDistance = 0f
                                var pinchAnchorHz = 0L
                                var lastTapTime = 0L
                                var lastTapX = 0f
                                var lastTapY = 0f
                                var finished = false
                                while (!finished) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) {
                                        if (!dragging &&
                                            hypot(down.position.x - startX, down.position.y - startY) <= 8f
                                        ) {
                                            val now = System.currentTimeMillis()
                                            if (now - lastTapTime < 300L &&
                                                abs(down.position.x - lastTapX) < 20f &&
                                                abs(down.position.y - lastTapY) < 20f
                                            ) {
                                                onCenterStrongest()
                                            } else {
                                                lastTapTime = now
                                                lastTapX = down.position.x
                                                lastTapY = down.position.y
                                                // Single tap tunes to the frequency under
                                                // the pointer. Left edge = lowest,
                                                // right edge = highest (spectrum/ruler).
                                                onTune(
                                                    SpectrumMapping.freqAt(
                                                        currentCenterHz,
                                                        currentSpanHz,
                                                        currentWidthPx,
                                                        down.position.x,
                                                    ),
                                                )
                                            }
                                        }
                                        finished = true
                                        break
                                    }
                                    if (pressed.size >= 2) {
                                        val positions = pressed.map { it.position }
                                        val distance = hypot(
                                            positions[0].x - positions[1].x,
                                            positions[0].y - positions[1].y,
                                        )
                                        val centroidX = (positions[0].x + positions[1].x) / 2f
                                        if (!pinch) {
                                            pinch = true
                                            // Keep the frequency under the initial
                                            // centroid fixed while zooming.
                                            pinchAnchorHz = SpectrumMapping.freqAt(
                                                currentCenterHz,
                                                currentSpanHz,
                                                currentWidthPx,
                                                centroidX,
                                            )
                                            pinchLastDistance = distance
                                        } else if (pinchLastDistance > 0f) {
                                            // Incremental factor relative to the previous
                                            // pointer event. Applying the total distance
                                            // ratio each time would compound the zoom.
                                            val zoom = distance / pinchLastDistance
                                            if (zoom != 1f) onZoom(zoom, pinchAnchorHz)
                                            pinchLastDistance = distance
                                        }
                                        event.changes.forEach { it.consume() }
                                    } else {
                                        val change = pressed.first()
                                        // Transitioning from a two-finger pinch to a single
                                        // finger: re-anchor the drag to the current span/width
                                        // so the first post-pinch move is continuous.
                                        if (pinch) {
                                            startCenter = currentCenterHz
                                            startSpan = currentSpanHz
                                            startWidth = currentWidthPx
                                            startFine = fineTuning
                                            startX = change.position.x
                                            startY = change.position.y
                                            dragging = false
                                            horizontal = false
                                            pinch = false
                                        }
                                        val dx = change.position.x - startX
                                        val dy = change.position.y - startY
                                        if (!dragging && hypot(dx, dy) > 8f) {
                                            dragging = true
                                            horizontal = abs(dx) > abs(dy)
                                            if (horizontal) change.consume()
                                        }
                                        if (dragging && horizontal) {
                                            change.consume()
                                            val newCenter = DragMapping.newCenter(
                                                startCenter,
                                                startSpan,
                                                startWidth,
                                                startX,
                                                change.position.x,
                                                startFine,
                                            )
                                            onPan(newCenter)
                                        }
                                        // Vertical movement is left unconsumed so a parent
                                        // scroll can take it; no tuning on vertical drags.
                                    }
                                }
                                onPanEnd()
                            }
                        },
                ) {
                    val w = size.width
                    val h = size.height
                    drawRect(Color.Black)
                    image?.let { drawImage(image = it, dstSize = IntSize(w.roundToInt(), h.roundToInt())) }
                    drawFilterOverlay(centerHz, spanHz, frequencyHz, filterBandwidthHz)
                    drawLine(Color(0x66FFFFFF), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1f)
                }

            }

        }

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .background(Color(0x99000000)),
        ) {
            Text(String.format(Locale.US, "%.6f MHz", frequencyHz / 1_000_000.0), color = Color.White, fontSize = 12.sp)
        }
    }
}

internal class WaterfallRenderer(
    private val width: Int = 512,
    private val height: Int = 200,
) {
    private val indices = ByteArray(width * height)
    private val pixels = IntArray(width * height)
    private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val colors = IntArray(256)
    private val red = IntArray(9)
    private val green = IntArray(9)
    private val blue = IntArray(9)
    private val scratchRow = IntArray(width)
    private var initialized = false
    private var validRows = 0
    private var lastFrames = -1
    private var lastBinsAreDb = true
    private var lastOffset = Float.NaN

    val image: ImageBitmap get() = bitmap.asImageBitmap()

    fun reset() {
        java.util.Arrays.fill(indices, 0)
        java.util.Arrays.fill(pixels, 0)
        validRows = 0
        lastFrames = -1
        initialized = true
    }

    /**
     * Adds the newest rows to the rolling buffer in place. Only the rows that
     * changed are written and filtered; the rest is shifted with one
     * arraycopy, so per-frame work stays ~1ms instead of a full rebuild.
     *
     * @param frames monotonic frame counter (one per incoming waterfall row)
     * @return true when the bitmap content changed
     */
    fun render(
        rows: List<ByteArray>,
        binsAreDb: Boolean,
        offsetDb: Float,
        frames: Int,
    ): Boolean {
        if (!initialized) reset()
        val paletteChanged = binsAreDb != lastBinsAreDb || offsetDb != lastOffset
        if (paletteChanged) {
            for (i in 0..255) colors[i] = colorFor(i, binsAreDb, offsetDb)
            lastBinsAreDb = binsAreDb
            lastOffset = offsetDb
            for (i in pixels.indices) pixels[i] = colors[indices[i].toInt() and 0xff]
        }

        val delta = (frames - lastFrames).coerceIn(0, height).coerceAtMost(rows.size)
        lastFrames = frames
        if (delta == 0 && !paletteChanged) return false

        val previous = validRows
        val dropped = if (previous == height && rows.size >= height && delta > 0) delta else 0
        if (delta > 0) {
            if (delta < height) {
                val count = (height - delta) * width
                System.arraycopy(pixels, 0, pixels, delta * width, count)
                System.arraycopy(indices, 0, indices, delta * width, count)
            }
            if (dropped > 0) {
                val from = (height - dropped) * width
                for (i in from until pixels.size) {
                    pixels[i] = 0
                    indices[i] = 0
                }
            }
            for (i in 0 until delta) {
                val row = rows[i]
                if (row.isEmpty()) continue
                val rowSize = row.size
                val out = i * width
                for (x in 0 until width) {
                    val bin = row[(x * rowSize / width).coerceIn(0, rowSize - 1)].toInt() and 0xff
                    indices[out + x] = bin.toByte()
                    pixels[out + x] = colors[bin]
                }
            }
            validRows = if (dropped > 0) height else minOf(height, previous + delta)
            val filterFrom = if (previous == 0) 0 else (delta - 1).coerceAtLeast(0)
            val filterTo = if (previous == 0) minOf(height, delta) else minOf(height, delta + 1)
            if (filterTo > filterFrom) medianFilter(filterFrom, filterTo)
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return true
    }

    private fun medianFilter(y0: Int, y1: Int) {
        for (y in y0 until y1) {
            val row = y * width
            val up = (y - 1).coerceAtLeast(0) * width
            val down = (y + 1).coerceAtMost(height - 1) * width
            for (x in 0 until width) {
                val xl = if (x == 0) 0 else x - 1
                val xr = if (x == width - 1) width - 1 else x + 1
                var k = 0
                for (dy in -1..1) {
                    val base = if (dy < 0) up else if (dy > 0) down else row
                    val c = pixels[base + xl]
                    red[k] = (c ushr 16) and 0xFF
                    green[k] = (c ushr 8) and 0xFF
                    blue[k] = c and 0xFF
                    k++
                    val c2 = pixels[base + x]
                    red[k] = (c2 ushr 16) and 0xFF
                    green[k] = (c2 ushr 8) and 0xFF
                    blue[k] = c2 and 0xFF
                    k++
                    val c3 = pixels[base + xr]
                    red[k] = (c3 ushr 16) and 0xFF
                    green[k] = (c3 ushr 8) and 0xFF
                    blue[k] = c3 and 0xFF
                    k++
                }
                val r = median9(red)
                val g = median9(green)
                val b = median9(blue)
                scratchRow[x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            System.arraycopy(scratchRow, 0, pixels, row, width)
        }
    }

    private fun median9(v: IntArray): Int {
        for (i in 1 until 9) {
            val k = v[i]
            var j = i - 1
            while (j >= 0 && v[j] > k) {
                v[j + 1] = v[j]
                j--
            }
            v[j + 1] = k
        }
        return v[4]
    }

    private fun colorFor(bin: Int, binsAreDb: Boolean, offsetDb: Float): Int {
        val v = bin and 0xff
        return if (binsAreDb) WaterfallPalette.colorForDb(WaterfallPalette.byteToDb(v) + offsetDb)
        else WaterfallPalette.colorForMagnitude(v)
    }
}

@Composable
fun WaterfallLegend(
    viewModel: ReceiverViewModel,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.fillMaxSize()) {
        val binsAreDb = viewModel.waterfallBinsAreDb
        val offsetDb = viewModel.displayOffsetDb
        val w = size.width
        val h = size.height
        val steps = 32
        for (i in 0 until steps) {
            val v = i * 255 / (steps - 1)
            val color = if (binsAreDb) {
                // -60..-10 dB: shows the -50/-40/-30/-20 stops and their neighbours.
                val db = -60f + (v / 255f) * 50f + offsetDb
                Color(WaterfallPalette.colorForDb(db))
            } else {
                Color(WaterfallPalette.colorForMagnitude(v))
            }
            drawRect(
                color = color,
                topLeft = Offset(w * i / steps, 0f),
                size = Size(w / steps + 1f, h),
            )
        }
    }
}


