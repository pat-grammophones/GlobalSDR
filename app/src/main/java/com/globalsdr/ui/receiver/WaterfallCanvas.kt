/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.globalsdr.domain.model.DemodMode
import java.util.Locale
import kotlin.math.log10
import kotlin.math.roundToInt

@Composable
fun WaterfallCanvas(
    rows: List<ByteArray>,
    centerHz: Long,
    spanHz: Long,
    onTune: (Long) -> Unit,
    onPan: (Long) -> Unit,
    onZoom: (Float, Long) -> Unit,
    onCenterStrongest: () -> Unit,
    frequencyHz: Long,
    filterBandwidthHz: Int = 0,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(rows) { buildWaterfallBitmap(rows) }
    var widthPx by remember { mutableIntStateOf(0) }

    Box(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.weight(1f)) {
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .onSizeChanged { widthPx = it.width }
                        .pointerInput(rows, centerHz, spanHz, widthPx) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val dx = change.position.x - change.previousPosition.x
                                val hzPerPx = SpectrumMapping.hzPerPx(spanHz, widthPx)
                                onPan((centerHz - dx * hzPerPx).toLong())
                            }
                        }
                        .pointerInput(centerHz, spanHz, widthPx) {
                            detectTransformGestures { centroid, pan, zoom, rotation ->
                                onZoom(zoom, SpectrumMapping.freqAt(centerHz, spanHz, widthPx, centroid.x))
                            }
                        }
                        .pointerInput(centerHz, spanHz, widthPx) {
                            detectTapGestures(
                                onTap = { offset ->
                                    onTune(SpectrumMapping.freqAt(centerHz, spanHz, widthPx, offset.x))
                                },
                                onDoubleTap = { onCenterStrongest() },
                            )
                        },
                ) {
                    val w = size.width
                    val h = size.height
                    drawRect(Color.Black)
                    bitmap?.let {
                        drawImage(image = it.asImageBitmap(), dstSize = IntSize(w.roundToInt(), h.roundToInt()))
                    }
                    drawTuningOverlay(centerHz, spanHz, frequencyHz, filterBandwidthHz)
                    drawLine(Color(0x66FFFFFF), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1f)
                    drawLine(Color(0x66FFFFFF), Offset(w - 1f, 0f), Offset(w - 1f, h), strokeWidth = 1f)
                }

            }

        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxHeight()
                .width(112.dp)
                .background(Color(0x99000000).copy(alpha = 0.55f)),
        ) {
            Row(Modifier.fillMaxSize()) {
                Canvas(Modifier.weight(1f).fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val n = rows.size
                    if (n > 1) {
                        var prevX = 0f
                        var prevY = 0f
                        for (i in 0 until n) {
                            val db = rowDb(rows[i])
                            val x = 10f + ((db + 120f) / 120f) * (w - 20f)
                            val y = h * i / (n - 1)
                            if (i == 0) {
                                prevX = x
                                prevY = y
                            } else {
                                drawLine(Color(0xFF8CF3FF), Offset(prevX, prevY), Offset(x, y), strokeWidth = 1.5f)
                                prevX = x
                                prevY = y
                            }
                        }
                    }
                    drawLine(Color(0x66FFFFFF), Offset(10f, 0f), Offset(10f, h), strokeWidth = 1f)
                    drawLine(Color(0x66FFFFFF), Offset(w - 10f, 0f), Offset(w - 10f, h), strokeWidth = 1f)
                }
                Column(
                    modifier = Modifier
                        .width(40.dp)
                        .fillMaxHeight()
                        .padding(start = 2.dp),
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    var db = -120
                    while (db <= 0) {
                        Text(text = "$db", color = Color.White.copy(alpha = 0.7f), fontSize = 9.sp, textAlign = TextAlign.Center)
                        db += 20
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
    }
}

private fun rowDb(row: ByteArray): Float {
    var sum = 0L
    for (b in row) sum += (b.toInt() and 0xff)
    val avg = sum.toFloat() / row.size.coerceAtLeast(1)
    val ratio = (avg + 1f) / 255f
    return (20f * log10(ratio)).coerceIn(-120f, 0f)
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
                size = Size(w / steps + 1f, h),
            )
        }
    }
}

private fun DrawScope.drawTuningOverlay(
    centerHz: Long,
    spanHz: Long,
    frequencyHz: Long,
    filterBandwidthHz: Int,
) {
    if (spanHz <= 0 || filterBandwidthHz <= 0) return
    val left = centerHz - spanHz / 2
    val w = size.width
    val h = size.height
    val half = filterBandwidthHz / 2f
    val x1 = ((frequencyHz - half - left) * w / spanHz).toFloat().coerceIn(0f, w)
    val x2 = ((frequencyHz + half - left) * w / spanHz).toFloat().coerceIn(0f, w)
    if (x2 > x1) {
        drawRect(Color(0x33FFD34A), topLeft = Offset(x1, 0f), size = Size(x2 - x1, h))
    }
    drawLine(Color(0xFFFFD34A), Offset(x1, 0f), Offset(x1, h), strokeWidth = 2f)
    drawLine(Color(0xFFFFD34A), Offset(x2, 0f), Offset(x2, h), strokeWidth = 2f)
    val xT = ((frequencyHz - left) * w / spanHz).toFloat().coerceIn(0f, w)
    drawLine(Color(0xFFFFD34A), Offset(xT, 0f), Offset(xT, h), strokeWidth = 2f)
    val triangle = Path().apply {
        moveTo(xT - 7f, 0f)
        lineTo(xT + 7f, 0f)
        lineTo(xT, 8f)
        close()
    }
    drawPath(triangle, Color(0xFFFFD34A))
}
