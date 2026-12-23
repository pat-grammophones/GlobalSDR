/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import com.globalsdr.domain.model.FilterBandwidth
import kotlin.math.abs

/** Touch width around a bandwidth edge, in dp. */
const val BANDWIDTH_HIT_DP = 24

internal data class BandwidthDragTarget(
    val side: Int, // -1 = left edge, +1 = right edge
    val x: Double,
    val distance: Double,
)

/**
 * Picks the nearest draggable handle: a bandwidth edge when the touch is in
 * its (narrower) hit area and closer than the tuned marker, otherwise the
 * marker. This keeps the three handles independently draggable even when the
 * filter is narrow and the edges sit close to the centre.
 */
internal fun bandwidthHitTarget(
    downX: Float,
    centerHz: Long,
    spanHz: Long,
    widthPx: Int,
    frequencyHz: Long,
    bandwidthHz: Int,
    boundaryHitPx: Float,
    markerHitPx: Float,
): BandwidthDragTarget? {
    val (leftFreq, rightFreq) = FilterBandwidth.boundaries(frequencyHz, bandwidthHz)
    val leftX = markerFreqToX(leftFreq, centerHz, spanHz, widthPx)
    val rightX = markerFreqToX(rightFreq, centerHz, spanHz, widthPx)
    val markerX = markerFreqToX(frequencyHz, centerHz, spanHz, widthPx)
    val leftDist = abs(downX - leftX)
    val rightDist = abs(downX - rightX)
    val markerDist = abs(downX - markerX)
    return when {
        leftDist <= boundaryHitPx && leftDist <= rightDist && leftDist <= markerDist ->
            BandwidthDragTarget(-1, leftX, leftDist)
        rightDist <= boundaryHitPx && rightDist <= markerDist ->
            BandwidthDragTarget(1, rightX, rightDist)
        else -> null
    }
}

/**
 * Takes over the gesture when the touch started on a bandwidth edge. The
 * centre is never moved: dragging either edge changes the half-bandwidth and
 * the other edge mirrors it. Consumes the pointer so pan/pinch do not also run.
 */
internal suspend fun AwaitPointerEventScope.dragBandwidthIfHit(
    downId: PointerId,
    downX: Float,
    widthPx: Int,
    centerHz: Long,
    spanHz: Long,
    frequencyHz: Long,
    bandwidthHz: Int,
    boundaryHitPx: Float,
    markerHitPx: Float,
    onBandwidth: (Int) -> Unit,
    onEnd: () -> Unit,
): Boolean {
    val target = bandwidthHitTarget(
        downX,
        centerHz,
        spanHz,
        widthPx,
        frequencyHz,
        bandwidthHz,
        boundaryHitPx,
        markerHitPx,
    ) ?: return false

    var lastBw = bandwidthHz
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == downId }
        if (change == null || !change.pressed) {
            change?.consume()
            onEnd()
            return true
        }
        if (event.changes.count { it.pressed } > 1) {
            onEnd()
            return true
        }
        val freq = markerFreqAt(change.position.x.toDouble(), centerHz, spanHz, widthPx)
        val newBw = FilterBandwidth.bandwidthForBoundary(
            frequencyHz,
            freq,
            left = target.side == -1,
        )
        if (newBw != lastBw) {
            lastBw = newBw
            onBandwidth(newBw)
        }
        change.consume()
    }
}