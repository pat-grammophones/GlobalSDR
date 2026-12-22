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
import com.globalsdr.data.protocol.WaterfallPalette
import com.globalsdr.domain.model.DemodMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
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
    onPanEnd: () -> Unit,
    fineTuning: Boolean,
    frequencyHz: Long,
    filterBandwidthHz: Int = 0,
    binsAreDb: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(rows, binsAreDb) { buildWaterfallBitmap(rows, binsAreDb) }
    var widthPx by remember { mutableIntStateOf(0) }

    Box(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.weight(1f)) {
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .onSizeChanged { widthPx = it.width }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var startX = down.position.x
                                var startY = down.position.y
                                var startCenter = centerHz
                                var startSpan = spanHz
                                var startWidth = widthPx
                                var startFine = fineTuning
                                var dragging = false
                                var horizontal = false
                                var pinch = false
                                var pinchStartDistance = 0f
                                var pinchStartCenter = centerHz
                                var pinchStartSpan = spanHz
                                var pinchStartWidth = widthPx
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
                                            pinchStartDistance = distance
                                            pinchStartCenter = centerHz
                                            pinchStartSpan = spanHz
                                            pinchStartWidth = widthPx
                                        } else if (pinchStartDistance > 0f) {
                                            val zoom = (distance / pinchStartDistance).toFloat()
                                            if (zoom != 1f) {
                                                onZoom(
                                                    zoom,
                                                    SpectrumMapping.freqAt(
                                                        pinchStartCenter, pinchStartSpan, pinchStartWidth, centroidX,
                                                    ),
                                                )
                                            }
                                        }
                                        event.changes.forEach { it.consume() }
                                    } else {
                                        val change = pressed.first()
                                        // Transitioning from a two-finger pinch to a single
                                        // finger: re-anchor the drag to the current span/width
                                        // so the first post-pinch move is continuous.
                                        if (pinch) {
                                            startCenter = centerHz
                                            startSpan = spanHz
                                            startWidth = widthPx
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
                    bitmap?.let {
                        drawImage(image = it.asImageBitmap(), dstSize = IntSize(w.roundToInt(), h.roundToInt()))
                    }
                    drawTuningOverlay(centerHz, spanHz, frequencyHz, filterBandwidthHz)
                    drawLine(Color(0x66FFFFFF), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1f)
                }

            }

        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxHeight()
                .width(112.dp)
                .background(Color(0x33000000).copy(alpha = 0.22f)),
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
                            val value = rowValue(rows[i], binsAreDb)
                            val t = if (binsAreDb) {
                                ((value - WaterfallPalette.DB_MIN) /
                                    (WaterfallPalette.DB_MAX - WaterfallPalette.DB_MIN)).coerceIn(0f, 1f)
                            } else {
                                (value / 255f).coerceIn(0f, 1f)
                            }
                            val x = 10f + t * (w - 20f)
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
                    // No vertical axes: they were the artificial right-edge lines.
                }
                Column(
                    modifier = Modifier
                        .width(40.dp)
                        .fillMaxHeight()
                        .padding(start = 2.dp),
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    if (binsAreDb) {
                        var db = -120
                        while (db <= 0) {
                            Text(text = "$db", color = Color.White.copy(alpha = 0.7f), fontSize = 9.sp, textAlign = TextAlign.Center)
                            db += 20
                        }
                    } else {
                        var v = 0
                        while (v <= 255) {
                            Text(text = "$v", color = Color.White.copy(alpha = 0.7f), fontSize = 9.sp, textAlign = TextAlign.Center)
                            v += 32
                        }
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

private fun rowAverage(row: ByteArray): Float {
    var sum = 0L
    for (b in row) sum += (b.toInt() and 0xff)
    return sum.toFloat() / row.size.coerceAtLeast(1)
}

private fun rowValue(row: ByteArray, binsAreDb: Boolean): Float {
    val avg = rowAverage(row)
    return if (binsAreDb) WaterfallPalette.byteToDb(avg.toInt()) else avg
}

private fun buildWaterfallBitmap(rows: List<ByteArray>, binsAreDb: Boolean): Bitmap? {
    if (rows.isEmpty()) return null
    val width = 512
    val height = 200
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    for (y in 0 until height) {
        val row = rows.getOrNull(y) ?: continue
        for (x in 0 until width) {
            val idx = (x * row.size / width).coerceIn(0, row.size - 1)
            val v = row[idx].toInt() and 0xff
            val color = if (binsAreDb) {
                WaterfallPalette.colorForDb(WaterfallPalette.byteToDb(v))
            } else {
                WaterfallPalette.colorForMagnitude(v)
            }
            bmp.setPixel(x, y, color)
        }
    }
    return bmp
}

@Composable
fun WaterfallLegend(modifier: Modifier = Modifier, binsAreDb: Boolean = true) {
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val steps = 32
        for (i in 0 until steps) {
            val v = i * 255 / (steps - 1)
            val color = if (binsAreDb) {
                // -60..-10 dB: shows the -50/-40/-30/-20 stops and their neighbours.
                val db = -60f + (v / 255f) * 50f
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
    val xT = ((frequencyHz - left) * w / spanHz).toFloat().coerceIn(0f, w)
    val triangle = Path().apply {
        moveTo(xT - 7f, 0f)
        lineTo(xT + 7f, 0f)
        lineTo(xT, 8f)
        close()
    }
    drawPath(triangle, Color(0xFFFFD34A))
}
