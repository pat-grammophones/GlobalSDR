/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.domain.model

data class ReceiverFilter(
    val protocols: Set<SdrProtocol> = SdrProtocol.entries.toSet(),
    val band: Band? = null,
    val onlineOnly: Boolean = false,
) {
    fun matches(receiver: SdrReceiver): Boolean {
        if (receiver.protocol !in protocols) return false
        if (band != null && receiver.band != band) return false
        if (onlineOnly && !receiver.online) return false
        return true
    }
}
