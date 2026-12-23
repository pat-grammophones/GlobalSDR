/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.diagnostics

import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * Observational spike journal. Records spectrum/waterfall spikes and keeps a
 * bounded log plus in-memory statistics. It never alters the audio, the gain,
 * the filter or the displayed spectrum.
 *
 * One [FrameInput] is the decoder output for one receiver frame: the spectrum
 * bins (signed centi-dB) and/or the waterfall bins (bytes). When a spectrum is
 * present it is the effective spectrum; otherwise the waterfall can serve as
 * the spectrum (Kiwi fallback) when [FrameInput.fallbackSpectrum] is set.
 */
class SpikeJournal(
    private val sink: LogSink,
    private val config: Config = Config(),
) {
    data class Config(
        val thresholdDb: Float = 20f,
        val radius: Int = 6,
        val maxLogBytes: Int = 256 * 1024,
        val maxClosedEpisodes: Int = 500,
        val maxRecentFrames: Int = 256,
        val binTolerance: Int = 2,
        val closeAfterMs: Long = 2_000,
        val bandCount: Int = 20,
    )

    interface LogSink {
        fun write(line: String)
        fun size(): Long
        fun rotate()
        fun clear()
    }

    /** Bounded file sink: rotates the current log to *.previous before it exceeds maxBytes. */
    class FileLogSink(file: File, private val maxBytes: Int) : LogSink {
        private val lock = Any()
        private val current: File = file.also { it.parentFile?.mkdirs() }
        private val previous: File = File(current.parentFile, current.name + ".previous")

        override fun write(line: String) {
            synchronized(lock) {
                if (current.length() + line.length + 1 > maxBytes) rotateLocked()
                current.appendText(line + "\n")
            }
        }

        override fun size(): Long = synchronized(lock) { current.length() }

        override fun rotate() {
            synchronized(lock) { rotateLocked() }
        }

        override fun clear() {
            synchronized(lock) {
                current.delete()
                previous.delete()
            }
        }

        private fun rotateLocked() {
            // Preserve the old log as *.previous and start a fresh current file.
            if (previous.exists()) previous.delete()
            if (current.exists()) current.renameTo(previous)
        }
    }

    data class FrameInput(
        val frameNumber: Long,
        val timeMs: Long,
        val spectrumBins: ShortArray? = null,
        val spectrumStartHz: Long = 0L,
        val spectrumSpanHz: Long = 0L,
        val waterfallBins: ByteArray? = null,
        val waterfallBinsAreDb: Boolean = false,
        val waterfallStartHz: Long = 0L,
        val waterfallSpanHz: Long = 0L,
        val inputOk: Boolean = true,
        val packetLength: Int = 0,
        val decodedSize: Int = 0,
        val source: String = "OPENWEBRX",
        val fallbackSpectrum: Boolean = false,
    )

    data class Snapshot(
        val enabled: Boolean,
        val framesAnalyzed: Long,
        val spectrumFrames: Long,
        val waterfallFrames: Long,
        val invalidInputs: Long,
        val renderObserved: Long,
        val renderMismatches: Long,
        val episodesClosed: Int,
        val episodesOpen: Int,
        val logBytes: Long,
    )

    private data class Episode(
        val bin: Int,
        val firstFrame: Long,
        var lastFrame: Long,
        val firstTimeMs: Long,
        var lastTimeMs: Long,
        var peak: Float,
        var median: Float,
        var freqHz: Float,
        var widthBins: Int,
        var inWaterfall: Boolean,
        var fftPresent: Boolean,
        var origin: String,
        var source: String,
    )

    private data class FrameSpikes(
        val frameNumber: Long,
        val effectiveSpikes: List<SpikeDetector.Candidate>,
        val effectiveCount: Int,
        val effectiveStartHz: Long,
        val effectiveSpanHz: Long,
        val effectiveIsWaterfall: Boolean,
        val waterfallSpikes: List<SpikeDetector.Candidate>,
        val waterfallCount: Int,
        val waterfallStartHz: Long,
        val waterfallSpanHz: Long,
    )

    private val lock = Any()
    private val open = LinkedHashMap<Long, Episode>()
    private val closed = ArrayList<Episode>()
    private val recent = HashMap<Long, FrameSpikes>()
    private val drawnFrames = HashSet<Long>()

    private var enabled = true
    private var framesAnalyzed = 0L
    private var spectrumFrames = 0L
    private var waterfallFrames = 0L
    private var invalidInputs = 0L
    private var renderObserved = 0L
    private var renderMismatches = 0L
    private var waterfallOnlyEvents = 0L
    private var lastStartHz = 0L
    private var lastSpanHz = 0L

    fun isEnabled(): Boolean = synchronized(lock) { enabled }

    fun enable(value: Boolean) {
        synchronized(lock) {
            enabled = value
            if (!value) {
                open.clear()
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            open.clear()
            closed.clear()
            recent.clear()
            drawnFrames.clear()
            framesAnalyzed = 0
            spectrumFrames = 0
            waterfallFrames = 0
            invalidInputs = 0
            renderObserved = 0
            renderMismatches = 0
            waterfallOnlyEvents = 0
            lastStartHz = 0
            lastSpanHz = 0
            sink.clear()
        }
    }

    fun add(input: FrameInput) {
        if (!enabled) return
        synchronized(lock) {
            framesAnalyzed++
            if (input.spectrumSpanHz > 0) {
                lastStartHz = input.spectrumStartHz
                lastSpanHz = input.spectrumSpanHz
            }
            if (input.spectrumBins != null) spectrumFrames++
            if (input.waterfallBins != null) waterfallFrames++

            if (!input.inputOk || input.decodedSize <= 0) {
                invalidInputs++
                write(
                    line(
                        input.timeMs, input.frameNumber, "INPUT", "INPUT", 0f, 0f, 0f, 0,
                        0, 0, false, 0, 0, "incomplete_or_invalid packet=${input.packetLength} decoded=${input.decodedSize}",
                        input,
                    ),
                )
            }

            val specDb = input.spectrumBins?.let { spectrumToDb(it) }
            val wfDb = input.waterfallBins?.let { waterfallToDb(it, input.waterfallBinsAreDb) }

            val effective: FloatArray?
            val effectiveIsWaterfall: Boolean
            val effectiveLabel: String
            if (specDb != null) {
                effective = specDb
                effectiveIsWaterfall = false
                effectiveLabel = "FFT"
            } else if (input.fallbackSpectrum && wfDb != null) {
                effective = wfDb
                effectiveIsWaterfall = true
                effectiveLabel = "WATERFALL"
            } else {
                effective = null
                effectiveIsWaterfall = false
                effectiveLabel = "NONE"
            }

            val effectiveSpikes = effective?.let { SpikeDetector.detect(it, config.thresholdDb, config.radius) } ?: emptyList()
            val wfForCorrelation = if (effectiveIsWaterfall) null else wfDb
            val waterfallSpikes = wfForCorrelation?.let { SpikeDetector.detect(it, config.thresholdDb, config.radius) } ?: emptyList()

            val effectiveCount = effective?.size ?: 0
            val effectiveStart = if (specDb != null) input.spectrumStartHz else input.waterfallStartHz
            val effectiveSpan = if (specDb != null) input.spectrumSpanHz else input.waterfallSpanHz
            val waterfallCount = wfDb?.size ?: 0

            val matched = HashSet<Long>()
            val now = input.timeMs

            for (spike in effectiveSpikes) {
                val freq = binFrequency(spike.peakBin, effectiveCount, effectiveStart, effectiveSpan)
                val spikeRange = frequencyRange(spike, effectiveCount, effectiveStart, effectiveSpan)
                val inWaterfall = if (effectiveIsWaterfall) true else waterfallSpikes.any { rangeOverlap(spikeRange, frequencyRange(it, waterfallCount, input.waterfallStartHz, input.waterfallSpanHz)) }
                val key = spike.peakBin.toLong()
                val existing = open[key]
                val continues = existing != null &&
                    now - existing.lastTimeMs <= 5_000 &&
                    abs(existing.bin - spike.peakBin) <= config.binTolerance

                if (continues && existing != null) {
                    existing.lastFrame = input.frameNumber
                    existing.lastTimeMs = now
                    existing.peak = maxOf(existing.peak, spike.peak)
                    existing.median = spike.median
                    existing.widthBins = spike.widthBins
                    existing.inWaterfall = existing.inWaterfall || inWaterfall
                    existing.fftPresent = existing.fftPresent || effectiveLabel == "FFT"
                    existing.origin = originFor(input, effectiveLabel)
                    matched.add(key)
                } else {
                    val episode = Episode(
                        bin = spike.peakBin,
                        firstFrame = input.frameNumber,
                        lastFrame = input.frameNumber,
                        firstTimeMs = now,
                        lastTimeMs = now,
                        peak = spike.peak,
                        median = spike.median,
                        freqHz = freq,
                        widthBins = spike.widthBins,
                        inWaterfall = inWaterfall,
                        fftPresent = effectiveLabel == "FFT",
                        origin = originFor(input, effectiveLabel),
                        source = effectiveLabel,
                    )
                    open[key] = episode
                    matched.add(key)
                    write(
                        line(
                            now, input.frameNumber, "START", episode.origin, freq, spike.peak,
                            spike.excessDb, spike.widthBins, spike.firstBin, spike.lastBin,
                            inWaterfall, 0, 0, "new", input,
                        ),
                    )
                }
            }

            // Waterfall-only spikes (spectrum available but the waterfall has a peak the spectrum does not).
            if (effective != null && wfDb != null && !effectiveIsWaterfall) {
                for (wf in waterfallSpikes) {
                    val wfRange = frequencyRange(wf, waterfallCount, input.waterfallStartHz, input.waterfallSpanHz)
                    val overlapsSpectrum = effectiveSpikes.any {
                        rangeOverlap(wfRange, frequencyRange(it, effectiveCount, effectiveStart, effectiveSpan))
                    }
                    if (!overlapsSpectrum) {
                        waterfallOnlyEvents++
                        write(
                            line(
                                now, input.frameNumber, "WATERFALL", "WATERFALL",
                                binFrequency(wf.peakBin, waterfallCount, input.waterfallStartHz, input.waterfallSpanHz),
                                wf.peak, wf.excessDb, wf.widthBins, wf.firstBin, wf.lastBin,
                                true, 0, 0, "waterfall_only", input,
                            ),
                        )
                    }
                }
            }

            // Close episodes that have not been seen for a while.
            if (effective != null) {
                val iterator = open.iterator()
                while (iterator.hasNext()) {
                    val episode = iterator.next().value
                    if (!matched.contains(episode.bin.toLong()) && now - episode.lastTimeMs > config.closeAfterMs) {
                        iterator.remove()
                        closed.add(episode)
                        if (closed.size > config.maxClosedEpisodes) closed.removeAt(0)
                        write(
                            line(
                                now, episode.lastFrame, "END", episode.origin, episode.freqHz,
                                episode.peak, episode.peak - episode.median, episode.widthBins,
                                episode.bin, episode.bin, episode.inWaterfall,
                                now - episode.firstTimeMs, episode.lastFrame - episode.firstFrame + 1,
                                if (drawnFrames.contains(episode.lastFrame)) "drawn" else "not_observed",
                                input,
                            ),
                        )
                    }
                }
            }

            recent[input.frameNumber] = FrameSpikes(
                input.frameNumber,
                effectiveSpikes,
                effectiveCount,
                effectiveStart,
                effectiveSpan,
                effectiveIsWaterfall,
                waterfallSpikes,
                waterfallCount,
                input.waterfallStartHz,
                input.waterfallSpanHz,
            )
            while (recent.size > config.maxRecentFrames) recent.remove(recent.keys.first())
        }
    }

    /** Called by the renderer with the exact values it is about to draw. */
    fun noteDrawn(frameNumber: Long, drawnDb: FloatArray?, drawnStartHz: Long, drawnSpanHz: Long) {
        if (!enabled) return
        synchronized(lock) {
            renderObserved++
            drawnFrames.add(frameNumber)
            val frame = recent[frameNumber] ?: return
            if (drawnDb == null || drawnDb.size < 3) return
            val drawn = SpikeDetector.detect(drawnDb, config.thresholdDb, config.radius)
            val sourceRanges = frame.effectiveSpikes.map {
                frequencyRange(it, frame.effectiveCount, frame.effectiveStartHz, frame.effectiveSpanHz)
            }
            val extra = drawn.filter { candidate ->
                val range = frequencyRange(candidate, drawnDb.size, drawnStartHz, drawnSpanHz)
                sourceRanges.none { rangeOverlap(range, it) }
            }
            if (extra.isNotEmpty()) {
                renderMismatches += extra.size
                val sample = extra.first()
                write(
                    line(
                        System.currentTimeMillis(), frameNumber, "RENDERING", "RENDERING",
                        binFrequency(sample.peakBin, drawnDb.size, drawnStartHz, drawnSpanHz),
                        sample.peak, sample.excessDb, sample.widthBins, sample.firstBin, sample.lastBin,
                        false, 0, 0, "drawn_trace_spike_not_in_source", null,
                    ),
                )
            }
            recent.remove(frameNumber)
        }
    }

    fun snapshot(): Snapshot = synchronized(lock) {
        Snapshot(
            enabled,
            framesAnalyzed,
            spectrumFrames,
            waterfallFrames,
            invalidInputs,
            renderObserved,
            renderMismatches,
            closed.size,
            open.size,
            sink.size(),
        )
    }

    fun buildReport(): String = synchronized(lock) {
        val all = ArrayList<Episode>()
        all.addAll(closed)
        all.addAll(open.values)
        val closedDurations = closed.map { it.lastTimeMs - it.firstTimeMs }.filter { it >= 0 }
        val single = all.count { it.widthBins == 1 }
        val multi = all.count { it.widthBins > 1 }
        val waterfallHits = all.count { it.inWaterfall }
        val fftHits = all.count { it.fftPresent }
        val origins = HashMap<String, Int>()
        all.forEach { origins[it.origin] = (origins[it.origin] ?: 0) + 1 }
        val durations: List<Float> = if (closedDurations.isEmpty()) emptyList() else closedDurations.map { it.toFloat() }.sorted()
        val medianDuration = if (durations.isEmpty()) 0f else durations[durations.size / 2]
        val span = if (lastSpanHz > 0) lastSpanHz else 0L
        val sb = StringBuilder()
        sb.appendLine("=== Spectrum/ waterfall diagnostic report ===")
        sb.appendLine("Detection: " + if (enabled) "ON" else "OFF")
        sb.appendLine("Frames analysed: $framesAnalyzed (spectrum frames: $spectrumFrames, waterfall frames: $waterfallFrames)")
        sb.appendLine("Invalid/incomplete packets: $invalidInputs")
        sb.appendLine("Render observations: $renderObserved, rendering-only spikes: $renderMismatches")
        sb.appendLine("Episodes: ${all.size} (closed: ${closed.size}, open: ${open.size})")
        sb.appendLine("Single-bin: $single, multi-bin: $multi")
        if (durations.isNotEmpty()) {
            sb.appendLine("Duration ms: min=${durations.first()} max=${durations.last()} median=$medianDuration (closed episodes)")
        } else {
            sb.appendLine("Duration ms: no closed episodes yet")
        }
        sb.appendLine("Also present in waterfall: $waterfallHits of ${all.size}")
        sb.appendLine("Present in FFT data: $fftHits of ${all.size}")
        sb.appendLine("Waterfall-only events: $waterfallOnlyEvents")
        sb.appendLine("Suspected origin: " + origins.entries.joinToString("; ") { "${it.key}=${it.value}" }.ifEmpty { "none" })
        sb.appendLine()
        if (span > 0) {
            sb.appendLine("Frequency distribution over ${config.bandCount} bands:")
            val counts = IntArray(config.bandCount)
            all.forEach { ep ->
                val band = ((ep.freqHz / span) * config.bandCount).toInt().coerceIn(0, config.bandCount - 1)
                counts[band]++
            }
            counts.forEachIndexed { index, count ->
                val startHz = lastStartHz + (span * index / config.bandCount).toLong()
                val endHz = lastStartHz + (span * (index + 1) / config.bandCount).toLong()
                val bar = "#".repeat(count.coerceAtMost(60))
                sb.appendLine(
                    String.format(Locale.ROOT, "%12.3f - %12.3f MHz: %4d %s", startHz / 1e6, endHz / 1e6, count, bar),
                )
            }
            sb.appendLine()
        }
        sb.appendLine("Recent episodes (frequency Hz, peak dB, excess dB, width bins, waterfall, origin, duration ms):")
        val recentEpisodes = closed.takeLast(10) + open.values.toList().takeLast(10)
        if (recentEpisodes.isEmpty()) sb.appendLine("none")
        else recentEpisodes.asReversed().forEach {
            sb.appendLine(
                String.format(
                    Locale.ROOT,
                    "  %.1f  peak=%.1f excess=%.1f width=%d wf=%s %s dur=%dms",
                    it.freqHz, it.peak, it.peak - it.median, it.widthBins,
                    if (it.inWaterfall) "yes" else "no", it.origin, it.lastTimeMs - it.firstTimeMs,
                ),
            )
        }
        sb.appendLine()
        sb.appendLine("Note: GlobalSDR receives FFT/waterfall data from the receiver; raw I/Q is not exposed by the app.")
        sb.appendLine("INPUT status therefore means packet reception/decoder status, not I/Q samples.")
        sb.appendLine("This tool is observational: gain, filter bandwidth and the displayed spectrum are not changed.")
        return sb.toString()
    }

    private fun originFor(input: FrameInput, effectiveLabel: String): String {
        if (!input.inputOk || input.decodedSize <= 0) return "INPUT"
        return if (effectiveLabel == "FFT") "FFT" else "WATERFALL"
    }

    private fun write(line: String) {
        sink.write(line)
    }

    private fun spectrumToDb(bins: ShortArray): FloatArray = FloatArray(bins.size) { bins[it] / 100f }

    private fun waterfallToDb(bytes: ByteArray, binsAreDb: Boolean): FloatArray {
        val out = FloatArray(bytes.size)
        if (binsAreDb) {
            // OpenWebRX waterfall bytes: 0 = -70 dB, 255 = -45 dB (WATERFALL_DB_MIN/MAX).
            val min = -70f
            val max = -45f
            for (i in bytes.indices) out[i] = min + (bytes[i].toInt() and 0xff) / 255f * (max - min)
        } else {
            // Kiwi magnitudes, displayed as relative dB 0..50 (same mapping as the app).
            for (i in bytes.indices) {
                val ratio = (bytes[i].toInt() and 0xff) + 1
                out[i] = (20f * kotlin.math.log10(ratio.toFloat())).coerceIn(0f, 50f)
            }
        }
        return out
    }

    private fun binFrequency(bin: Int, count: Int, startHz: Long, spanHz: Long): Float {
        if (count <= 0 || spanHz <= 0) return 0f
        return (startHz + ((bin + 0.5f) / count * spanHz)).toFloat()
    }

    private fun frequencyRange(
        spike: SpikeDetector.Candidate,
        count: Int,
        startHz: Long,
        spanHz: Long,
    ): ClosedFloatingPointRange<Float> {
        val a = binFrequency(spike.firstBin, count, startHz, spanHz)
        val b = binFrequency(spike.lastBin, count, startHz, spanHz)
        return if (a <= b) a..b else b..a
    }

    private fun rangeOverlap(a: ClosedFloatingPointRange<Float>, b: ClosedFloatingPointRange<Float>): Boolean {
        val pad = maxOf((a.endInclusive - a.start) * 0.02f, (b.endInclusive - b.start) * 0.02f, 1f)
        return a.start - pad <= b.endInclusive && b.start - pad <= a.endInclusive
    }

    private fun line(
        ts: Long,
        frame: Long,
        phase: String,
        origin: String,
        freqHz: Float,
        peak: Float,
        excess: Float,
        width: Int,
        firstBin: Int,
        lastBin: Int,
        inWaterfall: Boolean,
        durationMs: Long,
        frames: Long,
        note: String,
        input: FrameInput?,
    ): String {
        val inputOk = if (input == null) "" else if (input.inputOk) "ok" else "INVALID"
        val packet = if (input == null) "" else input.packetLength.toString()
        val decoded = if (input == null) "" else input.decodedSize.toString()
        return listOf(
            ts.toString(), frame.toString(), phase, input?.source ?: "", inputOk, packet, decoded,
            origin, freqHz.toString(), peak.toString(), excess.toString(), width.toString(),
            firstBin.toString(), lastBin.toString(), if (inWaterfall) "yes" else "no",
            durationMs.toString(), frames.toString(), note,
        ).joinToString("\t")
    }
}