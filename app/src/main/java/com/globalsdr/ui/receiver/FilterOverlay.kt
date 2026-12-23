/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.globalsdr.domain.model.FilterBandwidth

/**
 * Draws the tuned-frequency marker and the two symmetric filter edges on a
 * spectrum/waterfall canvas. The passband is filled, the edges are cyan and
 * magenta, and the tuned centre stays yellow.
 */
internal fun DrawScope.drawFilterOverlay(
    centerHz: Long,
    spanHz: Long,
    frequencyHz: Long,
    bandwidthHz: Int,
) {
    if (spanHz <= 0L || bandwidthHz <= 0) return
    val w = size.width
    val h = size.height
    val (leftFreq, rightFreq) = FilterBandwidth.boundaries(frequencyHz, bandwidthHz)
    val x1 = markerFreqToX(leftFreq, centerHz, spanHz, w.toInt()).toFloat().coerceIn(0f, w)
    val x2 = markerFreqToX(rightFreq, centerHz, spanHz, w.toInt()).toFloat().coerceIn(0f, w)
    if (x2 > x1) {
        drawRect(
            color = Color(0x33FFD34A),
            topLeft = Offset(x1, 0f),
            size = Size(x2 - x1, h),
        )
    }
    drawLine(Color(0xFF22D3EE), Offset(x1, 0f), Offset(x1, h), strokeWidth = 2f)
    drawLine(Color(0xFFE879F9), Offset(x2, 0f), Offset(x2, h), strokeWidth = 2f)

    val xT = markerFreqToX(frequencyHz, centerHz, spanHz, w.toInt()).toFloat().coerceIn(0f, w)
    drawLine(Color(0xFFFFD34A), Offset(xT, 0f), Offset(xT, h), strokeWidth = 2f)
    val triangle = Path().apply {
        moveTo(xT - 7f, 0f)
        lineTo(xT + 7f, 0f)
        lineTo(xT, 8f)
        close()
    }
    drawPath(triangle, Color(0xFFFFD34A))
}