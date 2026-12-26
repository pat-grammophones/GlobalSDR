/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.diagnostics.SpikeJournal
import com.globalsdr.diagnostics.SystemDiagnostics
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.domain.model.ServerBookmark
import com.globalsdr.domain.model.SpectrumFrame
import com.globalsdr.domain.model.WaterfallFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import android.util.Log
import org.json.JSONObject

class OpenWebRxConnection(
    receiver: SdrReceiver,
    client: OkHttpClient,
) : BaseSdrConnection(receiver, client) {
    private val config = JSONObject()
    private var centerFreq = 0L
    private var startFreq = 0L
    private var sampleRate = 500_000
    private var audioRate = 48_000
    private var started = false
    // Stateful ADPCM decoders: the server splits packets across websocket
    // messages and only some carry a SYNC header, so state must persist.
    private val audioDecoder = OpenWebRxProtocol.AdpcmStreamDecoder()
    private val hdAudioDecoder = OpenWebRxProtocol.AdpcmStreamDecoder()
    // Modes/decoders the server advertised, normalised for ModeSupport.
    private val reportedModeSet = mutableSetOf<String>()
    private fun publishReportedModes() = setReportedModes(reportedModeSet.toSet())
    private val _bookmarks = MutableStateFlow<List<ServerBookmark>>(emptyList())
    val bookmarks: StateFlow<List<ServerBookmark>> = _bookmarks.asStateFlow()

    /**
     * OpenWebRX tunes within [centerFreq] ± [sampleRate]/2; the web client
     * clamps offsets to the same limit, so the app must reject anything wider
     * instead of sending an offset the server silently drops.
     */
    override val tunableRangeHz: ClosedRange<Long>?
        get() = tunableRangeFor(centerFreq, sampleRate.toLong())

    override suspend fun tune(
        frequencyHz: Long,
        mode: DemodMode,
        bandwidthHz: Int,
    ) {
        val range = tunableRangeHz
        val target = if (range != null) {
            frequencyHz.coerceIn(range.start, range.endInclusive)
        } else {
            frequencyHz
        }
        if (target != frequencyHz) {
            android.util.Log.w(
                "Tuning",
                "requested $frequencyHz Hz outside $range, tuning $target Hz instead",
            )
        }
        super.tune(target, mode, bandwidthHz)
    }

    init {
        require(receiver.protocol == SdrProtocol.OPENWEBRX || receiver.protocol == SdrProtocol.FMDX) {
            "OpenWebRxConnection requires an OpenWebRX/FMDX receiver"
        }
    }

    // OpenWebRX serves audio and spectrum on the single /ws/ connection;
    // opening a second socket here yields no spectrum frames.
    override val usesWaterfall: Boolean get() = false

    /**
     * OpenWebRX audio is ADPCM-decoded PCM at the rate we asked for
     * (OWRX_AUDIO_RATE). samp_rate is the IQ rate and must not be used for it.
     */

    override fun tuneBandwidth(mode: DemodMode): Int = when (mode) {
        DemodMode.WFM, DemodMode.FM -> 200_000
        else -> super.tuneBandwidth(mode)
    }

    // Don't present the Kiwi user agent on the OpenWebRX endpoint.
    override val userAgent: String get() = "GlobalSDR/1.0 (Android)"

    override fun audioUrl(ts: Long): String = wsUrl(receiver, "/ws/")
    override fun waterfallUrl(ts: Long): String = wsUrl(receiver, "/ws/")

    override fun sendInitialHandshake() {
        audioSocketOrNull()?.send(OpenWebRxProtocol.handshakeText())
        audioSocketOrNull()?.send(OpenWebRxProtocol.connectionPropertiesJson())
        // OpenWebRX only starts streaming after a dspcontrol "start"; the base
        // connect waits for the first audio frame (ready) before the caller tunes,
        // so sending an initial start here breaks that deadlock. The config
        // handler/tune then retunes to the requested frequency/mode.
        val socket = audioSocketOrNull() ?: return
        val mode = demodMode.value
        val bandwidth = currentBandwidthHz.takeIf { it > 0 } ?: tuneBandwidth(mode)
        val (low, high) = OpenWebRxProtocol.cuts(mode, bandwidth)
        socket.send(OpenWebRxProtocol.dspcontrolJson(0, mode, low, high, "start", squelchOverride ?: -150))
    }

    override fun sendTune(freq: Long, mode: DemodMode, bandwidthHz: Int) {
        val socket = audioSocketOrNull() ?: return
        if (centerFreq == 0L) return
        val offset = (freq - centerFreq).toInt()
        val (low, high) = OpenWebRxProtocol.cuts(mode, bandwidthHz)
        val action = if (started) null else "start"
        // -150 is effectively off; a level is only applied once one has been set.
        val squelch = squelchOverride ?: -150
        socket.send(OpenWebRxProtocol.dspcontrolJson(offset, mode, low, high, action, squelch))
    }

    var squelchOverride: Int? = null
        private set

    override fun setSquelch(level: Int) {
        squelchOverride = level
        val socket = audioSocketOrNull() ?: return
        if (!started || centerFreq == 0L) return
        val offset = (currentFrequency.value - centerFreq).toInt()
        val (low, high) = OpenWebRxProtocol.cuts(demodMode.value, currentBandwidthHz.takeIf { it > 0 } ?: tuneBandwidth(demodMode.value))
        socket.send(OpenWebRxProtocol.dspcontrolJson(offset, demodMode.value, low, high, null, level))
    }

    override fun onBinaryFrame(frame: ByteArray, isWaterfall: Boolean) {
        if (isWaterfall) return
        when (frame.firstOrNull()?.toInt()?.and(0xff)) {
            2 -> {
                val pcm = audioDecoder.decode(frame.copyOfRange(1, frame.size))
                emitPcm(pcm)
                markReady()
            }
            1 -> {
                handleSpectrumFrame(frame)
            }
            3 -> {
                // Secondary FFT: useful for secondary decoders; main waterfall is opcode 1.
                handleSpectrumFrame(frame)
            }
            4 -> {
                // HD audio: stateful ADPCM, packets may lack a SYNC header.
                val pcm = hdAudioDecoder.decode(frame.copyOfRange(1, frame.size))
                emitPcm(pcm)
                markReady()
            }
        }
    }

    override fun onTextFrame(text: String) {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return
        when (root.optString("type")) {
            "config" -> {
                val value = root.optJSONObject("value") ?: root.optJSONObject("config") ?: return
                val keys = value.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (!config.has(key)) config.put(key, value.get(key))
                }
                if (config.optLong("center_freq", 0L) > 0L && !started) {
                    centerFreq = config.optLong("center_freq")
                    startFreq = config.optLong("start_freq", centerFreq)
                    sampleRate = config.optInt("samp_rate", 500_000)
                    audioRate = OpenWebRxProtocol.OWRX_AUDIO_RATE
                    Log.d("AudioRate", "samp_rate=$sampleRate audio=$audioRate")
                    val start = if (startFreq > 0) startFreq else centerFreq
                    val startRange = tunableRangeFor(centerFreq, sampleRate.toLong())
                    val startHz = startRange?.let { start.coerceIn(startRange.start, startRange.endInclusive) } ?: start
                    if (startHz != start) {
                        Log.w("Tuning", "start $start outside $startRange, using $startHz")
                    }
                    setCurrentFrequency(startHz)
                    setDemodMode(OpenWebRxProtocol.parseMode(config.optString("start_mod", "usb")))
                    // Send the "start" action before flipping started, otherwise
                    // the server never begins streaming and only emits a partial frame.
                    sendTune(startHz, demodMode.value, tuneBandwidth(demodMode.value))
                    started = true
                    markReady()
                    updateDecoders()
                }
            }
            "modes" -> {
                val arr = root.optJSONArray("value") ?: return
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.optString("modulation")?.let { m ->
                        reportedModeSet.add(m); publishReportedModes()
                    }
                }
            }
            "bookmarks" -> {
                val parsed = OpenWebRxProtocol.parseBookmarks(root) ?: return
                _bookmarks.value = parsed
                Log.d("Bookmarks", "n=${parsed.size}")
            }
            "features" -> {
                val features = root.optJSONObject("value") ?: return
                val names = mutableListOf<String>()
                listOf("adsb", "ft8", "aprs", "drm", "hfdl", "uas", "sat").forEach { key ->
                    if (features.optBoolean(key, false)) names.add(key.uppercase())
                }
                reportedModeSet.addAll(names); publishReportedModes()
            }
        }
    }

    private fun emitPcm(samples: ShortArray) {
        val bytes = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            val v = samples[i].toInt()
            bytes[i * 2] = v.toByte()
            bytes[i * 2 + 1] = (v shr 8).toByte()
        }
        emitAudio(bytes)
        updateAudioSampleRate(audioRate)
    }

    private fun handleSpectrumFrame(frame: ByteArray) {
        val packets = OpenWebRxProtocol.splitSpectrumFrames(frame)
        if (packets.size > 1) {
            Log.w("Spectrum", "split fused spectrum packet (${frame.size} B) into ${packets.size}")
        }
        for (packet in packets) {
            val bins = OpenWebRxProtocol.decodeSpectrumFrame(packet) ?: continue
            emitSpectrum(bins, packet.size)
        }
    }

    private fun emitSpectrum(samples: ShortArray, packetLength: Int) {
        // OpenWebRX FFT ADPCM: the first COMPRESS_FFT_PAD_N samples are encoder
        // padding. The decoder emits signed centi-dB (observed -6812..-3643 =
        // -68..-36 dB). Preserve the sign and divide by 100 once; do not abs()
        // or treat the raw values as dB, or the waterfall washes out.
        val first = 10
        val frameNumber = nextFrameNumber()
        val now = System.currentTimeMillis()
        if (samples.size <= first) {
            SystemDiagnostics.submit(
                SpikeJournal.FrameInput(
                    frameNumber = frameNumber,
                    timeMs = now,
                    inputOk = false,
                    packetLength = packetLength,
                    decodedSize = samples.size,
                    source = "OPENWEBRX",
                ),
            )
            return
        }
        val centidb = samples.copyOfRange(first, samples.size)
        val span = sampleRate.toLong()
        // The FFT is the receiver's full IQ band, fixed on the receiver centre
        // (config center_freq). Tuning only moves the demodulator by an offset
        // from that centre; verified on this server: with offsets 0, +925 kHz
        // and -925 kHz the strongest bin stayed at the centre bin, so the
        // waterfall content does not move when tuning. Labelling the frame
        // with currentFrequency would shift the whole ruler by the offset and
        // re-centre the display on every tune.
        val center = centerFreq.takeIf { it > 0L } ?: currentFrequency.value
        val start = (center - span / 2).coerceAtLeast(0)
        val bins = ByteArray(centidb.size) { i ->
            WaterfallPalette.dbToByte(OpenWebRxProtocol.centidbToDb(centidb[i])).toByte()
        }
        SystemDiagnostics.submit(
            SpikeJournal.FrameInput(
                frameNumber = frameNumber,
                timeMs = now,
                spectrumBins = centidb,
                spectrumStartHz = start,
                spectrumSpanHz = span,
                waterfallBins = bins,
                waterfallBinsAreDb = true,
                waterfallStartHz = start,
                waterfallSpanHz = span,
                inputOk = true,
                packetLength = packetLength,
                decodedSize = samples.size,
                source = "OPENWEBRX",
            ),
        )
        emitSpectrumFrame(
            SpectrumFrame(
                timestamp = now,
                frequencyStartHz = start,
                frequencySpanHz = span,
                binsCentidB = centidb,
                fftSize = centidb.size,
                frameNumber = frameNumber,
            ),
        )
        emitWaterfall(
            WaterfallFrame(
                timestamp = now,
                frequencyStartHz = start,
                frequencySpanHz = span,
                bins = bins,
                fftSize = bins.size,
                binsAreDb = true,
                frameNumber = frameNumber,
            ),
        )
    }

    private fun updateDecoders() {
        val names = mutableListOf<String>()
        val features = config.optJSONObject("features")
        if (features != null) {
            listOf("adsb", "ft8", "aprs", "drm", "hfdl", "uas", "sat").forEach { key ->
                if (features.optBoolean(key, false)) names.add(key.uppercase())
            }
        }
        val modes = config.optJSONArray("modes")
        if (modes != null) {
            for (i in 0 until modes.length()) {
                modes.optJSONObject(i)?.optString("modulation")?.let { m ->
                    if (m in setOf("ft8", "ft4", "js8", "wspr", "jt9", "aprs")) names.add(m.uppercase())
                }
            }
        }
        reportedModeSet.clear()
            reportedModeSet.addAll(names)
            publishReportedModes()
    }

    private fun wsUrl(receiver: SdrReceiver, path: String): String {
        val prefix = if (receiver.url.startsWith("https://", true)) "wss://" else "ws://"
        return "$prefix${receiver.host}:${receiver.port}$path"
    }

    suspend fun fetchDecoders(): List<String> = withContext(Dispatchers.IO) {
        val scheme = if (receiver.url.startsWith("https://", true)) "https" else "http"
        val url = "$scheme://${receiver.host}:${receiver.port}/status.json"
        runCatching {
            client.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
                if (!response.isSuccessful) return@runCatching emptyList<String>()
                val root = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull()
                    ?: return@runCatching emptyList<String>()
                val names = mutableListOf<String>()
                root.optJSONArray("sdrs")?.let { sdrs ->
                    for (i in 0 until sdrs.length()) {
                        val sdr = sdrs.optJSONObject(i) ?: continue
                        sdr.optJSONArray("profiles")?.let { profiles ->
                            for (j in 0 until profiles.length()) {
                                profiles.optJSONObject(j)?.optString("name")?.let { names.add(it) }
                            }
                        }
                    }
                }
                names.distinct()
            }
        }.getOrDefault(emptyList())
    }
}
