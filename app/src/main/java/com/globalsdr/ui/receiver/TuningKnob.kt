/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import com.globalsdr.ui.theme.RadioAmber
import com.globalsdr.ui.theme.RadioAmberHot
import com.globalsdr.ui.theme.RadioPanelHigh
import com.globalsdr.ui.theme.RadioTextDim
import com.globalsdr.i18n.LocalStrings
import com.globalsdr.i18n.StringKey
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.PI
import kotlin.math.roundToLong
import kotlin.math.sin

/** Frequency after [angle] radians of rotation; 100 steps per revolution. */
internal fun knobFrequency(startFrequency: Long, angleRadians: Float, stepHz: Long): Long {
    if (stepHz <= 0L) return startFrequency
    val steps = (angleRadians / (2 * PI.toFloat()) * 100f).toDouble()
    return (startFrequency + steps * stepHz).roundToLong()
}

/**
 * A rotary tuning control. Circular drag around the centre tunes the frequency;
 * horizontal/vertical swipes are ignored. The pointer follows the frequency on a
 * continuous 100-step/270-degree scale, so it never wraps or jumps.
 */
@Composable
fun TuningKnob(
    frequency: Long,
    stepHz: Long,
    fineTuning: Boolean,
    onTune: (Long) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentFrequency by rememberUpdatedState(frequency)
    val currentOnTune by rememberUpdatedState(onTune)
    val currentOnFinish by rememberUpdatedState(onFinish)
    val strings = LocalStrings.current
    var sizeState by remember { mutableStateOf(IntSize.Zero) }

    val effectiveStep = if (fineTuning) stepHz / 10 else stepHz
    val pointerSpan = (effectiveStep * 100L).coerceAtLeast(1L)
    val targetAngle = (-120.0 + frequency.toDouble() / pointerSpan.toDouble() * 270.0).toFloat()
    val animatedAngle = remember { Animatable(targetAngle) }
    LaunchedEffect(targetAngle) {
        animatedAngle.animateTo(targetAngle, tween(durationMillis = 90))
    }
    Box(
        modifier
            .aspectRatio(1f)
            .onSizeChanged { sizeState = it }
            .semantics { contentDescription = strings[StringKey.TuningKnobDescription] }
            .pointerInput(Unit) {
                awaitEachGesture {
                var finished = false
                fun finishOnce() {
                    if (!finished) {
                        finished = true
                        currentOnFinish()
                    }
                }
                try {
                var dragging = false
                var startFrequency = 0L
                var lastAngle = 0f
                var accumulatedAngle = 0f
                var tangentialPath = 0f
                var radialPath = 0f
                var lastX = 0f
                var lastY = 0f
                while (true) {
                    val event = awaitPointerEvent()
                    // Mouse wheel tunes even without a pointer down. A notch is
                    // normally 120 units; two fine steps per notch keeps the
                    // wheel smooth without skipping frequencies.
                    val scroll = event.changes.firstOrNull { it.scrollDelta != Offset.Zero }
                    if (scroll != null) {
                        val delta = if (scroll.scrollDelta.y != 0f) scroll.scrollDelta.y else scroll.scrollDelta.x
                        val notches = delta / 120f
                        if (notches != 0f) {
                            val target = (currentFrequency + (notches.toDouble() * effectiveStep * 2.0).roundToLong())
                                .coerceAtLeast(0L)
                            if (target != currentFrequency) currentOnTune(target)
                        }
                        scroll.consume()
                        continue
                    }
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) {
                        if (dragging) {
                            dragging = false
                            finishOnce()
                        }
                        if (event.changes.isEmpty()) break
                        continue
                    }
                    val change = pressed.first()
                    if (!dragging) {
                        val size = sizeState
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        startFrequency = currentFrequency
                        lastAngle = atan2(change.position.y - cy, change.position.x - cx).toFloat()
                        accumulatedAngle = 0f
                        tangentialPath = 0f
                        radialPath = 0f
                        lastX = change.position.x
                        lastY = change.position.y
                        dragging = true
                        change.consume()
                        continue
                    }
                    val pos = change.position
                    val angle = atan2(
                        pos.y - sizeState.height / 2f,
                        pos.x - sizeState.width / 2f,
                    ).toFloat()
                    var deltaAngle = angle - lastAngle
                    deltaAngle = atan2(sin(deltaAngle), cos(deltaAngle)).toFloat()
                    val dx = pos.x - lastX
                    val dy = pos.y - lastY
                    val radialMove = abs(dx * cos(angle) + dy * sin(angle))
                    val tangentialMove = abs(-dx * sin(angle) + dy * cos(angle))
                    tangentialPath += tangentialMove
                    radialPath += radialMove
                    if (tangentialPath > radialPath * 2.5f && tangentialPath > 24f && abs(deltaAngle) > 0.001f) {
                        accumulatedAngle += deltaAngle
                        val target = knobFrequency(startFrequency, accumulatedAngle, effectiveStep)
                        if (target != currentFrequency) currentOnTune(target)
                    }
                    lastAngle = angle
                    lastX = pos.x
                    lastY = pos.y
                    change.consume()
                }
                } finally {
                    finishOnce()
                }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val radius = min(w, h) * 0.36f

        // Tick ring: 270 degrees, major every sixth tick.
        for (i in 0..36) {
            val angle = (-135.0 + i * (270.0 / 36.0)).toFloat()
            val major = i % 6 == 0
            val r0 = radius * (if (major) 0.76f else 0.82f)
            val r1 = radius * 0.9f
            drawLine(
                color = if (major) Color(0xCCE6F2) else Color(0x556677),
                start = Offset(cx + cos(angle) * r0, cy + sin(angle) * r0),
                end = Offset(cx + cos(angle) * r1, cy + sin(angle) * r1),
                strokeWidth = if (major) 3f else 1.4f,
            )
        }

        // Metallic knob body with a dark centre and a bright pointer.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF5B6775), Color(0xFF252C35), Color(0xFF090C10)),
                center = Offset(cx - radius * 0.25f, cy - radius * 0.3f),
                radius = radius * 1.3f,
            ),
            radius = radius * 0.78f,
            center = Offset(cx, cy),
        )
        drawCircle(Color(0xFF0A0D11), radius = radius * 0.62f, center = Offset(cx, cy))
        drawCircle(Color(0xFF1B222B), radius = radius * 0.56f, center = Offset(cx, cy))

        val pointerEnd = Offset(
            cx + cos(animatedAngle.value) * radius * 0.5f,
            cy + sin(animatedAngle.value) * radius * 0.5f,
        )
        drawLine(
            color = RadioAmberHot,
            start = Offset(cx, cy),
            end = pointerEnd,
            strokeWidth = 6f,
        )
        drawCircle(Color(0xFFFFE2A0), radius = 7f, center = Offset(cx, cy))
        drawCircle(Color(0xFF0A0D11), radius = 2.5f, center = Offset(cx, cy))
        // Small base highlight for a glass/bezel feel.
        drawCircle(
            color = Color(0x33FFFFFF),
            radius = radius * 0.8f,
            center = Offset(cx, cy),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f),
        )
        }
    }
}