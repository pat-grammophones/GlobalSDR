/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.globalsdr.domain.model.DemodMode

internal fun filterBandwidthHz(mode: DemodMode): Int = when (mode) {
    DemodMode.WFM, DemodMode.FM -> 200_000
    DemodMode.NFM -> 12_500
    else -> 3_000
}

internal fun DrawScope.drawTuningOverlay(
    centerHz: Long,
    spanHz: Long,
    frequencyHz: Long,
    filterBandwidthHz: Int,
) {
    if (spanHz <= 0) return
    val w = size.width
    val h = size.height
    val left = centerHz - spanHz / 2
    val bandLow = (frequencyHz - filterBandwidthHz / 2).coerceIn(left, left + spanHz)
    val bandHigh = (frequencyHz + filterBandwidthHz / 2).coerceIn(left, left + spanHz)
    val x1 = ((bandLow - left) * w / spanHz).toFloat()
    val x2 = ((bandHigh - left) * w / spanHz).toFloat()
    drawRect(Color(0x33FFD166), Offset(x1, 0f), Size((x2 - x1).coerceAtLeast(0f), h))
    drawLine(Color(0xFFFFD166), Offset(x1, 0f), Offset(x1, h), strokeWidth = 2f)
    drawLine(Color(0xFFFFD166), Offset(x2, 0f), Offset(x2, h), strokeWidth = 2f)
    val xm = ((frequencyHz - left) * w / spanHz).toFloat()
    drawLine(Color(0xFFFFD34A), Offset(xm, 0f), Offset(xm, h), strokeWidth = 3f)
}