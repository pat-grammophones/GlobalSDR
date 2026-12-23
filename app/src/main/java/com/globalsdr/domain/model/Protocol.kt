/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.domain.model

enum class SdrProtocol { KIWI, OPENWEBRX, WEBSDR, WEB888, FMDX }

enum class DemodMode { AM, LSB, USB, CW, FM, NFM, WFM }

enum class Band { HF, VHF, UHF, FM }

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    HANDSHAKING,
    STREAMING,
    ERROR,
}

enum class FailureType {
    OFFLINE,
    FULL,
    TIMEOUT,
    PROTOCOL_MISMATCH,
    UNSUPPORTED,
}

data class ConnectionFailure(
    val type: FailureType,
    val message: String,
    val alternatives: List<SdrReceiver> = emptyList(),
) {
}
