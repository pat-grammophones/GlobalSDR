/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.ConnectionState
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrReceiver
import okhttp3.OkHttpClient

/**
 * WebSDR's proprietary binary protocol is not decoded in v1. The UI opens the
 * receiver's own web UI in a WebView; this connection keeps the control state
 * and exposes the required interface without pretending to decode binary audio.
 */
class WebSdrWebViewConnection(
    receiver: SdrReceiver,
    client: OkHttpClient,
) : BaseSdrConnection(receiver, client) {
    override protected val usesWaterfall: Boolean get() = false

    override fun sendInitialHandshake() = Unit

    override fun sendTune(freq: Long, mode: DemodMode, bandwidthHz: Int) = Unit

    override fun onBinaryFrame(frame: ByteArray, isWaterfall: Boolean) = Unit

    override fun onTextFrame(text: String) = Unit

    override fun onSocketsOpen() {
        // The WebView (not this connection) renders the receiver's own UI.
        markReady()
    }

    private fun wsUrl(receiver: SdrReceiver, path: String): String {
        val prefix = if (receiver.url.startsWith("https://", true)) "wss://" else "ws://"
        return "$prefix${receiver.host}:${receiver.port}$path"
    }

    override fun audioUrl(ts: Long): String = wsUrl(receiver, "/")
    override fun waterfallUrl(ts: Long): String = wsUrl(receiver, "/")
}
