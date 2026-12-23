/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.globalsdr.data.protocol.WaterfallPalette
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.lang.reflect.Method
import kotlin.system.measureTimeMillis

@RunWith(AndroidJUnit4::class)
class WaterfallPerfTest {
    private fun rows(): List<ByteArray> = List(200) { y ->
        ByteArray(1024) { x ->
            if (x % 97 == 0) (200 + (x % 55)).toByte() else (0..40).random().toByte()
        }
    }

    private fun oldBuilder(rows: List<ByteArray>): Bitmap? {
        // Copy of the previous full-rebuild implementation, kept here for A/B timing.
        val width = 512
        val height = 200
        val colors = IntArray(256) { i ->
            val v = i and 0xff
            WaterfallPalette.colorForDb(WaterfallPalette.byteToDb(v))
        }
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val row = rows.getOrNull(y) ?: continue
            if (row.isEmpty()) continue
            val rowStart = y * width
            val rowSize = row.size
            for (x in 0 until width) {
                val idx = (x * rowSize / width).coerceIn(0, rowSize - 1)
                pixels[rowStart + x] = colors[row[idx].toInt() and 0xff]
            }
        }
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        oldMedian(pixels, width, height)
        bmp.setPixels(pixels, 0, width, 0, 0, width, height)
        return bmp
    }

    private fun oldMedian(pixels: IntArray, width: Int, height: Int) {
        val out = pixels.copyOf()
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val i = y * width + x
                val rs = IntArray(9)
                val gs = IntArray(9)
                val bs = IntArray(9)
                var k = 0
                for (dy in -1..1) for (dx in -1..1) {
                    val c = pixels[i + dy * width + dx]
                    rs[k] = (c ushr 16) and 0xFF
                    gs[k] = (c ushr 8) and 0xFF
                    bs[k] = c and 0xFF
                    k++
                }
                rs.sort(); gs.sort(); bs.sort()
                out[i] = (0xFF shl 24) or (rs[4] shl 16) or (gs[4] shl 8) or bs[4]
            }
        }
        System.arraycopy(out, 0, pixels, 0, pixels.size)
    }

    private fun newRenderer(): WaterfallRenderer = WaterfallRenderer()

    @Test
    fun benchmark() {
        val rows = rows()
        val sb = StringBuilder()

        repeat(3) { oldBuilder(rows) }
        val old = ArrayList<Long>()
        repeat(20) { old.add(measureTimeMillis { oldBuilder(rows) }) }
        old.sort()
        sb.append("OLD full-rebuild median=${old[10]}ms p90=${old[18]}ms max=${old[19]}ms")

        val renderer = newRenderer()
        renderer.render(rows, true, 0f, 1) // initial fill
        repeat(3) { renderer.render(rows, true, 0f, it + 2) }
        val now = ArrayList<Long>()
        repeat(30) { i -> now.add(measureTimeMillis { renderer.render(rows, true, 0f, i + 1000) }) }
        now.sort()
        sb.append(" | NEW incremental median=${now[15]}ms p90=${now[27]}ms max=${now[29]}ms")

        // repeating the same frame must be a no-op
        val noop = measureTimeMillis { renderer.render(rows, true, 0f, 1000) }
        sb.append(" | NEW repeat same frame=$noop ms")

        // smoke: the buffer must actually hold pixels, and a new frame must move them
        val bmpField = renderer.javaClass.getDeclaredField("bitmap")
        bmpField.isAccessible = true
        val bmp = bmpField.get(renderer) as Bitmap
        val px = IntArray(512 * 200)
        bmp.getPixels(px, 0, 512, 0, 0, 512, 200)
        val nonZero = px.count { it != 0 }
        val beforeTop = px.copyOfRange(0, 512)
        renderer.render(rows, true, 0f, 5000)
        bmp.getPixels(px, 0, 512, 0, 0, 512, 200)
        val topChanged = !beforeTop.contentEquals(px.copyOfRange(0, 512))
        sb.append(" | NEW nonzeroPx=$nonZero topRowChanged=$topChanged")

        val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)
        File(dir, "perf_new.txt").writeText(sb.toString())
        println("PERF $sb")
    }
}