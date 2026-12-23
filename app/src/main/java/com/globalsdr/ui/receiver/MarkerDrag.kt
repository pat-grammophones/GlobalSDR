/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import kotlin.math.abs

/** Touch hit width around the frequency marker, in dp. */
const val MARKER_HIT_DP = 34

/** X pixel of the tuned frequency for a span centred on [centerHz]. */
internal fun markerFreqToX(freq: Long, centerHz: Long, spanHz: Long, widthPx: Int): Double {
    if (spanHz <= 0L || widthPx <= 0) return widthPx / 2.0
    val left = centerHz - spanHz / 2
    return (freq - left).toDouble() * widthPx / spanHz
}

/** Frequency under horizontal pixel [x], same mapping the displays use. */
internal fun markerFreqAt(x: Double, centerHz: Long, spanHz: Long, widthPx: Int): Long {
    if (spanHz <= 0L || widthPx <= 0) return centerHz
    val left = centerHz - spanHz / 2
    return (left + x * spanHz / widthPx).toLong()
}

/** Hit test: is [x] within [hitPx] of the marker at [markerX]? */
internal fun isMarkerHit(x: Float, markerX: Double, hitPx: Float): Boolean =
    abs(x.toDouble() - markerX) <= hitPx

/**
 * Takes over the gesture when the touch started within [hitPx] of the tuned
 * frequency marker, tuning continuously as the finger moves horizontally.
 * Returns false when the touch was elsewhere so the caller keeps its own
 * gesture (pan / pinch / tap).
 */
internal suspend fun AwaitPointerEventScope.dragMarkerIfHit(
    downId: PointerId,
    downX: Float,
    widthPx: Int,
    hitPx: Float,
    centerHz: Long,
    spanHz: Long,
    frequencyHz: Long,
    onTune: (Long) -> Unit,
    onTuneEnd: () -> Unit,
): Boolean {
    val markerX = markerFreqToX(frequencyHz, centerHz, spanHz, widthPx)
    if (!isMarkerHit(downX, markerX, hitPx)) return false

    var last = frequencyHz
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == downId }
        if (change == null || !change.pressed) {
            change?.consume()
            onTuneEnd()
            return true
        }
        // A second finger takes over (pinch); stop tuning on the marker.
        if (event.changes.count { it.pressed } > 1) {
            onTuneEnd()
            return true
        }
        val freq = markerFreqAt(change.position.x.toDouble(), centerHz, spanHz, widthPx)
        if (freq != last) {
            last = freq
            onTune(freq)
        }
        // Consume everything so a parent scroll view never sees the drag.
        change.consume()
    }
}