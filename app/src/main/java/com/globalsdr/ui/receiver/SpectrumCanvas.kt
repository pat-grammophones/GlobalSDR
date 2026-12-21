/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.log10

@Composable
fun SpectrumCanvas(
    bins: ByteArray?,
    centerHz: Long,
    spanHz: Long,
    frequencyHz: Long,
    filterBandwidthHz: Int,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(Color(0xFF05070D))

            var db = -120
            while (db <= 0) {
                val y = h * (1f - (db + 120f) / 120f)
                drawLine(Color(0x33FFFFFF), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                db += 20
            }

            bins?.let { b ->
                val n = b.size
                if (n > 1) {
                    val step = (n - 1) / 512f
                    var prevX = 0f
                    var prevY = 0f
                    for (i in 0..512) {
                        val idx = (i * step).toInt().coerceIn(0, n - 1)
                        val x = w * i / 512f
                        val y = h * (1f - (binDb(b[idx]) + 120f) / 120f)
                        if (i == 0) {
                            prevX = x
                            prevY = y
                        } else {
                            drawLine(Color(0x6600D4FF), Offset(prevX, prevY), Offset(x, y), strokeWidth = 4f)
                            drawLine(Color(0xFF66E0FF), Offset(prevX, prevY), Offset(x, y), strokeWidth = 1.5f)
                        }
                        prevX = x
                        prevY = y
                    }
                }
            }

            drawTuningOverlay(centerHz, spanHz, frequencyHz, filterBandwidthHz)
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .width(38.dp)
                .padding(start = 4.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            var db = -120
            while (db <= 0) {
                Text(
                    text = "$db",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 9.sp,
                    textAlign = TextAlign.Center,
                )
                db += 20
            }
        }
    }
}

private fun binDb(b: Byte): Float {
    val v = (b.toInt() and 0xff) / 255f
    if (v <= 0f) return -120f
    return (20f * log10(v)).coerceIn(-120f, 0f)
}