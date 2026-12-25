/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.markers

import com.globalsdr.data.protocol.OpenWebRxProtocol
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.domain.model.ServerBookmark
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

sealed interface MarkerFetchResult {
    data class Success(val bookmarks: List<ServerBookmark>) : MarkerFetchResult
    data class Failure(val reason: String) : MarkerFetchResult
    data object Unsupported : MarkerFetchResult
}

/**
 * Reads the read-only `bookmarks` message an OpenWebRX/FMDX server sends on its
 * `/ws/` socket. It never sends a tune or starts a stream, so it does not change
 * receiver state. KiwiSDR has no standard server-side bookmark list in its public
 * protocol, so Kiwi/WebSDR/Web888 are reported as unsupported rather than probed.
 *
 * The parse is shared with the live connection so a bookmark the server pushes
 * during listening and one fetched on demand use exactly the same rules.
 */
open class MarkerFetcher(private val client: OkHttpClient) {

    fun supports(receiver: SdrReceiver): Boolean =
        receiver.protocol == SdrProtocol.OPENWEBRX || receiver.protocol == SdrProtocol.FMDX

    open suspend fun fetch(receiver: SdrReceiver): MarkerFetchResult = withContext(Dispatchers.IO) {
        if (!supports(receiver)) return@withContext MarkerFetchResult.Unsupported
        val result = CompletableDeferred<List<ServerBookmark>>()
        var websocket: WebSocket? = null
        val request = Request.Builder()
            .url(wsUrl(receiver))
            .header("User-Agent", "GlobalSDR/1.0 (Android marker reader)")
            .get()
            .build()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
                websocket = webSocket
                // Handshake only. connectionproperties asks for capabilities and
                // does not start audio or change tuning.
                webSocket.send(OpenWebRxProtocol.handshakeText())
                webSocket.send(OpenWebRxProtocol.connectionPropertiesJson())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val root = runCatching { JSONObject(text) }.getOrNull() ?: return
                if (root.optString("type") != "bookmarks") return
                val parsed = OpenWebRxProtocol.parseBookmarks(root) ?: return
                if (!result.isCompleted) result.complete(parsed)
                runCatching { webSocket.close(1000, "markers read") }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: okhttp3.Response?) {
                if (!result.isCompleted) result.completeExceptionally(t)
            }
        }
        websocket = client.newWebSocket(request, listener)
        try {
            val bookmarks = withTimeout(5_000L) { result.await() }
            MarkerFetchResult.Success(bookmarks)
        } catch (e: Exception) {
            MarkerFetchResult.Failure(e.message ?: e.javaClass.simpleName)
        } finally {
            websocket?.close(1000, "done")
        }
    }

    private fun wsUrl(receiver: SdrReceiver): String {
        val prefix = if (receiver.url.startsWith("https://", true)) "wss://" else "ws://"
        return "$prefix${receiver.host}:${receiver.port}/ws/"
    }

    companion object {
        /** Human-readable note for the UI when a server cannot contribute. */
        fun unsupportedReason(receiver: SdrReceiver): String = when (receiver.protocol) {
            SdrProtocol.KIWI -> "KiwiSDR heeft geen standaard bookmarklijst"
            SdrProtocol.WEBSDR -> "WebSDR heeft geen bookmarkbericht"
            SdrProtocol.WEB888 -> "Web888 heeft geen OpenWebRX bookmarkbericht"
            else -> "Ondersteund protocol"
        }
    }
}