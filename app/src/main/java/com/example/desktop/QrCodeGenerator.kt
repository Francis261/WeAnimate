package com.example.desktop

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Pure-Kotlin ISO 18004 QR Code generator (Byte mode, ECC Level L, Versions 1..6, up to 134 bytes).
 * Zero external dependencies — encodes Desktop Connect pairing URLs directly into an Android Bitmap.
 */
object QrCodeGenerator {

    data class QrMatrix(
        val size: Int,
        val modules: BooleanArray, // row-major: true = dark module
    ) {
        fun get(x: Int, y: Int): Boolean = modules[y * size + x]
    }

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val dataCodewords: Int,
        val ecCodewords: Int,
        val alignCenters: IntArray,
    )

    // Single-block ECC Level L tables for versions 1..6
    private val VERSION_SPECS = arrayOf(
        VersionSpec(1, 21, 19, 7, intArrayOf()),
        VersionSpec(2, 25, 34, 10, intArrayOf(6, 18)),
        VersionSpec(3, 29, 55, 15, intArrayOf(6, 22)),
        VersionSpec(4, 33, 80, 20, intArrayOf(6, 26)),
        VersionSpec(5, 37, 108, 26, intArrayOf(6, 30)),
        VersionSpec(6, 41, 136, 18, intArrayOf(6, 34)), // V6-L has 2 blocks of (68 data, 18 ec)
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if (x >= 256) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    fun encode(text: String): QrMatrix {
        val payload = text.toByteArray(Charsets.UTF_8)
        // Byte mode header: 4 bits mode (0100) + 8 bits len (versions 1..9)
        val neededDataBytes = (payload.size + 2)
        val spec = VERSION_SPECS.firstOrNull { neededDataBytes <= it.dataCodewords }
            ?: throw IllegalArgumentException("QR payload too long (${payload.size} bytes; max 134 bytes)")

        val dataCodewords = buildDataCodewords(payload, spec.dataCodewords)
        val finalCodewords = if (spec.version == 6) {
            // V6-L splits into 2 equal blocks of 68 data + 18 ECC codewords and interleaves them
            val b1 = dataCodewords.copyOfRange(0, 68)
            val b2 = dataCodewords.copyOfRange(68, 136)
            val e1 = reedSolomon(b1, spec.ecCodewords)
            val e2 = reedSolomon(b2, spec.ecCodewords)
            val out = IntArray(spec.dataCodewords + spec.ecCodewords * 2)
            var idx = 0
            for (i in 0 until 68) {
                out[idx++] = b1[i]
                out[idx++] = b2[i]
            }
            for (i in 0 until spec.ecCodewords) {
                out[idx++] = e1[i]
                out[idx++] = e2[i]
            }
            out
        } else {
            val ecc = reedSolomon(dataCodewords, spec.ecCodewords)
            IntArray(dataCodewords.size + ecc.size).also { out ->
                System.arraycopy(dataCodewords, 0, out, 0, dataCodewords.size)
                System.arraycopy(ecc, 0, out, dataCodewords.size, ecc.size)
            }
        }

        val size = spec.size
        val baseModules = BooleanArray(size * size)
        val isFunc = BooleanArray(size * size)

        // Finder patterns + separators
        drawFinder(baseModules, isFunc, size, 0, 0)
        drawFinder(baseModules, isFunc, size, size - 7, 0)
        drawFinder(baseModules, isFunc, size, 0, size - 7)

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = (i % 2 == 0)
            setFunc(baseModules, isFunc, size, i, 6, dark)
            setFunc(baseModules, isFunc, size, 6, i, dark)
        }

        // Alignment patterns
        for (cy in spec.alignCenters) {
            for (cx in spec.alignCenters) {
                val overlapsFinder =
                    (cx <= 8 && cy <= 8) ||
                        (cx >= size - 8 && cy <= 8) ||
                        (cx <= 8 && cy >= size - 8)
                if (!overlapsFinder) {
                    drawAlignment(baseModules, isFunc, size, cx, cy)
                }
            }
        }

        // Dark module
        setFunc(baseModules, isFunc, size, 8, size - 8, true)

        // Reserve format info cells
        reserveFormatInfo(isFunc, size)

        // Place data bits in zigzag order
        placeDataBits(baseModules, isFunc, size, finalCodewords)

        // Evaluate all 8 masks and choose lowest penalty score
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestModules = baseModules
        for (mask in 0 until 8) {
            val candidate = baseModules.copyOf()
            applyMask(candidate, isFunc, size, mask)
            writeFormatInfo(candidate, size, eccLevelBits = 0b01, mask = mask) // ECC L = 01
            val penalty = computePenalty(candidate, size)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
                bestModules = candidate
            }
        }
        return QrMatrix(size, bestModules)
    }

    fun renderToBitmap(
        text: String,
        sizePx: Int = 512,
        quietZoneModules: Int = 3,
        darkColor: Int = Color.BLACK,
        lightColor: Int = Color.WHITE,
    ): Bitmap {
        val qr = encode(text)
        val totalModules = qr.size + quietZoneModules * 2
        val scale = (sizePx / totalModules).coerceAtLeast(2)
        val outPx = totalModules * scale
        val pixels = IntArray(outPx * outPx) { lightColor }
        for (my in 0 until qr.size) {
            for (mx in 0 until qr.size) {
                if (!qr.get(mx, my)) continue
                val startX = (mx + quietZoneModules) * scale
                val startY = (my + quietZoneModules) * scale
                for (dy in 0 until scale) {
                    val rowOffset = (startY + dy) * outPx + startX
                    for (dx in 0 until scale) {
                        pixels[rowOffset + dx] = darkColor
                    }
                }
            }
        }
        return Bitmap.createBitmap(pixels, outPx, outPx, Bitmap.Config.ARGB_8888)
    }

    private fun buildDataCodewords(payload: ByteArray, capacity: Int): IntArray {
        val bits = StringBuilder(capacity * 8)
        // Mode indicator: Byte = 0100
        bits.append("0100")
        // Character count: 8 bits
        bits.append(payload.size.toString(2).padStart(8, '0'))
        for (b in payload) {
            bits.append((b.toInt() and 0xFF).toString(2).padStart(8, '0'))
        }
        // Terminator up to 4 zero bits
        val maxBits = capacity * 8
        val termLen = (maxBits - bits.length).coerceIn(0, 4)
        repeat(termLen) { bits.append('0') }
        // Pad to byte boundary
        while (bits.length % 8 != 0) bits.append('0')
        val out = IntArray(capacity)
        var i = 0
        var bitPos = 0
        while (bitPos < bits.length && i < capacity) {
            out[i++] = bits.substring(bitPos, bitPos + 8).toInt(2)
            bitPos += 8
        }
        var padIdx = 0
        while (i < capacity) {
            out[i++] = if (padIdx % 2 == 0) 0xEC else 0x11
            padIdx++
        }
        return out
    }

    private fun reedSolomon(data: IntArray, ecCount: Int): IntArray {
        // Build generator polynomial of degree ecCount
        var gen = intArrayOf(1)
        for (i in 0 until ecCount) {
            val next = IntArray(gen.size + 1)
            val root = GF_EXP[i]
            for (j in gen.indices) {
                next[j] = next[j] xor gen[j]
                next[j + 1] = next[j + 1] xor gfMul(gen[j], root)
            }
            gen = next
        }
        val rem = IntArray(ecCount)
        for (d in data) {
            val factor = d xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecCount - 1)
            rem[ecCount - 1] = 0
            for (i in 0 until ecCount) {
                rem[i] = rem[i] xor gfMul(gen[i + 1], factor)
            }
        }
        return rem
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    private fun setFunc(modules: BooleanArray, isFunc: BooleanArray, size: Int, x: Int, y: Int, dark: Boolean) {
        if (x !in 0 until size || y !in 0 until size) return
        val idx = y * size + x
        modules[idx] = dark
        isFunc[idx] = true
    }

    private fun drawFinder(modules: BooleanArray, isFunc: BooleanArray, size: Int, ox: Int, oy: Int) {
        for (dy in -1..7) {
            for (dx in -1..7) {
                val x = ox + dx
                val y = oy + dy
                if (x !in 0 until size || y !in 0 until size) continue
                val inBox = dx in 0..6 && dy in 0..6
                val dark = inBox && (
                    dx == 0 || dx == 6 || dy == 0 || dy == 6 ||
                        (dx in 2..4 && dy in 2..4)
                    )
                setFunc(modules, isFunc, size, x, y, dark)
            }
        }
    }

    private fun drawAlignment(modules: BooleanArray, isFunc: BooleanArray, size: Int, cx: Int, cy: Int) {
        for (dy in -2..2) {
            for (dx in -2..2) {
                val dark = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1
                setFunc(modules, isFunc, size, cx + dx, cy + dy, dark)
            }
        }
    }

    private fun reserveFormatInfo(isFunc: BooleanArray, size: Int) {
        for (i in 0..8) {
            if (i < size) {
                isFunc[8 * size + i] = true
                isFunc[i * size + 8] = true
            }
        }
        for (i in 0..7) {
            isFunc[8 * size + (size - 1 - i)] = true
            isFunc[(size - 1 - i) * size + 8] = true
        }
    }

    private fun placeDataBits(modules: BooleanArray, isFunc: BooleanArray, size: Int, codewords: IntArray) {
        var bitIdx = 0
        val totalBits = codewords.size * 8
        var up = true
        var col = size - 1
        while (col > 0) {
            if (col == 6) col -= 1 // skip timing column
            for (step in 0 until size) {
                val row = if (up) size - 1 - step else step
                for (dx in 0..1) {
                    val x = col - dx
                    val idx = row * size + x
                    if (isFunc[idx]) continue
                    val dark = if (bitIdx < totalBits) {
                        val cw = codewords[bitIdx ushr 3]
                        ((cw ushr (7 - (bitIdx and 7))) and 1) != 0
                    } else false
                    modules[idx] = dark
                    bitIdx++
                }
            }
            up = !up
            col -= 2
        }
    }

    private fun applyMask(modules: BooleanArray, isFunc: BooleanArray, size: Int, mask: Int) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                val idx = y * size + x
                if (isFunc[idx]) continue
                val flip = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> ((y / 2) + (x / 3)) % 2 == 0
                    5 -> (x * y) % 2 + (x * y) % 3 == 0
                    6 -> (((x * y) % 2) + ((x * y) % 3)) % 2 == 0
                    7 -> (((x + y) % 2) + ((x * y) % 3)) % 2 == 0
                    else -> false
                }
                if (flip) modules[idx] = !modules[idx]
            }
        }
    }

    private fun writeFormatInfo(modules: BooleanArray, size: Int, eccLevelBits: Int, mask: Int) {
        val data = (eccLevelBits shl 3) or mask
        var rem = data
        repeat(10) {
            rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        // Copy 1: top-left around finder
        for (i in 0..5) modules[i * size + 8] = getBit(bits, i)
        modules[7 * size + 8] = getBit(bits, 6)
        modules[8 * size + 8] = getBit(bits, 7)
        modules[8 * size + 7] = getBit(bits, 8)
        for (i in 9..14) modules[8 * size + (14 - i)] = getBit(bits, i)

        // Copy 2: bottom-left & top-right
        for (i in 0..7) modules[8 * size + (size - 1 - i)] = getBit(bits, i)
        for (i in 8..14) modules[(size - 15 + i) * size + 8] = getBit(bits, i)
    }

    private fun getBit(value: Int, bitPos: Int): Boolean = ((value ushr bitPos) and 1) != 0

    private fun computePenalty(m: BooleanArray, size: Int): Int {
        var score = 0
        // Horizontal & vertical runs
        for (i in 0 until size) {
            var runH = 1
            var runV = 1
            for (j in 1 until size) {
                if (m[i * size + j] == m[i * size + j - 1]) runH++ else {
                    if (runH >= 5) score += 3 + (runH - 5)
                    runH = 1
                }
                if (m[j * size + i] == m[(j - 1) * size + i]) runV++ else {
                    if (runV >= 5) score += 3 + (runV - 5)
                    runV = 1
                }
            }
            if (runH >= 5) score += 3 + (runH - 5)
            if (runV >= 5) score += 3 + (runV - 5)
        }
        // 2x2 blocks
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = m[y * size + x]
                if (c == m[y * size + x + 1] && c == m[(y + 1) * size + x] && c == m[(y + 1) * size + x + 1]) {
                    score += 3
                }
            }
        }
        // Dark ratio balance
        val darkCount = m.count { it }
        val pct = (darkCount * 100) / m.size
        score += (kotlin.math.abs(pct - 50) / 5) * 10
        return score
    }
}
