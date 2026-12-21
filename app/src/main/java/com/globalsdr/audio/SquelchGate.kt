/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/**
 * Local squelch gate for 16-bit mono PCM at 44.1 kHz.
 *
 * The level is dBFS; -150 (or anything <= -140) means squelch off. A peak
 * envelope with a ~2 ms attack and ~150 ms release decides, and the gate gain
 * is smoothed (~5 ms attack / ~50 ms release) so muting/unmuting does not
 * click. It runs before the app's NR/NB/AGC/attenuation so those cannot
 * defeat it.
 */
class SquelchGate {
    private val sampleRate = 44_100
    private val envAttack = 1f - exp(-1f / (0.002f * sampleRate))
    private val envRelease = exp(-1f / (0.150f * sampleRate))
    private val gainAttack = 1f - exp(-1f / (0.005f * sampleRate))
    private val gainRelease = exp(-1f / (0.050f * sampleRate))

    private var env = 0f
    private var gain = 1f
    private var level = Int.MIN_VALUE

    fun process(chunk: ByteArray): ByteArray {
        if (chunk.size < 2) return chunk
        val squelch = AudioControl.squelch
        if (squelch != level) {
            level = squelch
            env = 0f
            gain = if (squelch <= -140) 1f else 0f
        }
        if (squelch <= -140) return chunk
        val threshold = 32_767f * 10f.pow(squelch / 20f)
        var i = 0
        while (i + 1 < chunk.size) {
            val raw = (chunk[i].toInt() and 0xFF) or (chunk[i + 1].toInt() shl 8)
            val v = raw.toShort().toFloat()
            val a = abs(v)
            env = if (a > env) env + (a - env) * envAttack else env * envRelease
            val target = if (env >= threshold) 1f else 0f
            gain = if (target > gain) gain + (target - gain) * gainAttack else gain * gainRelease
            val out = (v * gain).coerceIn(-32_768f, 32_767f).toInt()
            chunk[i] = out.toByte()
            chunk[i + 1] = (out shr 8).toByte()
            i += 2
        }
        return chunk
    }

    fun reset() {
        env = 0f
        gain = if (AudioControl.squelch <= -140) 1f else 0f
        level = Int.MIN_VALUE
    }
}
