package com.example.engine

import android.graphics.Bitmap
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.roundToInt

/**
 * Pure Kotlin Animated GIF89a encoder with adaptive cartoon color palette + LZW compression.
 * Produces standard looping .gif files compatible with Android ImageDecoder, browsers, and chat apps.
 */
object GifEncoder {

    fun encode(
        outputFile: File,
        width: Int,
        height: Int,
        fps: Int,
        loopForever: Boolean,
        frameCount: Int,
        frameProvider: (index: Int) -> Bitmap,
        frameDelaysCentis: List<Int>? = null,
        onProgress: (Float) -> Unit = {},
    ) {
        val safeFps = fps.coerceIn(1, 50)
        val baseDelayCentis = (100.0 / safeFps).roundToInt().coerceAtLeast(2)

        // Build a global 256-color palette combining a 6x6x6 cube + grays + sampled exact colors
        // across the full timeline (up to 24 evenly distributed frames) so transient FX and
        // mid-animation accents are preserved faithfully.
        val sampleIndices = buildList {
            val maxSamples = 24
            if (frameCount <= maxSamples) {
                for (i in 0 until frameCount) add(i)
            } else {
                for (s in 0 until maxSamples) {
                    val idx = ((s.toLong() * (frameCount - 1)) / (maxSamples - 1)).toInt()
                    if (isEmpty() || last() != idx) add(idx)
                }
            }
        }
        val palette = buildAdaptivePalette(sampleIndices.map { frameProvider(it) })
        val lutCache = HashMap<Int, Int>(4096)

        outputFile.parentFile?.mkdirs()
        BufferedOutputStream(FileOutputStream(outputFile), 64 * 1024).use { out ->
            // Header
            out.write("GIF89a".toByteArray(Charsets.US_ASCII))

            // Logical Screen Descriptor
            writeShort(out, width)
            writeShort(out, height)
            out.write(0xF7) // Global Color Table Flag (1), Color Res (7), Sort (0), Size (7 -> 256 colors)
            out.write(0)    // Background color index
            out.write(0)    // Pixel aspect ratio

            // Global Color Table (256 * 3 bytes)
            for (color in palette) {
                out.write((color shr 16) and 0xFF)
                out.write((color shr 8) and 0xFF)
                out.write(color and 0xFF)
            }

            // Netscape 2.0 Application Extension (looping)
            if (loopForever) {
                out.write(0x21)
                out.write(0xFF)
                out.write(0x0B)
                out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
                out.write(0x03)
                out.write(0x01)
                writeShort(out, 0) // 0 = loop forever
                out.write(0x00)
            }

            val pixels = IntArray(width * height)
            val indexed = ByteArray(width * height)

            for (i in 0 until frameCount) {
                val bmp = frameProvider(i)
                val scaled = if (bmp.width != width || bmp.height != height) {
                    Bitmap.createScaledBitmap(bmp, width, height, true)
                } else {
                    bmp
                }
                scaled.getPixels(pixels, 0, width, 0, 0, width, height)
                for (p in pixels.indices) {
                    val rgb = pixels[p] and 0x00FFFFFF
                    val idx = lutCache[rgb] ?: nearestColorIndex(rgb, palette).also {
                        if (lutCache.size < 32768) lutCache[rgb] = it
                    }
                    indexed[p] = idx.toByte()
                }
                if (scaled !== bmp) scaled.recycle()
                bmp.recycle()

                val frameDelay = frameDelaysCentis?.getOrNull(i)?.coerceAtLeast(2) ?: baseDelayCentis
                // Graphic Control Extension
                out.write(0x21)
                out.write(0xF9)
                out.write(0x04)
                out.write(0x04) // Disposal = do not dispose (overwrite full frame)
                writeShort(out, frameDelay)
                out.write(0x00) // Transparent color index
                out.write(0x00) // Terminator

                // Image Descriptor
                out.write(0x2C)
                writeShort(out, 0)
                writeShort(out, 0)
                writeShort(out, width)
                writeShort(out, height)
                out.write(0x00) // Use Global Color Table

                // LZW-encoded image data
                LzwEncoder(width, height, indexed, 8).encode(out)
                onProgress((i + 1).toFloat() / frameCount.toFloat())
            }

            // GIF Trailer
            out.write(0x3B)
            out.flush()
        }
    }

    private fun buildAdaptivePalette(samples: List<Bitmap>): IntArray {
        val palette = IntArray(256)
        var idx = 0

        // 1. Capture top 48 most popular exact quantized colors across sampled frames
        val freq = HashMap<Int, Int>(4096)
        for (bmp in samples) {
            val w = bmp.width
            val h = bmp.height
            val step = ((w * h) / 6000).coerceAtLeast(1)
            val row = IntArray(w)
            var y = 0
            while (y < h) {
                bmp.getPixels(row, 0, w, 0, y, w, 1)
                var x = 0
                while (x < w) {
                    // Quantize slightly (to 6 bits per channel) to group anti-alias edge pixels
                    val c = row[x]
                    val r = (c shr 16) and 0xFC
                    val g = (c shr 8) and 0xFC
                    val b = c and 0xFC
                    val key = (r shl 16) or (g shl 8) or b
                    freq[key] = (freq[key] ?: 0) + 1
                    x += step.coerceAtMost(8)
                }
                y += (step / 4).coerceIn(1, 8)
            }
            bmp.recycle()
        }
        val seen = HashSet<Int>(256)
        val topColors = freq.entries.sortedByDescending { it.value }.take(48)
        for (entry in topColors) {
            if (idx < 48 && seen.add(entry.key)) {
                palette[idx++] = entry.key
            }
        }

        // 2. Signature grayscale + accent anchors
        val extras = intArrayOf(
            0x0D0D12, 0x16161D, 0x2A2A35, 0x444455,
            0x666677, 0x888899, 0xAAAAAA, 0xCCCCCC,
            0xE6E6EE, 0xF5F5FA, 0xFF1F71, 0xFF5C99,
            0xFF8C42, 0xFFD166, 0x06D6A0, 0x00A6FF,
        )
        for (c in extras) {
            if (idx < 256 && seen.add(c)) palette[idx++] = c
        }

        // 3. Fill remaining slots up to 256 with the 6x6x6 uniform RGB cube (no duplicates)
        val levels = intArrayOf(0, 51, 102, 153, 204, 255)
        for (r in levels) {
            for (g in levels) {
                for (b in levels) {
                    val col = (r shl 16) or (g shl 8) or b
                    if (idx < 256 && seen.add(col)) {
                        palette[idx++] = col
                    }
                }
            }
        }
        // Any leftover slots (due to deduplication) get populated from the next most frequent sampled colors
        if (idx < 256) {
            for (entry in freq.entries.sortedByDescending { it.value }) {
                if (idx >= 256) break
                if (seen.add(entry.key)) palette[idx++] = entry.key
            }
        }
        return palette
    }

    private fun nearestColorIndex(rgb: Int, palette: IntArray): Int {
        val r = (rgb shr 16) and 0xFF
        val g = (rgb shr 8) and 0xFF
        val b = rgb and 0xFF
        var bestIdx = 0
        var bestDist = Int.MAX_VALUE
        for (i in palette.indices) {
            val pr = (palette[i] shr 16) and 0xFF
            val pg = (palette[i] shr 8) and 0xFF
            val pb = palette[i] and 0xFF
            val dr = r - pr
            val dg = g - pg
            val db = b - pb
            val dist = dr * dr * 3 + dg * dg * 4 + db * db * 2
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = i
                if (dist == 0) break
            }
        }
        return bestIdx
    }

    private fun writeShort(out: OutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
    }

    /**
     * Standard GIF LZW compressor (derived from classic NeuQuant/GIFEncoder table hashing).
     */
    private class LzwEncoder(
        private val width: Int,
        private val height: Int,
        private val pixels: ByteArray,
        colorDepth: Int,
    ) {
        private val initCodeSize = colorDepth.coerceAtLeast(2)
        private val bits = 12
        private val hashSize = 5003

        private var curAccum = 0
        private var curBits = 0
        private var aCount = 0
        private val accum = ByteArray(256)

        private val htab = IntArray(hashSize)
        private val codetab = IntArray(hashSize)
        private val masks = intArrayOf(
            0x0000, 0x0001, 0x0003, 0x0007, 0x000F, 0x001F, 0x003F, 0x007F,
            0x00FF, 0x01FF, 0x03FF, 0x07FF, 0x0FFF, 0x1FFF, 0x3FFF, 0x7FFF, 0xFFFF,
        )

        private var nBits = 0
        private var maxCode = 0
        private var freeEnt = 0
        private var clearFlg = false
        private var gInitBits = 0
        private var clearCode = 0
        private var eofCode = 0
        private var curPixel = 0
        private val totalPixels = width * height

        fun encode(out: OutputStream) {
            out.write(initCodeSize)
            curPixel = 0
            compress(initCodeSize + 1, out)
            out.write(0)
        }

        private fun nextPixel(): Int {
            if (curPixel >= totalPixels) return -1
            return pixels[curPixel++].toInt() and 0xFF
        }

        private fun compress(initBits: Int, out: OutputStream) {
            gInitBits = initBits
            clearFlg = false
            nBits = gInitBits
            maxCode = (1 shl nBits) - 1
            clearCode = 1 shl (initBits - 1)
            eofCode = clearCode + 1
            freeEnt = clearCode + 2
            aCount = 0

            var ent = nextPixel()
            var hshift = 0
            var fcode = hashSize
            while (fcode < 65536) {
                hshift++
                fcode *= 2
            }
            hshift = 8 - hshift
            clHash()
            output(clearCode, out)

            outer@ while (true) {
                val c = nextPixel()
                if (c == -1) break
                fcode = (c shl bits) + ent
                var i = (c shl hshift) xor ent
                if (htab[i] == fcode) {
                    ent = codetab[i]
                    continue
                } else if (htab[i] >= 0) {
                    val disp = if (i == 0) 1 else hashSize - i
                    while (true) {
                        i -= disp
                        if (i < 0) i += hashSize
                        if (htab[i] == fcode) {
                            ent = codetab[i]
                            continue@outer
                        }
                        if (htab[i] < 0) break
                    }
                }
                output(ent, out)
                ent = c
                if (freeEnt < (1 shl bits)) {
                    codetab[i] = freeEnt++
                    htab[i] = fcode
                } else {
                    clHash()
                    freeEnt = clearCode + 2
                    clearFlg = true
                    output(clearCode, out)
                }
            }
            output(ent, out)
            output(eofCode, out)
        }

        private fun clHash() {
            htab.fill(-1)
        }

        private fun output(code: Int, out: OutputStream) {
            curAccum = curAccum and masks[curBits]
            if (curBits > 0) curAccum = curAccum or (code shl curBits) else curAccum = code
            curBits += nBits
            while (curBits >= 8) {
                charOut((curAccum and 0xFF).toByte(), out)
                curAccum = curAccum shr 8
                curBits -= 8
            }
            if (freeEnt > maxCode || clearFlg) {
                if (clearFlg) {
                    nBits = gInitBits
                    maxCode = (1 shl nBits) - 1
                    clearFlg = false
                } else {
                    nBits++
                    maxCode = if (nBits == bits) 1 shl bits else (1 shl nBits) - 1
                }
            }
            if (code == eofCode) {
                while (curBits > 0) {
                    charOut((curAccum and 0xFF).toByte(), out)
                    curAccum = curAccum shr 8
                    curBits -= 8
                }
                flushChar(out)
            }
        }

        private fun charOut(c: Byte, out: OutputStream) {
            accum[aCount++] = c
            if (aCount >= 254) flushChar(out)
        }

        private fun flushChar(out: OutputStream) {
            if (aCount > 0) {
                out.write(aCount)
                out.write(accum, 0, aCount)
                aCount = 0
            }
        }
    }
}
