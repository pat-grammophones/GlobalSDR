/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SpikeJournalTest {
    private class InMemorySink : SpikeJournal.LogSink {
        val lines = mutableListOf<String>()
        override fun write(line: String) {
            lines += line
        }

        override fun size(): Long = lines.sumOf { it.length.toLong() + 1 }
        override fun rotate() = Unit
        override fun clear() {
            lines.clear()
        }
    }

    private fun spec(
        size: Int = 512,
        spikeBins: IntArray = intArrayOf(),
        spikeDb: Float = -20f,
        baseDb: Float = -80f,
    ): ShortArray = ShortArray(size) { bin ->
        if (bin in spikeBins) (spikeDb * 100).toInt().toShort() else (baseDb * 100).toInt().toShort()
    }

    private fun wf(size: Int = 512, spikeBins: IntArray = intArrayOf()): ByteArray =
        ByteArray(size) { bin -> if (bin in spikeBins) 255.toByte() else 0.toByte() }

    private fun frame(
        number: Long,
        t: Long,
        specBins: ShortArray?,
        wfBins: ByteArray?,
        fallback: Boolean = false,
        wfIsDb: Boolean = true,
        source: String = "TEST",
    ) = SpikeJournal.FrameInput(
        frameNumber = number,
        timeMs = t,
        spectrumBins = specBins,
        spectrumStartHz = 1_000_000L,
        spectrumSpanHz = 200_000L,
        waterfallBins = wfBins,
        waterfallBinsAreDb = wfIsDb,
        waterfallStartHz = 1_000_000L,
        waterfallSpanHz = 200_000L,
        inputOk = true,
        packetLength = 1000,
        decodedSize = (specBins?.size ?: wfBins?.size) ?: 0,
        source = source,
        fallbackSpectrum = fallback,
    )

    @Test
    fun `persisting spike becomes one episode with start and end`() {
        val sink = InMemorySink()
        val journal = SpikeJournal(sink)
        val spec = spec(spikeBins = intArrayOf(100))
        val waterfall = wf(spikeBins = intArrayOf(100))

        journal.add(frame(1, 0, spec, waterfall))
        journal.add(frame(2, 1000, spec, waterfall))
        journal.add(frame(3, 5000, spec(), wf()))

        val snap = journal.snapshot()
        assertEquals(1, snap.episodesClosed)
        assertEquals(0, snap.episodesOpen)
        assertEquals(1, sink.lines.count { it.contains("\tSTART\t") })
        assertEquals(1, sink.lines.count { it.contains("\tEND\t") })
        val report = journal.buildReport()
        assertTrue(report.contains("Single-bin: 1, multi-bin: 0"))
        assertTrue(report.contains("Present in FFT data: 1 of 1"))
        assertTrue(report.contains("Also present in waterfall: 1 of 1"))
    }

    @Test
    fun `multi bin spike is counted as multi bin`() {
        val sink = InMemorySink()
        val journal = SpikeJournal(sink)
        val bins = intArrayOf(99, 100, 101, 102, 103)
        journal.add(frame(1, 0, spec(spikeBins = bins), wf(spikeBins = bins)))
        journal.add(frame(2, 5000, spec(), wf()))
        assertTrue(journal.buildReport().contains("Single-bin: 0, multi-bin: 1"))
    }

    @Test
    fun `waterfall only spike is logged separately`() {
        val sink = InMemorySink()
        val journal = SpikeJournal(sink)
        journal.add(frame(1, 0, spec(), wf(spikeBins = intArrayOf(100))))
        assertTrue(sink.lines.any { it.contains("\tWATERFALL\tTEST\t") && it.contains("waterfall_only") })
        assertTrue(journal.buildReport().contains("Waterfall-only events: 1"))
    }

    @Test
    fun `drawn trace spike that is not in the source is a rendering mismatch`() {
        val sink = InMemorySink()
        val journal = SpikeJournal(sink)
        journal.add(frame(1, 0, spec(), wf()))
        val drawn = FloatArray(512) { -80f }
        drawn[200] = -20f
        journal.noteDrawn(1, drawn, 1_000_000L, 200_000L)
        assertEquals(1, journal.snapshot().renderMismatches)
        assertTrue(sink.lines.any { it.contains("\tRENDERING\t") })
        assertTrue(journal.buildReport().contains("rendering-only spikes: 1"))
    }

    @Test
    fun `kiwi waterfall fallback is reported as waterfall not FFT`() {
        val sink = InMemorySink()
        val journal = SpikeJournal(sink)
        journal.add(frame(1, 0, null, wf(spikeBins = intArrayOf(100)), fallback = true, wfIsDb = false, source = "KIWI"))
        val report = journal.buildReport()
        assertTrue(report.contains("Present in FFT data: 0 of 1"))
        assertTrue(report.contains("Also present in waterfall: 1 of 1"))
        assertTrue(sink.lines.any { it.contains("\tSTART\tKIWI\t") })
    }

    @Test
    fun `invalid packet is counted`() {
        val sink = InMemorySink()
        val journal = SpikeJournal(sink)
        journal.add(
            SpikeJournal.FrameInput(
                frameNumber = 7,
                timeMs = 0,
                inputOk = false,
                packetLength = 10,
                decodedSize = 0,
                source = "TEST",
            ),
        )
        assertEquals(1, journal.snapshot().invalidInputs)
        assertTrue(sink.lines.any { it.contains("\tINPUT\tTEST\tINVALID\t") })
    }

    @Test
    fun `close after long gap keeps one episode per source`() {
        val sink = InMemorySink()
        val journal = SpikeJournal(sink, SpikeJournal.Config(closeAfterMs = 100_000))
        for (i in 0 until 40) {
            val spikes = when {
                i < 3 -> intArrayOf(100)
                i in 20..22 -> intArrayOf(300)
                else -> intArrayOf()
            }
            journal.add(frame(i.toLong() + 1, i * 100L, spec(spikeBins = spikes), wf(spikeBins = spikes)))
        }
        val snap = journal.snapshot()
        assertEquals(2, snap.episodesOpen)
        assertEquals(2, sink.lines.count { it.contains("\tSTART\t") })
    }

    @Test
    fun `file log sink stays bounded and rotates`() {
        val dir = Files.createTempDirectory("diag-test").toFile()
        val file = File(dir, "log.txt")
        val sink = SpikeJournal.FileLogSink(file, 1024)
        val line = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        repeat(200) { sink.write(line) }
        assertTrue(file.length() <= 1024 + 128)
        assertTrue(sink.size() <= 1024 + 128)
    }
}