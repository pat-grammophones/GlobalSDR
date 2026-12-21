/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import okhttp3.OkHttpClient

object ProtocolConnectionFactory {
    fun create(receiver: SdrReceiver, client: OkHttpClient): SdrConnection = when {
        receiver.isWeb888 -> Web888Connection(receiver, client)
        receiver.protocol == SdrProtocol.KIWI -> KiwiConnection(receiver, client)
        receiver.protocol == SdrProtocol.WEBSDR -> WebSdrWebViewConnection(receiver, client)
        else -> OpenWebRxConnection(receiver, client)
    }
}
