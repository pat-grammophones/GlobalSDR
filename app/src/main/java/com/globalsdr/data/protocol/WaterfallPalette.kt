package com.globalsdr.data.protocol

import kotlin.math.roundToInt

data class Rgb(val r: Int, val g: Int, val b: Int)

/**
 * Waterfall palette and normalized dB byte conversion.
 *
 * OpenWebRX sends signed FFT dB; Kiwi sends 0..255 magnitude bytes. The
 * renderer branches on [WaterfallFrame.binsAreDb] and must not treat raw
 * magnitude bytes as dB.
 */
internal object WaterfallPalette {
    /** Normalized dB byte scale used for OpenWebRX: 0 = -120 dB, 255 = 0 dB. */
    const val DB_MIN = -120f
    const val DB_MAX = 0f

    // Weakest -> strongest dB stops.
    val STOPS = listOf(
        -50f to Rgb(0x07, 0x15, 0x2F), // deep navy
        -40f to Rgb(0x24, 0x56, 0xB8), // medium blue
        -30f to Rgb(0x28, 0xDD, 0xEB), // cyan
        -20f to Rgb(0xFF, 0xDF, 0x32), // yellow
    )

    /** dB -> 0..255 byte on the -120..0 dB scale. */
    fun dbToByte(db: Float): Int {
        if (db <= DB_MIN) return 0
        if (db >= DB_MAX) return 255
        return (((db - DB_MIN) / (DB_MAX - DB_MIN)) * 255f).roundToInt().coerceIn(0, 255)
    }

    /** 0..255 byte -> dB on the -120..0 dB scale. */
    fun byteToDb(b: Int): Float =
        DB_MIN + (b.coerceIn(0, 255) / 255f) * (DB_MAX - DB_MIN)

    /** Exact dB stops with linear RGB interpolation; clamped beyond the ends. */
    fun colorForDb(db: Float): Int {
        if (db <= STOPS.first().first) return pack(STOPS.first().second)
        if (db >= STOPS.last().first) return pack(STOPS.last().second)
        for (i in 0 until STOPS.size - 1) {
            val (d0, c0) = STOPS[i]
            val (d1, c1) = STOPS[i + 1]
            if (db in d0..d1) {
                val f = (db - d0) / (d1 - d0)
                return pack(
                    Rgb(
                        (c0.r + (c1.r - c0.r) * f).roundToInt(),
                        (c0.g + (c1.g - c0.g) * f).roundToInt(),
                        (c0.b + (c1.b - c0.b) * f).roundToInt(),
                    ),
                )
            }
        }
        return pack(STOPS.last().second)
    }

    /**
     * Magnitude bytes (Kiwi) use a monotonic navy->yellow gradient, not the
     * calibrated dB stops. These values are uncalibrated and must not be
     * labelled as dBFS.
     */
    fun colorForMagnitude(v: Int): Int {
        val x = v.coerceIn(0, 255) / 255f
        val stops = listOf(
            0f to Rgb(0x0B, 0x1A, 0x3A),
            1f / 3f to Rgb(0x2F, 0x5F, 0xC8),
            2f / 3f to Rgb(0x4F, 0xD8, 0xFF),
            1f to Rgb(0xFF, 0xD3, 0x4A),
        )
        val pos = x * 3f
        val i = pos.coerceIn(0f, 2f).toInt()
        val f = pos - i
        val c0 = stops[i].second
        val c1 = stops[i + 1].second
        return pack(
            Rgb(
                (c0.r + (c1.r - c0.r) * f).roundToInt(),
                (c0.g + (c1.g - c0.g) * f).roundToInt(),
                (c0.b + (c1.b - c0.b) * f).roundToInt(),
            ),
        )
    }

    private fun pack(rgb: Rgb): Int =
        0xFF shl 24 or (rgb.r shl 16) or (rgb.g shl 8) or rgb.b
}