package com.globalsdr.ui.receiver

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.globalsdr.data.protocol.WaterfallPalette
import kotlin.math.roundToInt

/**
 * Renders the waterfall at the canvas pixel size (no vertical scaling) and
 * maps the full receiver band onto the current display range. New rows are
 * appended incrementally; changing the display range re-renders the visible
 * history once from the row buffer, then continues incrementally.
 */
internal class WaterfallRenderer {
    private val fullBandWidth = 1024
    private var fullBins = IntArray(0)
    private var fullHeight = 0
    private var width = 0
    private var height = 0
    private var bins = IntArray(0)
    private var pixels = IntArray(0)
    private var bitmap: Bitmap? = null

    private val colors = IntArray(256)
    private val red = IntArray(9)
    private val green = IntArray(9)
    private val blue = IntArray(9)
    private var scratchRow = IntArray(0)
    private val renderLock = Any()

    private var initialized = false
    private var validRows = 0
    private var lastFrames = -1
    private var lastFullStart = 0L
    private var lastFullSpan = 0L
    private var lastCenter = 0L
    private var lastSpan = 0L
    private var lastBinsAreDb = true
    private var lastOffset = Float.NaN
    private var lastContrast = Float.NaN
    private var lastMinDb = Float.NaN
    private var lastMaxDb = Float.NaN

    val image: ImageBitmap? get() = bitmap?.asImageBitmap()

    fun reset() {
        java.util.Arrays.fill(bins, 0)
        java.util.Arrays.fill(pixels, 0)
        validRows = 0
        lastFrames = -1
        lastFullStart = 0
        lastFullSpan = 0
        lastCenter = 0
        lastSpan = 0
        lastBinsAreDb = true
        lastOffset = Float.NaN
        lastContrast = Float.NaN
        lastMinDb = Float.NaN
        lastMaxDb = Float.NaN
        initialized = true
        bitmap?.eraseColor(0)
    }

    fun render(
        rows: List<ByteArray>,
        binsAreDb: Boolean,
        offsetDb: Float,
        contrast: Float,
        minDb: Float,
        maxDb: Float,
        frames: Int,
        fullStartHz: Long,
        fullSpanHz: Long,
        centerHz: Long,
        spanHz: Long,
        widthPx: Int,
        heightPx: Int,
    ): Boolean =
        synchronized(renderLock) {
            renderLocked(rows, binsAreDb, offsetDb, contrast, minDb, maxDb, frames, fullStartHz, fullSpanHz, centerHz, spanHz, widthPx, heightPx)
        }

    private fun renderLocked(
        rows: List<ByteArray>,
        binsAreDb: Boolean,
        offsetDb: Float,
        contrast: Float,
        minDb: Float,
        maxDb: Float,
        frames: Int,
        fullStartHz: Long,
        fullSpanHz: Long,
        centerHz: Long,
        spanHz: Long,
        widthPx: Int,
        heightPx: Int,
    ): Boolean {
        if (widthPx <= 0 || heightPx <= 0) return false
        if (!initialized) {
            reset()
            initialized = true
        }
        val paletteChanged = binsAreDb != lastBinsAreDb || offsetDb != lastOffset ||
            contrast != lastContrast || minDb != lastMinDb || maxDb != lastMaxDb
        if (paletteChanged) {
            for (i in 0..255) colors[i] = colorFor(i, binsAreDb, offsetDb, contrast, minDb, maxDb)
            lastBinsAreDb = binsAreDb
            lastOffset = offsetDb
            lastContrast = contrast
        }
        val sizeChanged = widthPx != width || heightPx != height
        val fullChanged = fullStartHz != lastFullStart || fullSpanHz != lastFullSpan
        val mappingChanged = centerHz != lastCenter || spanHz != lastSpan
        val buffersChanged = fullBins.size != fullBandWidth * heightPx ||
            pixels.size != widthPx * heightPx ||
            bins.size != widthPx * heightPx
        if (sizeChanged || fullChanged || mappingChanged || buffersChanged || !initialized) {
            ensureSize(widthPx, heightPx)
            rebuild(
                rows, binsAreDb, offsetDb, fullStartHz, fullSpanHz,
                centerHz, spanHz, widthPx, heightPx,
            )
            lastFullStart = fullStartHz
            lastFullSpan = fullSpanHz
            lastCenter = centerHz
            lastSpan = spanHz
            lastFrames = frames
            bitmap?.setPixels(pixels, 0, width, 0, 0, width, height)
            return true
        }

        val delta = (frames - lastFrames).coerceIn(0, height).coerceAtMost(rows.size)
        lastFrames = frames
        var changed = false
        if (delta > 0) {
            if (delta < height) {
                val count = (height - delta) * fullBandWidth
                System.arraycopy(fullBins, 0, fullBins, delta * fullBandWidth, count)
            } else {
                java.util.Arrays.fill(fullBins, 0)
            }
            for (i in 0 until delta) {
                val row = rows[i]
                if (row.isEmpty()) continue
                val fullOut = i * fullBandWidth
                val rowSize = row.size
                for (x in 0 until fullBandWidth) {
                    val freq = fullStartHz + ((x.toLong() + 0.5f) / fullBandWidth * fullSpanHz).toLong()
                    fullBins[fullOut + x] = rowBin(row, rowSize, fullStartHz, fullSpanHz, freq)
                }
            }
            medianFilterFull(0, delta.coerceAtMost(height))
            if (centerHz != lastCenter || spanHz != lastSpan) {
                rerenderDisplay(fullStartHz, fullSpanHz, centerHz, spanHz, width, height, height)
            } else {
                if (delta < height) {
                    val count = (height - delta) * width
                    System.arraycopy(pixels, 0, pixels, delta * width, count)
                    System.arraycopy(bins, 0, bins, delta * width, count)
                } else {
                    java.util.Arrays.fill(pixels, 0)
                    java.util.Arrays.fill(bins, 0)
                }
                for (i in 0 until delta) {
                    val fullRow = i * fullBandWidth
                    val out = i * width
                    for (x in 0 until width) {
                        val freq = centerHz + (((x + 0.5f) / width - 0.5f) * spanHz).toLong()
                        val col = ((freq - fullStartHz) * fullBandWidth / fullSpanHz)
                            .toInt().coerceIn(0, fullBandWidth - 1)
                        bins[out + x] = fullBins[fullRow + col]
                    }
                }
                medianFilter(0, delta.coerceAtMost(height))
            }
            for (i in pixels.indices) pixels[i] = colors[bins[i].toInt() and 0xff]
            validRows = if (delta >= height) height else minOf(height, validRows + delta)
            changed = true
        } else if (paletteChanged) {
            for (i in pixels.indices) pixels[i] = colors[bins[i].toInt() and 0xff]
            changed = true
        }
        if (changed) bitmap?.setPixels(pixels, 0, width, 0, 0, width, height)
        return changed
    }

    private fun ensureSize(w: Int, h: Int) {
        if (width == w && height == h && bitmap != null && fullBins.size == fullBandWidth * h) return
        width = w
        height = h
        bins = IntArray(w * h)
        pixels = IntArray(w * h)
        scratchRow = IntArray(w)
        fullBins = IntArray(fullBandWidth * h)
        fullHeight = h
        bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    }

    private fun rebuild(
        rows: List<ByteArray>,
        binsAreDb: Boolean,
        offsetDb: Float,
        fullStartHz: Long,
        fullSpanHz: Long,
        centerHz: Long,
        spanHz: Long,
        w: Int,
        h: Int,
    ) {
        ensureSize(w, h)
        if (fullBins.size != fullBandWidth * h || fullHeight != h) {
            fullBins = IntArray(fullBandWidth * h)
            fullHeight = h
        }
        if (pixels.size != w * h || bins.size != w * h) {
            pixels = IntArray(w * h)
            bins = IntArray(w * h)
        }
        val n = minOf(rows.size, h, fullBins.size / fullBandWidth)
        for (y in 0 until n) {
            val row = rows[y]
            if (row.isEmpty()) continue
            val fullOut = y * fullBandWidth
            val rowSize = row.size
            for (x in 0 until fullBandWidth) {
                val freq = fullStartHz + ((x.toLong() + 0.5f) / fullBandWidth * fullSpanHz).toLong()
                fullBins[fullOut + x] = rowBin(row, rowSize, fullStartHz, fullSpanHz, freq)
            }
        }
        medianFilterFull(0, n)
        rerenderDisplay(fullStartHz, fullSpanHz, centerHz, spanHz, w, h, n)
        validRows = n
    }

    private fun rerenderDisplay(
        fullStartHz: Long,
        fullSpanHz: Long,
        centerHz: Long,
        spanHz: Long,
        w: Int,
        h: Int,
        n: Int,
    ) {
        for (y in 0 until n) {
            val fullRow = y * fullBandWidth
            val out = y * w
            for (x in 0 until w) {
                val freq = centerHz + (((x + 0.5f) / w - 0.5f) * spanHz).toLong()
                val col = ((freq - fullStartHz) * fullBandWidth / fullSpanHz)
                    .toInt().coerceIn(0, fullBandWidth - 1)
                bins[out + x] = fullBins[fullRow + col]
            }
        }
        medianFilter(0, n)
        for (i in pixels.indices) pixels[i] = colors[bins[i].toInt() and 0xff]
    }

    private fun medianFilterFull(y0: Int, y1: Int) {
        if (scratchRow.size < fullBandWidth) scratchRow = IntArray(fullBandWidth)
        for (y in y0 until y1) {
            val row = y * fullBandWidth
            val up = (y - 1).coerceAtLeast(0) * fullBandWidth
            val down = (y + 1).coerceAtMost(fullHeight - 1) * fullBandWidth
            for (x in 0 until fullBandWidth) {
                val xl = if (x == 0) 0 else x - 1
                val xr = if (x == fullBandWidth - 1) fullBandWidth - 1 else x + 1
                var k = 0
                for (dy in -1..1) {
                    val base = if (dy < 0) up else if (dy > 0) down else row
                    val c = fullBins[base + xl]
                    red[k] = c; green[k] = c; blue[k] = c; k++
                    val c2 = fullBins[base + x]
                    red[k] = c2; green[k] = c2; blue[k] = c2; k++
                    val c3 = fullBins[base + xr]
                    red[k] = c3; green[k] = c3; blue[k] = c3; k++
                }
                val r = median9(red)
                val g = median9(green)
                val b = median9(blue)
                scratchRow[x] = (r shl 16) or (g shl 8) or b
            }
            System.arraycopy(scratchRow, 0, fullBins, row, fullBandWidth)
        }
    }

    private fun rowBin(row: ByteArray, rowSize: Int, fullStartHz: Long, fullSpanHz: Long, freq: Long): Int {
        if (rowSize <= 0 || fullSpanHz <= 0L) return 0
        val bin = ((freq - fullStartHz) * rowSize / fullSpanHz).toInt().coerceIn(0, rowSize - 1)
        return row[bin].toInt() and 0xff
    }

    private fun medianFilter(y0: Int, y1: Int) {
        if (scratchRow.size < width) scratchRow = IntArray(width)
        for (y in y0 until y1) {
            val row = y * width
            val up = (y - 1).coerceAtLeast(0) * width
            val down = (y + 1).coerceAtMost(height - 1) * width
            for (x in 0 until width) {
                val xl = if (x == 0) 0 else x - 1
                val xr = if (x == width - 1) width - 1 else x + 1
                var k = 0
                for (dy in -1..1) {
                    val base = if (dy < 0) up else if (dy > 0) down else row
                    val c = bins[base + xl]
                    red[k] = c; green[k] = c; blue[k] = c; k++
                    val c2 = bins[base + x]
                    red[k] = c2; green[k] = c2; blue[k] = c2; k++
                    val c3 = bins[base + xr]
                    red[k] = c3; green[k] = c3; blue[k] = c3; k++
                }
                val r = median9(red)
                val g = median9(green)
                val b = median9(blue)
                scratchRow[x] = (r shl 16) or (g shl 8) or b
            }
            System.arraycopy(scratchRow, 0, bins, row, width)
        }
    }

    private fun median9(v: IntArray): Int {
        for (i in 1 until 9) {
            val k = v[i]
            var j = i - 1
            while (j >= 0 && v[j] > k) {
                v[j + 1] = v[j]
                j--
            }
            v[j + 1] = k
        }
        return v[4]
    }

    private fun colorFor(
        bin: Int,
        binsAreDb: Boolean,
        offsetDb: Float,
        contrast: Float,
        minDb: Float,
        maxDb: Float,
    ): Int {
        // The min/max window remaps the 0..255 row byte onto the chosen dB
        // range, so the user can mute the noise floor or pull up weak signals.
        val v = (((bin and 0xff) / 255f) * contrast).coerceIn(0f, 1f)
        return if (binsAreDb) {
            val db = minDb + v * (maxDb - minDb)
            WaterfallPalette.colorForDb(db + offsetDb)
        } else {
            WaterfallPalette.colorForMagnitude((v * 255f).roundToInt())
        }
    }
}
