/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.ConnectionFailure
import com.globalsdr.domain.model.ConnectionState
import com.globalsdr.domain.model.FailureType
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient

class SdrConnectionException(
    message: String,
    val failure: ConnectionFailure? = null,
) : Exception(message)

open class ConnectToReceiver(
    private val client: OkHttpClient,
    private val repository: com.globalsdr.data.receiver.ReceiverRepository,
) {
    open suspend fun connect(receiver: SdrReceiver): SdrConnection {
        val candidates = when (receiver.protocol) {
            SdrProtocol.KIWI -> listOf(receiver, receiver.copy(protocol = SdrProtocol.OPENWEBRX))
            SdrProtocol.WEB888 -> listOf(receiver, receiver.copy(protocol = SdrProtocol.OPENWEBRX))
            SdrProtocol.OPENWEBRX, SdrProtocol.FMDX -> listOf(receiver, receiver.copy(protocol = SdrProtocol.KIWI))
            SdrProtocol.WEBSDR -> listOf(receiver)
        }

        var lastError: Throwable? = null
        for ((index, candidate) in candidates.withIndex()) {
            val connection = ProtocolConnectionFactory.create(candidate, client)
            try {
                connection.connect()
                if (connection.connectionState.value == ConnectionState.STREAMING) {
                    if (index > 0) {
                        println("GlobalSDR: protocol fallback to ${candidate.protocol} for ${receiver.name}")
                    }
                    return connection
                }
                runCatching { connection.disconnect() }
                lastError = IllegalStateException("Protocol ${candidate.protocol} did not reach streaming state")
            } catch (e: Exception) {
                runCatching { connection.disconnect() }
                // Stop here if the caller gave up. A connect timeout does not
                // cancel the caller, so it still falls through to the fallback.
                currentCoroutineContext().ensureActive()
                lastError = e
                if (index > 0) {
                    println("GlobalSDR: protocol fallback from ${receiver.protocol} to ${candidate.protocol}: ${e.message}")
                }
            }
        }

        val alternatives = repository.nearestOnlineAlternatives(receiver, limit = 3)
        val failure = ConnectionFailure(
            type = when (lastError) {
                else -> FailureType.TIMEOUT
            },
            message = lastError?.message ?: "Unable to connect",
            alternatives = alternatives,
        )
        throw SdrConnectionException("Connection failed", failure)
    }
}
