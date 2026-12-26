/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
    fullBandStartHz: Long = 0,
    fullBandSpanHz: Long = 0,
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
    markers: List<FrequencyMarker> = emptyList(),
    mode: DemodMode? = null,
    waterfallMinDb: Float = -120f,
    waterfallMaxDb: Float = -20f,
    onProbeFrequency: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableIntStateOf(0) }
    var heightPx by remember { mutableIntStateOf(0) }
    val currentCenterHz by rememberUpdatedState(centerHz)
    val currentSpanHz by rememberUpdatedState(spanHz)
    val currentWidthPx by rememberUpdatedState(widthPx)
    val currentFrequencyHz by rememberUpdatedState(frequencyHz)
    val currentBandwidthHz by rememberUpdatedState(filterBandwidthHz)
    var probeHz by remember { mutableLongStateOf(0L) }
    var probeVisible by remember { mutableStateOf(false) }
    var probeX by remember { mutableFloatStateOf(0f) }
    var probeY by remember { mutableFloatStateOf(0f) }
    val rows = viewModel.waterfallRows
    val binsAreDb = viewModel.waterfallBinsAreDb
    val renderer = remember { WaterfallRenderer() }
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    var lastReset by remember { mutableIntStateOf(-1) }
    val density = LocalDensity.current
    val markerHitPx = with(density) { MARKER_HIT_DP.dp.toPx() }
    val bandwidthHitPx = with(density) { BANDWIDTH_HIT_DP.dp.toPx() }
    val markerMeasurer = rememberTextMeasurer()
    val markerStyle = remember {
        TextStyle(fontSize = 7.sp, fontWeight = FontWeight.Medium, color = Color.White)
    }
    val markerLabelMaxWidthPx = with(density) { 96.dp.toPx().toInt() }
    val markerLabelHeightPx = with(density) { 10.dp.toPx() }
    val markerLabelRowGapPx = with(density) { 1.dp.toPx() }
    val markerLabelBottomPadPx = with(density) { 2.dp.toPx() }

    // Incremental: the renderer keeps one bitmap and shifts it in place, so a
    // new frame costs about one row instead of rebuilding the whole 200-row
    // buffer (the old full rebuild plus 3x3 median measured ~36ms/frame here).
    LaunchedEffect(
        viewModel.waterfallVersion, viewModel.waterfallReset, binsAreDb, viewModel.displayOffsetDb,
        viewModel.waterfallContrast, viewModel.waterfallFullStartHz, viewModel.waterfallFullSpanHz, centerHz, spanHz, widthPx, heightPx,
    ) {
        if (viewModel.waterfallReset != lastReset) {
            lastReset = viewModel.waterfallReset
            renderer.reset()
            image = renderer.image
            return@LaunchedEffect
        }
        val snapshot = rows.toList()
        val changed = withContext(Dispatchers.Default) {
            renderer.render(
                snapshot, binsAreDb, viewModel.displayOffsetDb, viewModel.waterfallContrast,
                viewModel.waterfallMinDb, viewModel.waterfallMaxDb,
                viewModel.waterfallVersion,
                fullBandStartHz, fullBandSpanHz, centerHz, spanHz, widthPx, heightPx,
            )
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
                        .onSizeChanged { size ->
                        widthPx = size.width
                        heightPx = size.height
                        android.util.Log.d(
                            "WaterfallSize",
                            "canvas=${size.width}x${size.height}px density=${density.density} " +
                                "height_mm=${(size.height / (6.299f * density.density)).toInt()}",
                        )
                    }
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
                                                val tappedHz = SpectrumMapping.freqAt(
                                                    currentCenterHz,
                                                    currentSpanHz,
                                                    currentWidthPx,
                                                    down.position.x,
                                                )
                                                onTune(tappedHz)
                                                probeHz = tappedHz
                                                probeX = down.position.x
                                                probeY = down.position.y
                                                probeVisible = true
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
                                            // Keep the tuned marker fixed while zooming; fall back to the
                                            // centroid when the marker is outside the view.
                                            pinchAnchorHz = if (currentFrequencyHz in
                                                (currentCenterHz - currentSpanHz / 2)..(currentCenterHz + currentSpanHz / 2)
                                            ) {
                                                currentFrequencyHz
                                            } else {
                                                SpectrumMapping.freqAt(
                                                    currentCenterHz,
                                                    currentSpanHz,
                                                    currentWidthPx,
                                                    centroidX,
                                                )
                                            }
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
                                            probeHz = newCenter
                                            probeX = change.position.x
                                            probeY = change.position.y
                                            probeVisible = true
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
                    clipRect(0f, 0f, w, h) {
                        drawRect(Color.Black)
                        image?.let { drawImage(image = it, dstSize = IntSize(w.roundToInt(), h.roundToInt())) }
                        drawFilterOverlay(centerHz, spanHz, frequencyHz, filterBandwidthHz)
                        drawLine(Color(0x66FFFFFF), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1f)
                        drawFavoriteMarkers(
                            markers = markers,
                            centerHz = centerHz,
                            spanHz = spanHz,
                            widthPx = w.roundToInt(),
                            heightPx = h.roundToInt(),
                            activeHz = frequencyHz,
                            activeMode = mode,
                            measurer = markerMeasurer,
                            style = markerStyle,
                            maxLabelWidthPx = markerLabelMaxWidthPx,
                            labelHeightPx = markerLabelHeightPx,
                            rowGapPx = markerLabelRowGapPx,
                            bottomPadPx = markerLabelBottomPadPx,
                        )
                    }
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
        if (probeVisible && probeHz > 0L) {
            Text(
                text = String.format(Locale.US, "%.6f MHz", probeHz / 1_000_000.0),
                modifier = Modifier
                    .offset { IntOffset(probeX.roundToInt(), probeY.roundToInt()) }
                    .background(Color(0xCC000000))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                color = Color.White,
                fontSize = 11.sp,
            )
        }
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


