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
import kotlin.math.roundToInt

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

internal val SPECTRUM_DB_TICKS = listOf(0f, -5f, -10f, -15f, -20f)

/**
 * Signed dB value to screen Y: 0 dB at the top, -20 dB at the bottom (the top
 * edge of the waterfall); values below -20 dB clip below the canvas.
 */
internal fun spectrumDbY(db: Float, h: Float): Float {
    // Second marker (-20 dB) sits at the bottom edge (top of the waterfall);
    // 0 dB at the top; values below -20 are clipped below the canvas.
    if (db < -20f) return h + 1f
    if (db >= 0f) return 0f
    return h * (db / -20f)
}

@Composable
fun SpectrumCanvas(
    bins: ByteArray?,
    centerHz: Long,
    spanHz: Long,
    frequencyHz: Long,
    modifier: Modifier = Modifier,
    /** Signed OpenWebRX FFT values in centi-dB (e.g. -6812 = -68.12 dB); preferred over [bins]. */
    spectrumCentidB: ShortArray? = null,
) {
    var heightPx by remember { mutableIntStateOf(0) }
    var widthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val leftHz = centerHz - spanHz / 2
    val signed = spectrumCentidB
    val ticks = if (signed != null) SPECTRUM_DB_TICKS else SPECTRUM_TICKS

    Box(modifier = modifier) {
        Canvas(Modifier.fillMaxSize().onSizeChanged {
                widthPx = it.width
                heightPx = it.height
            }) {
            val w = size.width
            val h = size.height
            drawRect(Color(0xFF0B0E13))

            for (db in ticks) {
                val y = if (signed != null) spectrumDbY(db, h) else spectrumY(db, h)
                drawLine(Color(0x22FFFFFF), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }

            for (db in ticks) {
                val y = if (signed != null) spectrumDbY(db, h) else spectrumY(db, h)
                drawLine(Color(0xAAFFFFFF), Offset(w - 12f, y), Offset(w, y), strokeWidth = 1f)
            }

            when {
                signed != null && signed.size > 1 -> {
                    val n = signed.size
                    var prevX = spectrumX(0, n, w)
                    var prevY = spectrumDbY(signed[0].toFloat() / 100f, h)
                    for (i in 1 until n) {
                        val x = spectrumX(i, n, w)
                        val y = spectrumDbY(signed[i].toFloat() / 100f, h)
                        drawLine(Color(0xFF8CF3FF), Offset(prevX, prevY), Offset(x, y), strokeWidth = 1.5f)
                        prevX = x
                        prevY = y
                    }
                }
                bins != null && bins.size > 1 -> {
                    val n = bins.size
                    var prevX = spectrumX(0, n, w)
                    var prevY = spectrumY(relativeDb(bins[0].toInt()), h)
                    for (i in 1 until n) {
                        val x = spectrumX(i, n, w)
                        val y = spectrumY(relativeDb(bins[i].toInt()), h)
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
        for (db in ticks) {
            val y = heightPx * if (signed != null) spectrumDbY(db, heightPx.toFloat()) else spectrumY(db, heightPx.toFloat())
            Box(
                modifier = Modifier
                    .offset { IntOffset((widthPx - labelW - labelPad).roundToInt(), (y - 7f).roundToInt()) }
                    .width(40.dp)
                    .background(Color(0x99000000))
                    .padding(horizontal = 2.dp),
            ) {
                Text(
                    text = if (db == 0f) "0" else "${db.toInt()}",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 7.sp,
                    textAlign = TextAlign.End,
                )
            }
        }

        Text(
            text = if (signed != null) "dB" else "dB rel. (0-based)",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 7.sp,
            modifier = Modifier
                .offset { IntOffset(4, 2) }
                .background(Color(0x99000000))
                .padding(horizontal = 2.dp, vertical = 0.dp),
        )
    }
}