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
 * Compact horizontal slider: 2dp track, 5x14dp handle, 34dp touch height.
 * The full width/height is the touch target, so the small handle remains easy
 * to operate while the control stays short.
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
            .height(34.dp)
            .onSizeChanged { sizeState.value = it }
            .pointerInput(enabled) {
                if (enabled) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val update = { change: PointerInputChange ->
                            val w = sizeState.value.width.coerceAtLeast(1)
                            val left = with(density) { 4.dp.toPx() }
                            val right = (w - left).coerceAtLeast(left + 1f)
                            val fraction = ((change.position.x - left) / (right - left)).coerceIn(0f, 1f)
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
            val trackThickness = with(density) { 2.dp.toPx() }
            val handleWidth = with(density) { 5.dp.toPx() }
            val handleHeight = with(density) { 14.dp.toPx() }
            val padding = with(density) { 4.dp.toPx() }
            val left = padding
            val right = (w - padding).coerceAtLeast(left + 1f)
            val trackY = h / 2f
            val fraction = if (max > min) ((value - min) / (max - min)).coerceIn(0f, 1f) else 0f
            val handleX = left + fraction * (right - left)
            val trackColor = if (enabled) Color(0xFF1B222B) else Color(0xFF14191F)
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

            val handleTopLeft = Offset(handleX - handleWidth / 2f, trackY - handleHeight / 2f)
            val handleSize = Size(handleWidth, handleHeight)
            val corner = CornerRadius(handleWidth / 2f, handleHeight / 2f)
            val borderThickness = with(density) { 1.dp.toPx() }
            val borderSize = Size(
                handleWidth + borderThickness * 2f,
                handleHeight + borderThickness * 2f,
            )
            drawRoundRect(
                color = Color(0xFF0A0D11),
                topLeft = Offset(
                    handleTopLeft.x - borderThickness,
                    handleTopLeft.y - borderThickness,
                ),
                size = borderSize,
                cornerRadius = CornerRadius(
                    (handleWidth + borderThickness * 2f) / 2f,
                    (handleHeight + borderThickness * 2f) / 2f,
                ),
            )
            drawRoundRect(
                color = handleColor,
                topLeft = handleTopLeft,
                size = handleSize,
                cornerRadius = corner,
            )
        }
    }
}