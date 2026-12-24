/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import com.globalsdr.diagnostics.SystemDiagnostics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.globalsdr.i18n.LocalStrings
import com.globalsdr.i18n.StringKey
import kotlin.math.abs
import kotlin.math.roundToInt

private fun suppressSpikes(values: FloatArray, threshold: Float = 25f): FloatArray {
    val out = values.copyOf()
    for (i in values.indices) {
        val lo = (i - 2).coerceAtLeast(0)
        val hi = (i + 2).coerceAtMost(values.lastIndex)
        val window = values.slice(lo..hi).sorted()
        val median = window[window.size / 2]
        if (abs(values[i] - median) > threshold) out[i] = median
    }
    return out
}

internal const val MAX_REL_DB = 50f

/** 0-based relative dB: 0 at the bottom (v=0), increasing upwards. */
internal fun relativeDb(v: Int): Float {
    val ratio = ((v and 0xff) + 1) / 1f
    return (20f * kotlin.math.log10(ratio)).coerceIn(0f, MAX_REL_DB)
}

internal fun spectrumY(relDb: Float, h: Float): Float {
    return h * (1f - (relDb / MAX_REL_DB).coerceIn(0f, 1f))
}

internal fun spectrumX(i: Int, n: Int, w: Float): Float =
    w * (i + 0.5f) / n

internal val SPECTRUM_TICKS = listOf(0f, 10f, 20f, 30f, 40f, 50f)

private const val MIN_SPECTRUM_DB = -120f
private const val MAX_SPECTRUM_DB = 0f

internal val SPECTRUM_DB_TICKS = listOf(0f, -20f, -40f, -60f, -80f, -100f, -120f)

/** Signed dB value to screen Y; 0 dB is top, -120 dB is bottom. */
internal fun spectrumDbY(db: Float, h: Float): Float {
    val t = ((db - MIN_SPECTRUM_DB) / (MAX_SPECTRUM_DB - MIN_SPECTRUM_DB)).coerceIn(0f, 1f)
    return h * (1f - t)
}

/** 0-100 level axis: 100 at the top, 0 at the bottom. */
internal const val MAX_SPECTRUM_LEVEL = 100f

internal val SPECTRUM_LEVEL_TICKS: List<Float> = List(11) { it * 10f }

internal fun levelFromDb(db: Float): Float =
    MAX_SPECTRUM_LEVEL * (db - MIN_SPECTRUM_DB) / (MAX_SPECTRUM_DB - MIN_SPECTRUM_DB)

internal fun levelFromRelative(rel: Float): Float =
    MAX_SPECTRUM_LEVEL * (rel / MAX_REL_DB)

internal fun levelY(level: Float, h: Float): Float =
    h * (1f - (level / MAX_SPECTRUM_LEVEL).coerceIn(0f, 1f))

private fun levelForTick(level: Float, signed: Boolean, offset: Float): Float {
    val raw = if (signed) {
        val db = MIN_SPECTRUM_DB +
            (level / MAX_SPECTRUM_LEVEL) * (MAX_SPECTRUM_DB - MIN_SPECTRUM_DB) + offset
        levelFromDb(db)
    } else {
        val rel = (level / MAX_SPECTRUM_LEVEL) * MAX_REL_DB + offset
        levelFromRelative(rel.coerceIn(0f, MAX_REL_DB))
    }
    return raw.coerceIn(0f, MAX_SPECTRUM_LEVEL)
}

/** Small downward offset for the trace only; ticks/labels stay on the grid. */
internal const val SPECTRUM_TRACE_OFFSET_PX = 5f

internal fun spectrumTraceY(relDb: Float, h: Float): Float =
    spectrumY(relDb, h) + SPECTRUM_TRACE_OFFSET_PX

internal fun spectrumTraceDbY(db: Float, h: Float): Float =
    spectrumDbY(db, h) + SPECTRUM_TRACE_OFFSET_PX

/** Label position: one mapping, never height * mappedY. */
internal fun spectrumLabelY(db: Float, h: Float, signed: Boolean): Float =
    if (signed) spectrumDbY(db, h) else spectrumY(db, h)

private fun tracePath(n: Int, x: (Int) -> Float, y: (Int) -> Float): Path {
    val path = Path()
    if (n <= 0) return path
    path.moveTo(x(0), y(0))
    for (i in 1 until n) path.lineTo(x(i), y(i))
    return path
}

@Composable
fun SpectrumCanvas(
    viewModel: ReceiverViewModel,
    centerHz: Long,
    spanHz: Long,
    fullBandStartHz: Long = 0,
    fullBandSpanHz: Long = 0,
    frequencyHz: Long,
    filterBandwidthHz: Int = 0,
    onBandwidthChange: (Int) -> Unit = {},
    onBandwidthEnd: () -> Unit = {},
    onMarkerTune: (Long) -> Unit = {},
    onMarkerTuneEnd: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var heightPx by remember { mutableIntStateOf(0) }
    var widthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val markerHitPx = with(density) { MARKER_HIT_DP.dp.toPx() }
    val bandwidthHitPx = with(density) { BANDWIDTH_HIT_DP.dp.toPx() }
    val currentCenterHz by rememberUpdatedState(centerHz)
    val currentSpanHz by rememberUpdatedState(spanHz)
    val currentFrequencyHz by rememberUpdatedState(frequencyHz)
    val currentBandwidthHz by rememberUpdatedState(filterBandwidthHz)
    val strings = LocalStrings.current
    val leftHz = centerHz - spanHz / 2
    val signed = viewModel.spectrumFrame?.binsCentidB
    // Only read the waterfall rows when there is no signed spectrum frame;
    // otherwise waterfall frames would recompose the spectrum canvas.
    val bins = if (signed == null) viewModel.waterfallRows.firstOrNull() else null
    val ticks = SPECTRUM_LEVEL_TICKS
    val offset = viewModel.displayOffsetDb
    val frameNumber = viewModel.spectrumFrame?.frameNumber ?: 0L
    val lastDrawnFrame = remember(frameNumber) { LongArray(1) { -1L } }

    Box(modifier = modifier) {
        Canvas(
            Modifier.fillMaxSize()
                .onSizeChanged {
                    widthPx = it.width
                    heightPx = it.height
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
                        dragMarkerIfHit(down.id, down.position.x, widthPx, markerHitPx, currentCenterHz, currentSpanHz, currentFrequencyHz, onMarkerTune, onMarkerTuneEnd)
                    }
                }) {
            val w = size.width
            val h = size.height
            if (bins != null) {
                val arr = bins
                var mn = Int.MAX_VALUE
                var mx = Int.MIN_VALUE
                for (v in arr) {
                    val vi = v.toInt()
                    if (vi < mn) mn = vi
                    if (vi > mx) mx = vi
                }
                android.util.Log.d("SpectrumDraw", "fallback n=${arr.size} min=$mn max=$mx first=${arr.take(8).toList()}")
            }
            drawRect(Color(0xFF0B0E13))

            for (level in ticks) {
                val y = levelY(levelForTick(level, signed != null, offset), h)
                drawLine(Color(0x22FFFFFF), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }

            for (level in ticks) {
                val y = levelY(levelForTick(level, signed != null, offset), h)
                drawLine(Color(0xAAFFFFFF), Offset(w - 12f, y), Offset(w, y), strokeWidth = 1f)
            }

            val useFullBand = fullBandSpanHz > 0L
            when {
                signed != null && signed.size > 1 -> {
                    val n = signed.size
                    val sampled = if (useFullBand) FloatArray(w.toInt()) { x ->
                        val freq = centerHz + (((x + 0.5f) / w - 0.5f) * spanHz).toLong()
                        val idx = ((freq - fullBandStartHz) * (n - 1) / fullBandSpanHz)
                            .toInt().coerceIn(0, n - 1)
                        signed[idx].toFloat() / 100f + offset
                    } else FloatArray(n) { signed[it].toFloat() / 100f + offset }
                    if (frameNumber != 0L && lastDrawnFrame[0] != frameNumber) {
                        lastDrawnFrame[0] = frameNumber
                        SystemDiagnostics.noteDrawn(
                            frameNumber,
                            sampled,
                            if (useFullBand) fullBandStartHz else centerHz - spanHz / 2,
                            if (useFullBand) fullBandSpanHz else spanHz,
                        )
                    }
                    val trace = suppressSpikes(sampled)
                    val path = if (useFullBand) {
                        tracePath(trace.size, { x: Int -> x.toFloat() }, { levelY(levelFromDb(trace[it]), h) + SPECTRUM_TRACE_OFFSET_PX })
                    } else {
                        tracePath(n, { spectrumX(it, n, w) }, { levelY(levelFromDb(trace[it]), h) + SPECTRUM_TRACE_OFFSET_PX })
                    }
                    drawPath(path, Color(0xFF8CF3FF), style = Stroke(width = 1.5f))
                }
                bins != null && bins.size > 1 -> {
                    val n = bins.size
                    val sampled = if (useFullBand) FloatArray(w.toInt()) { x ->
                        val freq = centerHz + (((x + 0.5f) / w - 0.5f) * spanHz).toLong()
                        val idx = ((freq - fullBandStartHz) * (n - 1) / fullBandSpanHz)
                            .toInt().coerceIn(0, n - 1)
                        (relativeDb(bins[idx].toInt()) + offset).coerceIn(0f, MAX_REL_DB)
                    } else FloatArray(n) { (relativeDb(bins[it].toInt()) + offset).coerceIn(0f, MAX_REL_DB) }
                    val trace = suppressSpikes(sampled)
                    val path = if (useFullBand) {
                        tracePath(trace.size, { x: Int -> x.toFloat() }, { levelY(levelFromRelative(trace[it]), h) + SPECTRUM_TRACE_OFFSET_PX })
                    } else {
                        tracePath(n, { spectrumX(it, n, w) }, { levelY(levelFromRelative(trace[it]), h) + SPECTRUM_TRACE_OFFSET_PX })
                    }
                    drawPath(path, Color(0xFF8CF3FF), style = Stroke(width = 1.5f))
                }
            }

            if (spanHz > 0) {
                drawFilterOverlay(centerHz, spanHz, frequencyHz, filterBandwidthHz)
                drawLine(Color(0x66FFFFFF), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1f)
            }
        }

        val labelW = with(density) { 40.dp.toPx() }
        val labelPad = with(density) { 4.dp.toPx() }
        for (level in ticks) {
            val shown = levelForTick(level, signed != null, offset)
            val y = levelY(shown, heightPx.toFloat())
            Box(
                modifier = Modifier
                    .offset { IntOffset((widthPx - labelW - labelPad).roundToInt(), (y - 7f).roundToInt()) }
                    .width(40.dp)
                    .background(Color(0x99000000))
                    .padding(horizontal = 2.dp),
            ) {
                Text(
                    text = if (shown <= 0f) "0" else "${shown.roundToInt()}",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 7.sp,
                    textAlign = TextAlign.End,
                )
            }
        }

        Text(
            // Single axis label; the per-tick boxes above carry numeric values.
            text = strings[StringKey.LevelAxis],
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 7.sp,
            modifier = Modifier
                .offset { IntOffset(4, 2) }
                .background(Color(0x99000000))
                .padding(horizontal = 2.dp, vertical = 0.dp),
        )
    }
}