/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToInt

data class RulerTicks(val majorHz: Long, val minorHz: Long, val majors: List<Long>)

fun computeRulerTicks(centerHz: Long, spanHz: Long, widthPx: Int): RulerTicks {
    if (widthPx <= 0 || spanHz <= 0) return RulerTicks(0, 0, emptyList())
    val hzPerPx = spanHz / widthPx.toFloat()
    val candidates = longArrayOf(
        500, 1_000, 2_000, 5_000, 10_000, 20_000, 50_000, 100_000, 200_000, 500_000, 1_000_000,
    )
    var major = candidates.last()
    for (c in candidates) {
        if (c / hzPerPx >= 70f) {
            major = c
            break
        }
    }
    val minor = major / 5
    val left = centerHz - spanHz / 2
    val end = centerHz + spanHz / 2
    val start = ((left + major - 1) / major) * major
    val majors = buildList {
        var f = start
        while (f <= end) {
            add(f)
            f += major
        }
    }
    return RulerTicks(major, minor, majors)
}

private fun formatFrequency(freq: Long, stepHz: Long): String {
    return when {
        freq >= 1_000_000 -> {
            val decimals = if (stepHz >= 1_000_000) 2 else 3
            String.format(Locale.US, "%.${decimals}f MHz", freq / 1_000_000.0)
        }
        freq >= 1_000 -> String.format(Locale.US, "%.0f kHz", freq / 1000.0)
        else -> String.format(Locale.US, "%d Hz", freq)
    }
}

@Composable
fun FrequencyRuler(
    centerHz: Long,
    spanHz: Long,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableIntStateOf(0) }
    val ticks = remember(centerHz, spanHz, widthPx) { computeRulerTicks(centerHz, spanHz, widthPx) }
    val density = LocalDensity.current
    val halfLabel = with(density) { 32.dp.toPx() }
    val leftHz = centerHz - spanHz / 2

    Box(modifier = modifier) {
        Canvas(Modifier.fillMaxSize().onSizeChanged { widthPx = it.width }) {
            val w = size.width
            val h = size.height
            drawRect(Color(0xFF0B0E13))
            if (ticks.majorHz > 0) {
                ticks.majors.forEachIndexed { index, f ->
                    val x = ((f - leftHz) * w / spanHz).toFloat()
                    drawLine(Color(0xAAFFFFFF), Offset(x, h - 8f), Offset(x, h), strokeWidth = 1.5f)
                    if (index > 0) {
                        var m = ticks.majors[index - 1] + ticks.minorHz
                        while (m < f) {
                            val mx = ((m - leftHz) * w / spanHz).toFloat()
                            drawLine(Color(0x66FFFFFF), Offset(mx, h - 4f), Offset(mx, h), strokeWidth = 1f)
                            m += ticks.minorHz
                        }
                    }
                }
            }
        }

        ticks.majors.forEach { f ->
            val x = ((f - leftHz) * widthPx / spanHz).toFloat()
            Text(
                text = formatFrequency(f, ticks.majorHz),
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 9.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .offset { IntOffset((x - halfLabel).roundToInt(), 1) }
                    .width(64.dp),
            )
        }
    }
}