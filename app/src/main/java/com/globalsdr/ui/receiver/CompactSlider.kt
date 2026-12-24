/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.globalsdr.ui.theme.RadioAmberHot
import com.globalsdr.ui.theme.RadioBlue

/**
 * Compact horizontal slider with finger-friendly sizing:
 * 26dp thumb, 6dp track, 44dp touch height. The full box is the touch target.
 */
@Composable
fun CompactSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentValue by rememberUpdatedState(value)
    val currentMin by rememberUpdatedState(valueRange.start)
    val currentMax by rememberUpdatedState(valueRange.endInclusive)
    val sizeState = remember { mutableStateOf(IntSize.Zero) }
    val min = valueRange.start
    val max = valueRange.endInclusive

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .onSizeChanged { sizeState.value = it }
            .pointerInput(enabled) {
                if (enabled) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val thumbRange = { w: Int ->
                            val pad = with(density) { 6.dp.toPx() }
                            val half = with(density) { 13.dp.toPx() }
                            val left = (pad + half).coerceAtMost((w - pad) - half)
                            val right = (w - pad - half).coerceAtLeast(left)
                            left to right
                        }
                        val update = { change: PointerInputChange ->
                            val w = sizeState.value.width.coerceAtLeast(1)
                            val (left, right) = thumbRange(w)
                            val fraction = if (right > left) {
                                ((change.position.x - left) / (right - left)).coerceIn(0f, 1f)
                            } else 0f
                            val newValue = currentMin + (currentMax - currentMin) * fraction
                            if (newValue != currentValue) currentOnValueChange(newValue)
                        }
                        update(down)
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            val change = pressed.first()
                            update(change)
                            change.consume()
                        }
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val trackThickness = with(density) { 6.dp.toPx() }
            val handleSize = with(density) { 26.dp.toPx() }
            val padding = with(density) { 6.dp.toPx() }
            val left = padding
            val right = (w - padding).coerceAtLeast(left + 1f)
            val half = handleSize / 2f
            val thumbLeft = (left + half).coerceAtMost(right - half)
            val thumbRight = (right - half).coerceAtLeast(thumbLeft)
            val trackY = h / 2f
            val fraction = if (max > min) ((value - min) / (max - min)).coerceIn(0f, 1f) else 0f
            val handleX = thumbLeft + fraction * (thumbRight - thumbLeft)
            val trackColor = if (enabled) Color(0xFF26313C) else Color(0xFF171C22)
            val fillColor = if (enabled) RadioBlue else Color(0xFF3A4654)
            val handleColor = if (enabled) RadioAmberHot else Color(0xFF556677)

            drawRect(
                color = trackColor,
                topLeft = Offset(left, trackY - trackThickness / 2f),
                size = Size(right - left, trackThickness),
            )
            drawRect(
                color = fillColor,
                topLeft = Offset(left, trackY - trackThickness / 2f),
                size = Size((handleX - left).coerceAtLeast(0f), trackThickness),
            )

            val handleTopLeft = Offset(handleX - half, trackY - half)
            val corner = CornerRadius(half, half)
            val borderThickness = with(density) { 1.dp.toPx() }
            val borderSize = Size(handleSize + borderThickness * 2f, handleSize + borderThickness * 2f)
            drawRoundRect(
                color = Color(0xFF0A0D11),
                topLeft = Offset(handleTopLeft.x - borderThickness, handleTopLeft.y - borderThickness),
                size = borderSize,
                cornerRadius = CornerRadius(
                    (handleSize + borderThickness * 2f) / 2f,
                    (handleSize + borderThickness * 2f) / 2f,
                ),
            )
            drawRoundRect(
                color = handleColor,
                topLeft = handleTopLeft,
                size = Size(handleSize, handleSize),
                cornerRadius = corner,
            )
        }
    }
}