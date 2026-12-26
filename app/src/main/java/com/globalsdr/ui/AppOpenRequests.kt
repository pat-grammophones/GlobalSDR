/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui

import com.globalsdr.data.receiver.ShareLinkTarget
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/**
 * Share links / deep links that arrive while the app is running (or before the
 * navigator has started). MainActivity cannot drive the nav host directly, so
 * it posts the parsed target here and the nav host selects the receiver and
 * applies the tuning. A StateFlow (not a shared flow) is used so a link that
 * arrives before the collector starts is not dropped, and a sequence number
 * keeps repeated links for the same target distinguishable.
 */
object AppOpenRequests {
    data class Target(
        val host: String,
        val port: Int,
        val scheme: String,
        val protocol: SdrProtocol,
        val frequencyHz: Long?,
        val mode: DemodMode?,
        val squelch: Int?,
        val seq: Long,
    )

    private val sequence = AtomicLong(0)
    private val _targets = MutableStateFlow<Target?>(null)
    val targets: StateFlow<Target?> = _targets.asStateFlow()

    fun post(target: ShareLinkTarget) {
        _targets.value = Target(
            host = target.host,
            port = target.port,
            scheme = target.scheme,
            protocol = target.protocol,
            frequencyHz = target.frequencyHz,
            mode = target.mode,
            squelch = target.squelch,
            seq = sequence.incrementAndGet(),
        )
    }
}