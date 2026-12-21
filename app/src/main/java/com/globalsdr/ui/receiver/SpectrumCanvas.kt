/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlin.math.log10
import kotlin.math.roundToInt

private fun binDb(v: Byte): Float {
    val ratio = ((v.toInt() and 0xff) + 1) / 255f
    return (20f * log10(ratio)).coerceIn(-120f, 0f)
}

@Composable
fun SpectrumCanvas(
    bins: ByteArray?,
    centerHz: Long,
    spanHz: Long,
    frequencyHz: Long,
    modifier: Modifier = Modifier,
) {
    var heightPx by remember { mutableIntStateOf(0) }
    var widthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val leftHz = centerHz - spanHz / 2
    val yFrac = { db: Float -> (-db / 120f).coerceIn(0f, 1f) }

    Box(modifier = modifier) {
        Canvas(Modifier.fillMaxSize().onSizeChanged {
                widthPx = it.width
                heightPx = it.height
            }) {
            val w = size.width
            val h = size.height
            drawRect(Color(0xFF0B0E13))

            for (db in -120..0 step 20) {
                val y = h * yFrac(db.toFloat())
                drawLine(Color(0x22FFFFFF), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }

            for (db in -120..0 step 20) {
                val y = h * yFrac(db.toFloat())
                drawLine(Color(0xAAFFFFFF), Offset(w - 12f, y), Offset(w, y), strokeWidth = 1f)
            }

            bins?.let { data ->
                if (data.size > 1) {
                    var prevX = 0f
                    var prevY = h * yFrac(binDb(data[0]))
                    for (i in 1 until data.size) {
                        val x = w * i / (data.size - 1).toFloat()
                        val y = h * yFrac(binDb(data[i]))
                        drawLine(Color(0xFF8CF3FF), Offset(prevX, prevY), Offset(x, y), strokeWidth = 1.5f)
                        prevX = x
                        prevY = y
                    }
                }
            }

            if (spanHz > 0) {
                val xTuned = ((frequencyHz - leftHz) * w / spanHz).toFloat().coerceIn(0f, w)
                drawLine(Color(0xFFFFD34A), Offset(xTuned, 0f), Offset(xTuned, h), strokeWidth = 2f)
                val triangle = androidx.compose.ui.graphics.Path().apply {
                    moveTo(xTuned - 7f, 0f)
                    lineTo(xTuned + 7f, 0f)
                    lineTo(xTuned, 8f)
                    close()
                }
                drawPath(triangle, Color(0xFFFFD34A))
                drawLine(Color(0x66FFFFFF), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1f)
            }
        }

        val labelW = with(density) { 40.dp.toPx() }
        val labelPad = with(density) { 4.dp.toPx() }
        for (db in -120..0 step 20) {
            val y = heightPx * yFrac(db.toFloat())
            Box(
                modifier = Modifier
                    .offset { IntOffset((widthPx - labelW - labelPad).roundToInt(), (y - 7f).roundToInt()) }
                    .width(40.dp)
                    .background(Color(0x99000000))
                    .padding(horizontal = 2.dp),
            ) {
                Text(
                    text = "$db",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 7.sp,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}