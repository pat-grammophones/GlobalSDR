package com.globalsdr.audio

/** Outcome of the audio-service start decision for one attach/retry. */
internal enum class AudioStartAction { RESUME, START, WAIT }

/**
 * Pure policy for starting or resuming the audio service.
 *
 * [serviceRunning] — the audio service is alive.
 * [appForeground] — the app is visible, so a foreground-service start is allowed.
 * [hasConnection] — there is a stream to play; without one there is nothing to start.
 *
 * Running + background: keep the service and ask it to resume audio.
 * Foreground + connected: start it (foreground-service start allowed).
 * Otherwise: defer; [PlaybackEngine] retries when the app becomes visible.
 */
internal object AudioServiceStartPolicy {
    fun decide(serviceRunning: Boolean, appForeground: Boolean, hasConnection: Boolean): AudioStartAction = when {
        serviceRunning -> AudioStartAction.RESUME
        !hasConnection -> AudioStartAction.WAIT
        appForeground -> AudioStartAction.START
        else -> AudioStartAction.WAIT
    }
}