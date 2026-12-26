/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import android.util.Log
import com.globalsdr.BuildConfig
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.FilterBandwidth
import com.globalsdr.domain.model.ServerBookmark
import kotlin.math.abs
import kotlin.math.roundToInt
import org.json.JSONObject

object OpenWebRxProtocol {
    /** Audio rate the app asks OpenWebRX for; decoded audio is always this rate. */
    const val OWRX_AUDIO_RATE = 48_000

    fun parseMode(value: String): DemodMode = when (value.lowercase()) {
        "am" -> DemodMode.AM
        "lsb" -> DemodMode.LSB
        "usb" -> DemodMode.USB
        "cw" -> DemodMode.CW
        "nfm" -> DemodMode.NFM
        "fm" -> DemodMode.FM
        "wfm" -> DemodMode.WFM
        "sam" -> DemodMode.SAM
        "bcmf" -> DemodMode.BCFM
        "iq" -> DemodMode.IQ
        "dmr" -> DemodMode.DMR
        "dstar" -> DemodMode.DSTAR
        "nxdn" -> DemodMode.NXDN
        "ysf" -> DemodMode.YSF
        "fusion" -> DemodMode.FUSION
        "p25" -> DemodMode.P25
        "dab" -> DemodMode.DAB
        "hdr" -> DemodMode.HDR
        "psk" -> DemodMode.PSK
        "rtty" -> DemodMode.RTTY
        "ft8" -> DemodMode.FT8
        "ft4" -> DemodMode.FT4
        "js8" -> DemodMode.JS8
        "wspr" -> DemodMode.WSPR
        "jt9" -> DemodMode.JT9
        "aprs" -> DemodMode.APRS
        "wins" -> DemodMode.WINS
        else -> DemodMode.USB
    }

    /** Best-effort mode for a raw server string; the raw string is preserved by callers. */
    fun parseModeOrUnknown(value: String): DemodMode = parseMode(value)

    /**
     * Parses the server's {"type":"bookmarks","value":[...]} payload.
     * Returns null when the payload is not a bookmarks array so the caller can
     * ignore it; individual entries without a usable frequency/name are skipped.
     */
    fun parseBookmarks(root: JSONObject): List<ServerBookmark>? {
        val arr = root.optJSONArray("value") ?: return null
        val out = ArrayList<ServerBookmark>(arr.length())
        for (i in 0 until arr.length()) {
            val b = arr.optJSONObject(i) ?: continue
            val freq = b.optLong("frequency", 0L)
            if (freq <= 0L) continue
            val rawMod = b.optString("modulation", "").trim()
            val name = b.optString("name").ifEmpty { b.optString("description") }
            if (name.isEmpty()) continue
            out.add(
                ServerBookmark(
                    frequencyHz = freq,
                    modulation = parseMode(rawMod),
                    name = name,
                    description = b.optString("description"),
                    underlying = b.optString("underlying"),
                    scannable = b.optBoolean("scannable", false),
                    modulationRaw = rawMod,
                ),
            )
        }
        return out
    }

    private val imaIndexTable = intArrayOf(
        -1, -1, -1, -1, 2, 4, 6, 8, -1, -1, -1, -1, 2, 4, 6, 8,
    )
    private val imaStepTable = intArrayOf(
        7, 8, 9, 10, 11, 12, 13, 14, 16, 17,
        19, 21, 23, 25, 28, 31, 34, 37, 41, 45,
        50, 55, 60, 66, 73, 80, 88, 97, 107, 118,
        130, 143, 157, 173, 190, 209, 230, 253, 279, 307,
        337, 371, 408, 449, 494, 544, 598, 658, 724, 796,
        876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066,
        2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358,
        5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899,
        15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767,
    )

    /** Task/v1 control message shape. */
    fun connectionJson(freq: Long, mode: DemodMode, bandwidth: Int): String = JSONObject()
        .put("type", "connection")
        .put(
            "params",
            JSONObject()
                .put("frequency", freq)
                .put("modulation", mode.name.lowercase())
                .put("bandwidth", bandwidth),
        )
        .toString()

    fun dspcontrolJson(
        offsetFreq: Int,
        mode: DemodMode,
        lowCut: Int,
        highCut: Int,
        action: String? = null,
        squelchLevel: Int = 0,
    ): String {
        val params = JSONObject()
            .put("offset_freq", offsetFreq)
            .put("mod", mode.name.lowercase())
            .put("low_cut", lowCut)
            .put("high_cut", highCut)
            .put("squelch_level", squelchLevel)
        val builder = JSONObject().put("type", "dspcontrol").put("params", params)
        if (action != null) builder.put("action", action)
        return builder.toString()
    }

    fun handshakeText(): String = "SERVER DE CLIENT client=GlobalSDR type=receiver"

    fun connectionPropertiesJson(): String = JSONObject()
        .put("type", "connectionproperties")
        .put(
            "params",
            JSONObject()
                .put("output_rate", OWRX_AUDIO_RATE)
                .put("hd_output_rate", OWRX_AUDIO_RATE),
        )
        .toString()

    fun parseAudioJson(json: String): ByteArray? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        if (root.optString("type") != "audio") return null
        val encoded = root.optString("audio", "").ifEmpty { root.optString("data", "") }
        if (encoded.isEmpty()) return null
        return runCatching { android.util.Base64.decode(encoded, android.util.Base64.DEFAULT) }.getOrNull()
    }

    fun parseSpectrumJson(json: String): Pair<ByteArray, Int>? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        if (root.optString("type") != "spectrum") return null
        val encoded = root.optString("data", "").ifEmpty { root.optString("spectrum", "") }
        if (encoded.isEmpty()) return null
        val bins = runCatching { android.util.Base64.decode(encoded, android.util.Base64.DEFAULT) }.getOrNull() ?: return null
        val fft = if (root.has("fft_size")) root.optInt("fft_size") else bins.size
        return bins to fft
    }

    fun cuts(mode: DemodMode, bandwidthHz: Int): Pair<Int, Int> {
        // Symmetric around the centre: the two display boundaries and the DSP
        // cuts always describe the same passband. A zero/absent value uses the
        // mode default; the value is clamped to the backend range.
        val bw = FilterBandwidth.clamp(bandwidthHz.takeIf { it > 0 } ?: FilterBandwidth.defaultFor(mode))
        val half = bw / 2
        return -half to half
    }

    /**
     * Stateful IMA ADPCM decoder matching the OpenWebRX web client: every
     * 1001 bytes a "SYNC" header carries a 4-bit step index (int16 LE) and a
     * predictor (int16 LE), then 1001 bytes of nibbles follow (1009-byte
     * block). Packets can be split across WebSocket messages, so the phase/
     * state is carried here.
     */
    class AdpcmStreamDecoder {
        var stepIndex = 0
        var predictor = 0
        var blockCount = 0
        var driftCount = 0

        private var phase = 0 // 0 = search SYNC, 1 = read 4-byte header, 2 = decode packet
        private var syncMatch = 0
        private var header = ByteArray(4)
        private var headerIndex = 0
        private var syncCounter = 0

        fun decode(data: ByteArray): ShortArray {
            val out = ShortArray(data.size * 2)
            var oi = 0
            for (b in data) {
                val v = b.toInt() and 0xff
                when (phase) {
                    0 -> {
                        if (v == (SYNC[syncMatch].toInt() and 0xff)) {
                            if (++syncMatch == 4) { phase = 1; headerIndex = 0 }
                        } else {
                            syncMatch = if (v == (SYNC[0].toInt() and 0xff)) 1 else 0
                        }
                    }
                    1 -> {
                        header[headerIndex++] = b
                        if (headerIndex == 4) {
                            val hdrStep = (header[0].toInt() and 0xff or (header[1].toInt() shl 8))
                                .toShort().toInt().coerceIn(0, 88)
                            val hdrPred = (header[2].toInt() and 0xff or (header[3].toInt() shl 8))
                                .toShort().toInt()
                            blockCount++
                            if (BuildConfig.DEBUG &&
                                (abs(predictor - hdrPred) > 64 || abs(stepIndex - hdrStep) > 1)
                            ) {
                                driftCount++
                                Log.w("AdpcmSync", "state drift: pred=$predictor/$hdrPred step=$stepIndex/$hdrStep")
                            }
                            stepIndex = hdrStep
                            predictor = hdrPred
                            syncCounter = PACKET_BYTES
                            phase = 2
                        }
                    }
                    else -> {
                        // Low nibble is the earlier sample. No per-byte allocation here.
                        val first = decodeNibble(v and 0x0f)
                        val second = decodeNibble(v shr 4)
                        if (oi < out.size) out[oi++] = first
                        if (oi < out.size) out[oi++] = second
                        if (--syncCounter == 0) { phase = 0; syncMatch = 0 }
                    }
                }
            }
            return out.copyOf(oi)
        }

        /**
         * One IMA ADPCM step. The difference uses the step for the CURRENT
         * stepIndex; the index is updated afterwards (standard IMA / OpenWebRX).
         */
        private fun decodeNibble(nibble: Int): Short {
            val step = imaStepTable[stepIndex]
            var diff = step shr 3
            if (nibble and 1 != 0) diff += step shr 2
            if (nibble and 2 != 0) diff += step shr 1
            if (nibble and 4 != 0) diff += step
            if (nibble and 8 != 0) diff = -diff
            predictor = (predictor + diff).coerceIn(-32768, 32767)
            stepIndex = (stepIndex + imaIndexTable[nibble]).coerceIn(0, 88)
            return predictor.toShort()
        }

        private companion object {
            val SYNC = byteArrayOf(0x53, 0x59, 0x4e, 0x43) // "SYNC"
            const val PACKET_BYTES = 1001 // 1001 ADPCM bytes after the 8-byte SYNC+header (1009-byte block)
        }
    }

    /**
     * Decode OpenWebRX IMA ADPCM. hasSync=true expects "SYNC" + 4-byte LE
     * step/predictor + nibble-packed samples. hasSync=false with skipHeader=4
     * handles the spectrum opcode's 4-byte step/predictor header.
     */
    fun decodeAdpcm(data: ByteArray, hasSync: Boolean, skipHeader: Int = 0): ShortArray {
        var pos = 0
        var stepIndex = 0
        var predictor = 0

        if (hasSync) {
            var sync = -1
            var i = 0
            while (i + 4 <= data.size) {
                if (data[i] == 'S'.code.toByte() &&
                    data[i + 1] == 'Y'.code.toByte() &&
                    data[i + 2] == 'N'.code.toByte() &&
                    data[i + 3] == 'C'.code.toByte()
                ) {
                    sync = i
                    break
                }
                i++
            }
            if (sync >= 0 && sync + 12 <= data.size) {
                stepIndex = readLeInt(data, sync + 4).coerceIn(0, 88)
                predictor = readLeShort(data, sync + 8)
                pos = sync + 12
            } else {
                pos = 0
            }
        } else {
            pos = skipHeader.coerceAtMost(data.size)
        }

        val out = ShortArray(data.size * 2)
        var oi = 0
        while (pos + 1 < data.size) {
            val b = data[pos].toInt() and 0xff
            for (nibble in intArrayOf(b and 0x0f, b shr 4)) {
                val step = imaStepTable[stepIndex]
                var diff = step / 8
                if (nibble and 1 != 0) diff += step / 4
                if (nibble and 2 != 0) diff += step / 2
                if (nibble and 4 != 0) diff += step
                if (nibble and 8 != 0) diff = -diff
                predictor = (predictor + diff).coerceIn(-32768, 32767)
                stepIndex = (stepIndex + imaIndexTable[nibble]).coerceIn(0, 88)
                if (oi < out.size) out[oi++] = predictor.toShort()
            }
            pos++
        }
        return out.copyOf(oi)
    }

    fun decodeAudioFrame(frame: ByteArray): ShortArray? {
        if (frame.isEmpty() || (frame[0].toInt() and 0xff) != 2) return null
        return decodeAdpcm(frame.copyOfRange(1, frame.size), hasSync = true)
    }

    /**
     * One OpenWebRX spectrum packet: 1 opcode byte plus 4101 ADPCM bytes, which
     * decode to 8202 samples (8192 bins minus the 10-sample encoder pad).
     */
    const val SPECTRUM_PACKET_BYTES = 4102

    /**
     * OpenWebRX occasionally coalesces two spectrum packets into one WebSocket
     * message and drops the second opcode byte, so the frame is one byte short of
     * two full packets (8203 instead of 8204). Split it back into two packets:
     * decoding the concatenation as one FFT yields a bogus 16394-bin spectrum that
     * shows up as garbage spikes. A frame that already carries both opcodes
     * (8204 bytes) is split the same way.
     */
    fun splitSpectrumFrames(frame: ByteArray): List<ByteArray> {
        if (frame.isEmpty()) return listOf(frame)
        val opcode = frame[0].toInt() and 0xff
        if (opcode != 1 && opcode != 3) return listOf(frame)
        return when (frame.size) {
            SPECTRUM_PACKET_BYTES * 2 - 1 -> {
                // Second opcode lost: the second packet starts at its first data byte.
                listOf(
                    frame.copyOf(SPECTRUM_PACKET_BYTES),
                    byteArrayOf(opcode.toByte()) + frame.copyOfRange(SPECTRUM_PACKET_BYTES, frame.size),
                )
            }
            SPECTRUM_PACKET_BYTES * 2 -> {
                listOf(
                    frame.copyOf(SPECTRUM_PACKET_BYTES),
                    frame.copyOfRange(SPECTRUM_PACKET_BYTES, frame.size),
                )
            }
            else -> listOf(frame)
        }
    }

    fun decodeSpectrumFrame(frame: ByteArray): ShortArray? {
        if (frame.isEmpty() || (frame[0].toInt() and 0xff) != 1) return null
        val data = frame.copyOfRange(1, frame.size)
        val out = ShortArray(data.size * 2)
        var index = 0
        var predictor = 0
        var i = 0
        for (b in data) {
            val value = b.toInt() and 0xff
            for (nibble in intArrayOf(value and 0x0f, value shr 4)) {
                val step = fftStepSizeTable[index]
                var difference = step shr 3
                if (nibble and 1 != 0) difference += step shr 2
                if (nibble and 2 != 0) difference += step shr 1
                if (nibble and 4 != 0) difference += step
                if (nibble and 8 != 0) difference = -difference
                predictor += difference
                predictor = predictor.coerceIn(-32768, 32767)
                index = (index + fftIndexAdjustTable[nibble]).coerceIn(0, 88)
                out[i++] = predictor.toShort()
            }
        }
        return out
    }

    /** Waterfall dB window: -70 dB at the weakest/navy end, -45 dB at the strongest/yellow end. */
    internal const val WATERFALL_DB_MIN = -70f
    internal const val WATERFALL_DB_MAX = -45f

    /**
     * Map signed dB to a waterfall byte: weakest (near [WATERFALL_DB_MIN])
     * is 0 (deep navy), strongest (near [WATERFALL_DB_MAX]) is 255 (yellow).
     */
    internal fun dbToBin(db: Float): Int {
        val t = ((db - WATERFALL_DB_MIN) / (WATERFALL_DB_MAX - WATERFALL_DB_MIN)).coerceIn(0f, 1f)
        return (t * 255f).roundToInt().coerceIn(0, 255)
    }

    /** FFT samples are signed centi-dB (e.g. -6812 = -68.12 dB); convert before display. */
    internal fun centidbToDb(centidb: Short): Float = centidb / 100f

    private val fftStepSizeTable = intArrayOf(
        7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66,
        73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408,
        449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066,
        2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630,
        9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794,
        32767,
    )

    private val fftIndexAdjustTable = intArrayOf(
        -1, -1, -1, -1, 2, 4, 6, 8, -1, -1, -1, -1, 2, 4, 6, 8,
    )

    private fun readLeInt(data: ByteArray, offset: Int): Int {
        return data[offset].toInt() or
            (data[offset + 1].toInt() shl 8) or
            (data[offset + 2].toInt() shl 16) or
            (data[offset + 3].toInt() shl 24)
    }

    private fun readLeShort(data: ByteArray, offset: Int): Int {
        val v = data[offset].toInt() or (data[offset + 1].toInt() shl 8)
        return if (v and 0x8000 != 0) v - 0x10000 else v
    }
}
