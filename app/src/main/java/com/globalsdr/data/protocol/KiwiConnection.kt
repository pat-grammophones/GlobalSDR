/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.diagnostics.SpikeJournal
import com.globalsdr.diagnostics.SystemDiagnostics
import com.globalsdr.domain.model.WaterfallFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

open class KiwiConnection(
    receiver: SdrReceiver,
    client: OkHttpClient,
) : BaseSdrConnection(receiver, client) {

    @Volatile private var setupSent = false
    private var audioRate = 12_000
    private var serverBandwidthHz = 30_000_000L
    private val keepaliveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var keepaliveJob: Job? = null

    init {
        // Kiwi's demodulator handles these; anything else is rejected by the
        // server, so they are the only modes offered for a Kiwi connection.
        setReportedModes(setOf("am", "fm", "nfm", "usb", "lsb", "cw"))
    }

    override suspend fun disconnect() {
        keepaliveJob?.cancel()
        super.disconnect()
    }

    override fun audioUrl(ts: Long): String = wsUrl(receiver, "/ws/kiwi/$ts/SND")

    override fun waterfallUrl(ts: Long): String = wsUrl(receiver, "/ws/kiwi/$ts/W/F")

    override fun sendInitialHandshake() {
        // Kiwi requires text SET commands, not JSON. The JSON form is retained
        // in KiwiProtocol.tuneJson for protocol diagnostics/tests.
        audioSocketOrNull()?.send(KiwiProtocol.authCommand())
        waterfallSocketOrNull()?.send(KiwiProtocol.authCommand())
    }

    override fun sendTune(freq: Long, mode: DemodMode, bandwidthHz: Int) {
        audioSocketOrNull()?.send(KiwiProtocol.tuneCommand(freq, mode, bandwidthHz))
    }

    override fun tuneBandwidth(mode: DemodMode): Int = when (mode) {
        DemodMode.WFM -> 200_000
        else -> super.tuneBandwidth(mode)
    }

    override fun onBinaryFrame(frame: ByteArray, isWaterfall: Boolean) {
        if (isWaterfall) {
            val wf = KiwiProtocol.parseWaterfallFrame(frame) ?: return
            val frameNumber = nextFrameNumber()
            val now = System.currentTimeMillis()
            // At zoom 0 the row covers the receiver's whole band, starting at 0 Hz.
            val startHz = 0L
            val spanHz = serverBandwidthHz
            emitWaterfall(
                WaterfallFrame(
                    timestamp = now,
                    frequencyStartHz = startHz,
                    frequencySpanHz = spanHz,
                    bins = wf.bins,
                    fftSize = wf.fftSize,
                    frameNumber = frameNumber,
                ),
            )
            // Kiwi has no separate spectrum stream: the spectrum view draws this
            // same waterfall row, so submit it as the effective spectrum.
            SystemDiagnostics.submit(
                SpikeJournal.FrameInput(
                    frameNumber = frameNumber,
                    timeMs = now,
                    waterfallBins = wf.bins,
                    waterfallBinsAreDb = false,
                    waterfallStartHz = startHz,
                    waterfallSpanHz = spanHz,
                    inputOk = true,
                    packetLength = frame.size,
                    decodedSize = wf.bins.size,
                    source = "KIWI",
                    fallbackSpectrum = true,
                ),
            )
            return
        }

        val msg = KiwiProtocol.parseMsg(frame)
        if (msg != null) {
            handleMessage(msg)
            return
        }

        val audio = KiwiProtocol.parseAudioFrame(frame) ?: return
        if (audio.compressed) {
            // Kiwi ADPCM is not decoded in v1; skip this frame rather than emit noise.
            return
        }
        val pcm = KiwiProtocol.pcmBigEndianToLittleEndian(audio.pcm)
        emitAudio(pcm)
        markReady()
    }

    override fun onTextFrame(text: String) {
        // Kiwi sends MSG as binary in current firmware; accept text MSG too.
        val msg = KiwiProtocol.parseMsg(text.toByteArray(Charsets.UTF_8)) ?: return
        handleMessage(msg)
    }

    private fun handleMessage(msg: Map<String, String>) {
        val badp = msg["badp"]?.toIntOrNull()
        if (badp != null && badp != 0) {
            failWith(IllegalStateException("Kiwi authentication refused (badp=$badp)"))
            return
        }
        val tooBusy = msg["too_busy"]?.toIntOrNull()
        if (tooBusy != null && tooBusy > 0) {
            failWith(IllegalStateException("Kiwi receiver is full (too_busy=$tooBusy)"))
            return
        }
        if (msg.containsKey("down")) {
            failWith(IllegalStateException("Kiwi receiver is down"))
            return
        }

        msg["bandwidth"]?.toLongOrNull()?.let { if (it > 0) serverBandwidthHz = it }
        msg["sample_rate"]?.toDoubleOrNull()?.let { updateAudioSampleRate(it.toInt()) }
        msg["audio_rate"]?.toIntOrNull()?.let {
            audioRate = it
            updateAudioSampleRate(it)
        }

        val cfgLoaded = msg["cfg_loaded"] != null || msg["wf_setup"] != null
        if (cfgLoaded && !setupSent) {
            setupSent = true
            val rate = audioRate.takeIf { it > 0 } ?: 12_000
            audioSocketOrNull()?.let { socket ->
                KiwiProtocol.audioSetupCommands(rate, currentFrequency.value, demodMode.value, 3_000)
                    .forEach(socket::send)
            }
            waterfallSocketOrNull()?.let { socket ->
                KiwiProtocol.waterfallCommands(currentFrequency.value).forEach(socket::send)
            }
            startKeepalive()
        }
    }

    /** Kiwi servers drop clients that stop sending keepalives. */
    private fun startKeepalive() {
        keepaliveJob?.cancel()
        keepaliveJob = keepaliveScope.launch {
            while (isActive) {
                delay(5_000)
                val audio = audioSocketOrNull() ?: break
                audio.send("SET keepalive")
                waterfallSocketOrNull()?.send("SET keepalive")
            }
        }
    }

    private fun wsUrl(receiver: SdrReceiver, path: String): String {
        val prefix = if (receiver.url.startsWith("https://", true)) "wss://" else "ws://"
        return "$prefix${receiver.host}:${receiver.port}$path"
    }
}
