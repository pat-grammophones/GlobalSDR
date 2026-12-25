/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Constraints
import com.globalsdr.domain.model.DemodMode
import kotlin.math.abs

private data class PlacedMarker(
    val marker: FrequencyMarker,
    val x: Float,
    val width: Float,
    val height: Float,
    val active: Boolean,
    val layout: TextLayoutResult,
    val row: Int = 0,
    val left: Float = 0f,
    val top: Float = 0f,
)

private fun fitLabel(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    maxWidthPx: Int,
): String {
    if (text.isEmpty()) return text
    val full = measurer.measure(
        text = text,
        style = style,
        constraints = Constraints(maxWidth = maxWidthPx),
        maxLines = 1,
        softWrap = false,
    ).size.width
    if (full <= maxWidthPx) return text
    var trimmed = text
    while (trimmed.length > 3) {
        trimmed = trimmed.dropLast(1)
        val candidate = "$trimmed..."
        val width = measurer.measure(
            text = candidate,
            style = style,
            constraints = Constraints(maxWidth = maxWidthPx),
            maxLines = 1,
            softWrap = false,
        ).size.width
        if (width <= maxWidthPx) return candidate
    }
    return "..."
}

/**
 * Draws favorite/bookmark markers directly on the waterfall bitmap. The x
 * position is derived from the absolute frequency and the current center/span,
 * so markers move with zoom, tuning and panning. Vertical lines are always
 * drawn for in-view markers; labels are placed in at most two rows at the
 * bottom and are suppressed only when they would overlap, never the lines.
 */
fun DrawScope.drawFavoriteMarkers(
    markers: List<FrequencyMarker>,
    centerHz: Long,
    spanHz: Long,
    widthPx: Int,
    heightPx: Int,
    activeHz: Long,
    activeMode: DemodMode?,
    measurer: TextMeasurer,
    style: TextStyle,
    maxLabelWidthPx: Int,
    labelHeightPx: Float,
    rowGapPx: Float,
    bottomPadPx: Float,
) {
    if (spanHz <= 0L || widthPx <= 0 || heightPx <= 0) return
    val startHz = centerHz - spanHz / 2f
    val visible = markers.mapNotNull { marker ->
        val x = (marker.frequencyHz - startHz).toFloat() / spanHz.toFloat() * widthPx
        if (x < -1f || x > widthPx + 1f) return@mapNotNull null
        val text = if (marker.isFavorite) "★ ${marker.label}" else marker.label
        val fitted = fitLabel(measurer, text.ifEmpty { "Marker" }, style, maxLabelWidthPx)
        val layout = measurer.measure(
            text = fitted,
            style = style,
            constraints = Constraints(maxWidth = maxLabelWidthPx),
            maxLines = 1,
            softWrap = false,
        )
        val active = marker.frequencyHz == activeHz &&
            (activeMode == null || marker.modulation == activeMode)
        PlacedMarker(
            marker = marker,
            x = x,
            width = layout.size.width.toFloat(),
            height = layout.size.height.toFloat(),
            active = active,
            layout = layout,
        )
    }.sortedBy { it.x }

    val rowZeroTop = heightPx - labelHeightPx - bottomPadPx
    val rowOneTop = heightPx - labelHeightPx * 2f - rowGapPx - bottomPadPx
    val placed = mutableListOf<PlacedMarker>()
    for (marker in visible) {
        val fitsZero = placed.none { other ->
            other.row == 0 && abs(other.x - marker.x) < (other.width + marker.width) / 2f + rowGapPx
        }
        val row = if (fitsZero) 0 else if (placed.none { it.row == 1 && abs(it.x - marker.x) < (it.width + marker.width) / 2f + rowGapPx }) 1 else -1
        if (row < 0) continue
        val left = (marker.x - marker.width / 2f)
            .coerceIn(4f, (widthPx - marker.width - 4f).coerceAtLeast(4f))
        val top = if (row == 0) rowZeroTop else rowOneTop
        placed += marker.copy(row = row, left = left, top = top)
    }

    // Lines first: every in-view marker is visible even when its label is skipped.
    for (marker in visible) {
        val lineColor = if (marker.active) Color.White else Color(0xFFFFD84D).copy(alpha = 0.85f)
        drawLine(
            color = lineColor,
            start = Offset(marker.x, 0f),
            end = Offset(marker.x, heightPx.toFloat()),
            strokeWidth = if (marker.active) 2f else 1.2f,
        )
    }
    for (marker in placed) {
        val left = marker.left - 3f
        val top = marker.top - 1f
        drawRoundRect(
            color = Color(0xCC0B0E13),
            topLeft = Offset(left, top),
            size = Size(marker.width + 6f, marker.height + 2f),
            cornerRadius = CornerRadius(2f),
        )
        drawText(
            textLayoutResult = marker.layout,
            topLeft = Offset(marker.left, marker.top),
            color = if (marker.active) Color.White else Color(0xFFFFD84D),
        )
    }
}