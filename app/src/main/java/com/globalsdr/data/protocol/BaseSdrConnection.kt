/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.ConnectionState
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.domain.model.SpectrumFrame
import com.globalsdr.domain.model.WaterfallFrame
import android.util.Log
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

/**
 * Shared WebSocket/state plumbing. Protocol-specific URLs, handshakes and frame
 * decoders live in subclasses so Web-888 never accidentally uses Kiwi's /ws/kiwi
 * path and WebSDR never pretends to decode a proprietary binary protocol.
 */
abstract class BaseSdrConnection(
    final override val receiver: SdrReceiver,
    protected val client: OkHttpClient,
) : SdrConnection {

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _audio = MutableSharedFlow<ByteArray>(
        replay = 0,
        extraBufferCapacity = 512,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val audioStream: Flow<ByteArray> = _audio.asSharedFlow()

    private val _waterfall = MutableSharedFlow<WaterfallFrame>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val waterfallFrames: Flow<WaterfallFrame> = _waterfall.asSharedFlow()

    private val _spectrum = MutableSharedFlow<SpectrumFrame>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val spectrumFrames: Flow<SpectrumFrame> = _spectrum.asSharedFlow()

    protected fun emitSpectrumFrame(frame: SpectrumFrame) {
        lastFrameAt.set(System.currentTimeMillis())
        _spectrum.tryEmit(frame)
    }

    private val _currentFrequency = MutableStateFlow(89_100_000L)
    override val currentFrequency: StateFlow<Long> = _currentFrequency.asStateFlow()

    private val _demodMode = MutableStateFlow(DemodMode.USB)
    override val demodMode: StateFlow<DemodMode> = _demodMode.asStateFlow()

    /**
     * Modulation names the server advertised (lower-case, normalised by
     * ModeSupport). Empty means the protocol did not report them, in which case
     * the caller falls back to the protocol's conservative defaults.
     */
    private val _reportedModes = MutableStateFlow<Set<String>>(emptySet())
    override val reportedModes: StateFlow<Set<String>> = _reportedModes.asStateFlow()

    protected fun setReportedModes(modes: Set<String>) {
        _reportedModes.value = modes
    }

    private val _audioSampleRate = MutableStateFlow(12_000)
    override val audioSampleRate: StateFlow<Int> = _audioSampleRate.asStateFlow()

    private var audioSocket: WebSocket? = null
    private var waterfallSocket: WebSocket? = null
    private val audioOpened = CompletableDeferred<Unit>()
    private val waterfallOpened = CompletableDeferred<Unit>()
    private var ready = CompletableDeferred<Unit>()
    @Volatile private var closing = false
    private val timestamp = System.currentTimeMillis()
    private val frameCounter = java.util.concurrent.atomic.AtomicLong()
    private val lastFrameAt = java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis())
    private var streamJob: Job? = null

    /** Monotonic frame number shared by spectrum and waterfall frames of one connection. */
    protected fun nextFrameNumber(): Long = frameCounter.incrementAndGet()

    protected open val userAgent: String get() = KiwiProtocol.USER_AGENT
    protected open val usesWaterfall: Boolean get() = true
    protected open val requiresHandshake: Boolean get() = true

    protected abstract fun audioUrl(ts: Long): String
    protected abstract fun waterfallUrl(ts: Long): String
    protected abstract fun sendInitialHandshake()
    protected abstract fun sendTune(freq: Long, mode: DemodMode, bandwidthHz: Int)
    protected abstract fun onBinaryFrame(frame: ByteArray, isWaterfall: Boolean)
    protected abstract fun onTextFrame(text: String)

    /** Called once both sockets are open. Subclasses send protocol-specific text. */
    protected open fun onSocketsOpen() = Unit

    /** Call once the receiver is actually producing audio/spectrum. */
    protected fun markReady() {
        lastFrameAt.set(System.currentTimeMillis())
        if (!ready.isCompleted) ready.complete(Unit)
    }

    protected fun failWith(error: Exception) {
        if (!closing) {
            _connectionState.value = ConnectionState.ERROR
            ready.completeExceptionally(error)
        }
    }

    private fun request(url: String): Request = Request.Builder()
        .url(url)
        .header("User-Agent", userAgent)
        .build()

    private fun listener(isWaterfall: Boolean) = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (!isWaterfall) audioOpened.complete(Unit) else waterfallOpened.complete(Unit)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            onTextFrame(text)
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            onBinaryFrame(bytes.toByteArray(), isWaterfall)
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (!closing) {
                _connectionState.value = ConnectionState.ERROR
                ready.completeExceptionally(t)
            }
        }
    }

    override suspend fun connect() {
        _connectionState.value = ConnectionState.CONNECTING
        Log.d("GlobalSDR", "connect ${receiver.host}:${receiver.port} url=${audioUrl(System.currentTimeMillis())} protocol=${receiver.protocol}")
        closing = false
        ready = CompletableDeferred()
        audioOpened.cancel()
        waterfallOpened.cancel()
        streamJob = startStreamWatchdog()
        val audioOpen = CompletableDeferred<Unit>()
        val waterOpen = CompletableDeferred<Unit>()
        // Replace the listener deferreds by using the fields above through a
        // second pair: the listener closures below reference these locals.
        val audioListener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { audioOpen.complete(Unit) }
            override fun onMessage(webSocket: WebSocket, text: String) { onTextFrame(text) }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) { onBinaryFrame(bytes.toByteArray(), false) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w("GlobalSDR", "WS failure: $t code=${response?.code} msg=${response?.message}")
                if (!closing) {
                    _connectionState.value = ConnectionState.ERROR
                    ready.completeExceptionally(t)
                }
            }
        }
        val waterListener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { waterOpen.complete(Unit) }
            override fun onMessage(webSocket: WebSocket, text: String) { onTextFrame(text) }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) { onBinaryFrame(bytes.toByteArray(), true) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w("GlobalSDR", "WS failure: $t code=${response?.code} msg=${response?.message}")
                if (!closing) {
                    _connectionState.value = ConnectionState.ERROR
                    ready.completeExceptionally(t)
                }
            }
        }

        try {
            audioSocket = client.newWebSocket(request(audioUrl(timestamp)), audioListener)
            if (usesWaterfall) {
                waterfallSocket = client.newWebSocket(request(waterfallUrl(timestamp)), waterListener)
            }

            withTimeout(10_000) {
                audioOpen.await()
                if (usesWaterfall) waterOpen.await()
            }

            onSocketsOpen()
            if (requiresHandshake) sendInitialHandshake()

            withTimeout(5_000) { ready.await() }
            _connectionState.value = ConnectionState.STREAMING
        } catch (e: Exception) {
            Log.w("GlobalSDR", "connect failed: $e")
            if (!closing) {
                _connectionState.value = ConnectionState.ERROR
                ready.completeExceptionally(e)
            }
            closeSockets()
            throw e
        }
    }

    override suspend fun disconnect() {
        closing = true
        streamJob?.cancel()
        streamJob = null
        closeSockets()
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    override suspend fun tune(
        frequencyHz: Long,
        mode: DemodMode,
        bandwidthHz: Int,
    ) {
        // The UI can still send tunes while a dropped stream reconnects; the
        // reconnect resends the current tuning, so ignore them here.
        if (_connectionState.value != ConnectionState.STREAMING) return
        _currentFrequency.value = frequencyHz
        _demodMode.value = mode
        val bw = bandwidthHz.takeIf { it > 0 } ?: tuneBandwidth(mode)
        currentBandwidthHz = bw
        sendTune(frequencyHz, mode, bw)
    }

    /** Bandwidth last sent to the server; keeps squelch updates on the same cuts. */
    protected var currentBandwidthHz: Int = 0

    protected open fun tuneBandwidth(mode: DemodMode): Int = when (mode) {
        DemodMode.NFM -> 12_500
        else -> 3_000
    }

    override suspend fun setBandwidth(hz: Int) {
        if (_connectionState.value != ConnectionState.STREAMING) return
        currentBandwidthHz = hz
        sendTune(_currentFrequency.value, _demodMode.value, hz)
    }

    override suspend fun setVolume(percent: Int) {
        // Volume is applied by the audio/ExoPlayer layer; protocol has no volume.
    }

    private fun closeSockets() {
        audioSocket?.close(1000, "disconnect")
        waterfallSocket?.close(1000, "disconnect")
        audioSocket = null
        waterfallSocket = null
    }

    /**
     * Liveness threshold for a stream: a connection whose socket is open but
     * silent for longer than the stall window is considered dead.
     */
    internal object StreamWatchdog {
        const val POLL_MS = 5_000L
        const val STALL_MS = 20_000L

        fun isStale(lastFrameAt: Long, now: Long, stallMs: Long = STALL_MS): Boolean =
            now - lastFrameAt > stallMs
    }

    /**
     * Detects a half-open stream: if the socket stays open but no audio or
     * spectrum frame arrives for [StreamWatchdog.STALL_MS], fail the connection
     * so the caller can reconnect instead of showing a frozen, silent receiver.
     */
    private fun startStreamWatchdog(): Job {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        return scope.launch {
            while (isActive) {
                delay(StreamWatchdog.POLL_MS)
                if (!closing && StreamWatchdog.isStale(lastFrameAt.get(), System.currentTimeMillis())) {
                    Log.w("Stream", "no frames for ${StreamWatchdog.STALL_MS / 1000}s, failing connection")
                    failWith(IOException("Stream stalled"))
                    closeSockets()
                    return@launch
                }
            }
        }
    }

    protected fun emitAudio(bytes: ByteArray) {
        lastFrameAt.set(System.currentTimeMillis())
        _audio.tryEmit(bytes)
    }

    protected fun emitWaterfall(frame: WaterfallFrame) {
        lastFrameAt.set(System.currentTimeMillis())
        _waterfall.tryEmit(frame)
    }

    protected fun audioSocketOrNull(): WebSocket? = audioSocket
    protected fun waterfallSocketOrNull(): WebSocket? = waterfallSocket
    protected fun setCurrentFrequency(value: Long) {
        _currentFrequency.value = value
    }

    protected fun setDemodMode(mode: DemodMode) {
        _demodMode.value = mode
    }

    protected fun updateAudioSampleRate(rate: Int) {
        if (rate > 0) _audioSampleRate.value = rate
    }
}
