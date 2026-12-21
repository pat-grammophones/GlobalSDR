/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import okhttp3.OkHttpClient

/**
 * Web-888 is Kiwi software but its WebSocket paths are /kiwi/<ts>/SND and
 * /kiwi/<ts>/W/F with no /ws prefix. Reuse Kiwi's command/frame handling.
 */
class Web888Connection(
    receiver: SdrReceiver,
    client: OkHttpClient,
) : KiwiConnection(receiver, client) {
    init {
        require(receiver.protocol == SdrProtocol.WEB888 || receiver.isWeb888) {
            "Web888Connection requires a Web888 receiver"
        }
    }

    override fun audioUrl(ts: Long): String = wsUrl(receiver, "/kiwi/$ts/SND")

    override fun waterfallUrl(ts: Long): String = wsUrl(receiver, "/kiwi/$ts/W/F")

    private fun wsUrl(receiver: SdrReceiver, path: String): String {
        val prefix = if (receiver.url.startsWith("https://", true)) "wss://" else "ws://"
        return "$prefix${receiver.host}:${receiver.port}$path"
    }
}
