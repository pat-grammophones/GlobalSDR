/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.SdrProtocol

object ProtocolPaths {
    fun audioPath(protocol: SdrProtocol, timestamp: Long): String = when (protocol) {
        SdrProtocol.WEB888 -> "/kiwi/$timestamp/SND"
        SdrProtocol.KIWI -> "/ws/kiwi/$timestamp/SND"
        SdrProtocol.OPENWEBRX, SdrProtocol.FMDX -> "/ws/"
        SdrProtocol.WEBSDR -> "/"
    }

    fun waterfallPath(protocol: SdrProtocol, timestamp: Long): String = when (protocol) {
        SdrProtocol.WEB888 -> "/kiwi/$timestamp/W/F"
        SdrProtocol.KIWI -> "/ws/kiwi/$timestamp/W/F"
        SdrProtocol.OPENWEBRX, SdrProtocol.FMDX -> "/ws/"
        SdrProtocol.WEBSDR -> "/"
    }

    fun isWeb888(swVersion: String?): Boolean = swVersion?.contains("Web888", ignoreCase = true) == true
}
