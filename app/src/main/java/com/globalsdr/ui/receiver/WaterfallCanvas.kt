/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.globalsdr.domain.model.DemodMode
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun WaterfallCanvas(
    rows: List<ByteArray>,
    latest: ByteArray?,
    centerHz: Long,
    spanHz: Long,
    onTune: (Long) -> Unit,
    onPan: (Long) -> Unit,
    onZoom: (Float, Long) -> Unit,
    onCenterStrongest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(rows, latest) { buildWaterfallBitmap(rows) }
    var widthPx by remember { mutableIntStateOf(0) }
    // Map pixels to Hz using the real canvas width, not a hardcoded 300px.
    fun hzPerPx(): Float = if (widthPx > 0) spanHz / widthPx.toFloat() else spanHz / 300f
    fun freqAt(x: Float): Long = (centerHz - (x - widthPx / 2f) * hzPerPx()).toLong()

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { widthPx = it.width }
            .pointerInput(rows, latest, centerHz, spanHz, widthPx) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val dx = change.position.x - change.previousPosition.x
                    onPan((centerHz - dx * hzPerPx()).toLong())
                }
            }
            .pointerInput(centerHz, spanHz, widthPx) {
                detectTransformGestures { centroid: Offset, pan: Offset, zoom: Float, rotation: Float ->
                    // Zoom about the point under the fingers so the spectrum under
                    // the cursor stays put instead of zooming around the centre.
                    onZoom(zoom, freqAt(centroid.x))
                }
            }
            .pointerInput(centerHz, spanHz, widthPx) {
                detectTapGestures(
                    onTap = { offset -> onTune(freqAt(offset.x)) },
                    onDoubleTap = { onCenterStrongest() },
                )
            },
    ) {
        val w = size.width
        val h = size.height
        drawRect(Color.Black)
        if (bitmap != null) {
            drawImage(
                image = bitmap.asImageBitmap(),
                dstSize = androidx.compose.ui.unit.IntSize(w.roundToInt(), h.roundToInt()),
            )
        }
        val bins = latest ?: return@Canvas
        val n = bins.size
        if (n > 1) {
            val step = (n - 1) / 512f
            var prevX = 0f
            var prevY = h * (1f - bins[0].toInt() / 255f)
            for (i in 1..512) {
                val idx = (i * step).toInt().coerceIn(0, n - 1)
                val x = w * i / 512f
                val y = h * (1f - bins[idx].toInt() / 255f)
                drawLine(color = Color(0xFF8CF3FF), start = Offset(prevX, prevY), end = Offset(x, y), strokeWidth = 1.2f)
                prevX = x
                prevY = y
            }
        }
        // Center line and frequency tick.
        drawLine(Color(0x66FFFFFF), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1f)
    }
}

private fun buildWaterfallBitmap(rows: List<ByteArray>): Bitmap? {
    if (rows.isEmpty()) return null
    val width = 512
    val height = 200
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    for (y in 0 until height) {
        val row = rows.getOrNull(y) ?: continue
        for (x in 0 until width) {
            val idx = (x * row.size / width).coerceIn(0, row.size - 1)
            val v = row[idx].toInt() and 0xff
            val color = waterfallColor(v)
            bmp.setPixel(x, y, color)
        }
    }
    return bmp
}

private fun waterfallColor(v: Int): Int {
    val t = v / 255f
    val (r, g, b) = when {
        t < 0.25f -> Triple(0f, 0f, t / 0.25f)
        t < 0.5f -> Triple(0f, (t - 0.25f) / 0.25f, 1f)
        t < 0.75f -> Triple((t - 0.5f) / 0.25f, 1f, 1f)
        t < 0.9f -> Triple(1f, 1f, (0.9f - t) / 0.15f)
        else -> Triple(1f, (0.9f - t) / 0.1f, 0f)
    }
    return android.graphics.Color.argb(255, (r * 255).roundToInt(), (g * 255).roundToInt(), (b * 255).roundToInt())
}

@Composable
fun WaterfallLegend(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val steps = 32
        for (i in 0 until steps) {
            val v = i * 255 / (steps - 1)
            drawRect(
                color = Color(waterfallColor(v)),
                topLeft = Offset(w * i / steps, 0f),
                size = androidx.compose.ui.geometry.Size(w / steps + 1f, h),
            )
        }
    }
}
