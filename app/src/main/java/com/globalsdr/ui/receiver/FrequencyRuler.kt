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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToInt

data class RulerTicks(
    val majorHz: Long,
    val mediumHz: Long,
    val minorHz: Long,
    val majors: List<Long>,
)

private val NICE_STEPS = longArrayOf(
    500, 1_000, 2_000, 2_500, 5_000, 10_000, 20_000, 25_000, 50_000,
    100_000, 200_000, 250_000, 500_000, 1_000_000, 2_000_000, 2_500_000, 5_000_000,
)

fun computeRulerTicks(centerHz: Long, spanHz: Long, widthPx: Int): RulerTicks {
    if (widthPx <= 0 || spanHz <= 0) return RulerTicks(0, 0, 0, emptyList())
    val hzPerPx = spanHz / widthPx.toFloat()
    var major = NICE_STEPS.last()
    for (c in NICE_STEPS) {
        if (c / hzPerPx >= 90f) {
            major = c
            break
        }
    }
    val medium = major / 5
    val minor = major / 10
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
    return RulerTicks(major, medium, minor, majors)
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
    frequencyHz: Long = centerHz,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableIntStateOf(0) }
    val ticks = remember(centerHz, spanHz, widthPx) { computeRulerTicks(centerHz, spanHz, widthPx) }
    val density = LocalDensity.current
    val halfMajor = with(density) { 32.dp.toPx() }
    val halfMedium = with(density) { 24.dp.toPx() }
    val leftHz = centerHz - spanHz / 2
    val rightHz = centerHz + spanHz / 2
    val hzPerPx = if (widthPx > 0) spanHz / widthPx.toFloat() else 0f
    val showMediumLabels = ticks.mediumHz > 0 && hzPerPx > 0f && ticks.mediumHz / hzPerPx >= 100f

    val labels = buildList {
        ticks.majors.forEach { add(it to true) }
        if (showMediumLabels) {
            var f = ((leftHz + ticks.mediumHz - 1) / ticks.mediumHz) * ticks.mediumHz
            while (f <= rightHz) {
                if (f % ticks.majorHz != 0L) add(f to false)
                f += ticks.mediumHz
            }
        }
    }

    Box(modifier = modifier) {
        Canvas(Modifier.fillMaxSize().onSizeChanged { widthPx = it.width }) {
            val w = size.width
            val h = size.height
            drawRect(Color(0xFF0B0E13))
            if (ticks.majorHz > 0) {
                val majorTicks = Path()
                val mediumTicks = Path()
                val minorTicks = Path()
                var f = ((leftHz + ticks.minorHz - 1) / ticks.minorHz) * ticks.minorHz
                while (f <= rightHz) {
                    val isMajor = f % ticks.majorHz == 0L
                    val isMedium = !isMajor && f % ticks.mediumHz == 0L
                    val x = ((f - leftHz) * w / spanHz).toFloat()
                    val length = when {
                        isMajor -> 10f
                        isMedium -> 6f
                        else -> 3f
                    }
                    val target = when {
                        isMajor -> majorTicks
                        isMedium -> mediumTicks
                        else -> minorTicks
                    }
                    target.moveTo(x, h - length)
                    target.lineTo(x, h)
                    f += ticks.minorHz
                }
                drawPath(majorTicks, Color(0xAAFFFFFF), style = Stroke(width = 1.5f))
                drawPath(mediumTicks, Color(0x88FFFFFF), style = Stroke(width = 1f))
                drawPath(minorTicks, Color(0x55FFFFFF), style = Stroke(width = 1f))

                val fx = ((frequencyHz - leftHz) * w / spanHz).toFloat()
                if (frequencyHz >= leftHz && frequencyHz <= rightHz) {
                    val triangle = Path().apply {
                        moveTo(fx - 6f, 0f)
                        lineTo(fx + 6f, 0f)
                        lineTo(fx, 7f)
                        close()
                    }
                    drawPath(triangle, Color(0xFFFFD34A))
                    drawLine(Color(0x66FFD34A), Offset(fx, 8f), Offset(fx, h), strokeWidth = 1f)
                }
                // Keep a faint center tick so the span reference is still visible.
                val xc = ((centerHz - leftHz) * w / spanHz).toFloat()
                drawLine(Color(0x33FFFFFF), Offset(xc, 0f), Offset(xc, h), strokeWidth = 1f)
            }
        }

        labels.forEach { (freq, isMajor) ->
            val x = ((freq - leftHz) * widthPx / spanHz).toFloat()
            Text(
                text = formatFrequency(freq, if (isMajor) ticks.majorHz else ticks.mediumHz),
                color = if (isMajor) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.6f),
                fontSize = if (isMajor) 9.sp else 8.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (x - if (isMajor) halfMajor else halfMedium).roundToInt(),
                            1,
                        )
                    }
                    .width(if (isMajor) 64.dp else 48.dp),
            )
        }
    }
}