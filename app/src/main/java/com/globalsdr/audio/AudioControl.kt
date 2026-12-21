/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

/**
 * Shared playback controls. The UI writes these; the audio service reads them
 * on the next buffer chunk, so a volume change applies immediately without a
 * reconnect.
 */
object AudioControl {
    @Volatile var volume: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
        }

    @Volatile var noiseReduction: Int = 0
    @Volatile var noiseBlanker: Boolean = false
    @Volatile var attenuation: Int = 0
    @Volatile var agc: Boolean = false

    @Volatile var squelch: Int = -150
        set(value) {
            field = value.coerceIn(-150, 0)
        }
}
