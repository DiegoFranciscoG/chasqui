package io.github.diegofranciscog.chasqui.qr

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class QrTooLongException : Exception("Los datos no caben en un código QR")

enum class QrLevel(internal val formatBits: Int, internal val eccPerBlock: IntArray, internal val blocks: IntArray) {
    /** Recupera hasta 7 % del código. Es el nivel que usa SMART Health Cards para que quepan más datos. */
    LOW(
        1,
        intArrayOf(
            7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28,
            28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30,
        ),
        intArrayOf(
            1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8,
            8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25,
        ),
    ),

    /** Recupera hasta 15 %. Para enlaces, que son cortos y dejan espacio de sobra. */
    MEDIUM(
        0,
        intArrayOf(
            10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26,
            26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28,
        ),
        intArrayOf(
            1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16,
            17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49,
        ),
    ),
}

/** Código QR según ISO/IEC 18004. `modules[y][x]` es verdadero donde va un cuadro oscuro. */
class QrCode private constructor(val version: Int, private val level: QrLevel, codewords: IntArray) {
    val size: Int = version * 4 + 17
    private val dark = Array(size) { BooleanArray(size) }
    private val reserved = Array(size) { BooleanArray(size) }

    init {
        drawFunctionPatterns()
        drawCodewords(codewords)
        val best = (0 until MASKS).minBy { mask ->
            applyMask(mask)
            drawFormat(mask)
            penalty().also { applyMask(mask) }
        }
        applyMask(best)
        drawFormat(best)
    }

    operator fun get(x: Int, y: Int): Boolean = dark[y][x]

    private fun set(x: Int, y: Int, value: Boolean) {
        dark[y][x] = value
        reserved[y][x] = true
    }

    private fun drawFunctionPatterns() {
        for (i in 0 until size) {
            set(6, i, i % 2 == 0)
            set(i, 6, i % 2 == 0)
        }
        finder(3, 3)
        finder(size - 4, 3)
        finder(3, size - 4)
        val centers = alignmentCenters(version)
        val last = centers.lastIndex
        for (i in centers.indices) for (j in centers.indices) {
            val onFinder = (i == 0 && j == 0) || (i == 0 && j == last) || (i == last && j == 0)
            if (!onFinder) alignment(centers[i], centers[j])
        }
        drawFormat(0)
        drawVersion()
    }

    private fun finder(cx: Int, cy: Int) {
        for (dy in -4..4) for (dx in -4..4) {
            val x = cx + dx
            val y = cy + dy
            if (x in 0 until size && y in 0 until size) {
                val ring = max(abs(dx), abs(dy))
                set(x, y, ring != 2 && ring != 4)
            }
        }
    }

    private fun alignment(cx: Int, cy: Int) {
        for (dy in -2..2) for (dx in -2..2) set(cx + dx, cy + dy, max(abs(dx), abs(dy)) != 1)
    }

    private fun drawFormat(mask: Int) {
        val data = (level.formatBits shl 3) or mask
        var remainder = data
        repeat(10) { remainder = (remainder shl 1) xor ((remainder ushr 9) * 0x537) }
        val bits = ((data shl 10) or remainder) xor 0x5412
        fun bit(i: Int) = (bits ushr i) and 1 != 0

        for (i in 0..5) set(8, i, bit(i))
        set(8, 7, bit(6))
        set(8, 8, bit(7))
        set(7, 8, bit(8))
        for (i in 9 until 15) set(14 - i, 8, bit(i))
        for (i in 0 until 8) set(size - 1 - i, 8, bit(i))
        for (i in 8 until 15) set(8, size - 15 + i, bit(i))
        set(8, size - 8, true)
    }

    private fun drawVersion() {
        if (version < 7) return
        var remainder = version
        repeat(12) { remainder = (remainder shl 1) xor ((remainder ushr 11) * 0x1F25) }
        val bits = (version shl 12) or remainder
        for (i in 0 until 18) {
            val value = (bits ushr i) and 1 != 0
            val a = size - 11 + i % 3
            val b = i / 3
            set(a, b, value)
            set(b, a, value)
        }
    }

    private fun drawCodewords(codewords: IntArray) {
        var i = 0
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (step in 0 until size) for (column in 0..1) {
                val x = right - column
                val upward = (right + 1) and 2 == 0
                val y = if (upward) size - 1 - step else step
                if (!reserved[y][x] && i < codewords.size * 8) {
                    dark[y][x] = (codewords[i ushr 3] ushr (7 - (i and 7))) and 1 != 0
                    i++
                }
            }
            right -= 2
        }
    }

    private fun applyMask(mask: Int) {
        for (y in 0 until size) for (x in 0 until size) {
            val invert = when (mask) {
                0 -> (x + y) % 2 == 0
                1 -> y % 2 == 0
                2 -> x % 3 == 0
                3 -> (x + y) % 3 == 0
                4 -> (x / 3 + y / 2) % 2 == 0
                5 -> x * y % 2 + x * y % 3 == 0
                6 -> (x * y % 2 + x * y % 3) % 2 == 0
                else -> ((x + y) % 2 + x * y % 3) % 2 == 0
            }
            if (invert && !reserved[y][x]) dark[y][x] = !dark[y][x]
        }
    }

    /** Puntos que restan legibilidad: rachas, bloques, figuras parecidas a un ojo y desbalance de color. */
    private fun penalty(): Int {
        var score = 0
        for (line in 0 until size) {
            score += linePenalty { dark[line][it] }
            score += linePenalty { dark[it][line] }
        }
        for (y in 0 until size - 1) for (x in 0 until size - 1) {
            val color = dark[y][x]
            if (color == dark[y][x + 1] && color == dark[y + 1][x] && color == dark[y + 1][x + 1]) score += 3
        }
        val darkCount = dark.sumOf { row -> row.count { it } }
        val total = size * size
        val steps = (abs(darkCount * 20 - total * 10) + total - 1) / total - 1
        return score + max(steps, 0) * 10
    }

    private fun linePenalty(module: (Int) -> Boolean): Int {
        var score = 0
        var run = 0
        for (i in 0 until size) {
            run = if (i > 0 && module(i) == module(i - 1)) run + 1 else 1
            if (run == 5) score += 3 else if (run > 5) score++
        }
        for (i in 0..size - FINDER_LIKE.size) {
            if (FINDER_LIKE.indices.all { module(i + it) == FINDER_LIKE[it] }) {
                val quietBefore = (max(i - 4, 0) until i).none(module)
                val quietAfter = (i + 7 until min(i + 11, size)).none(module)
                if (quietBefore) score += 40
                if (quietAfter) score += 40
            }
        }
        return score
    }

    companion object {
        private const val MASKS = 8
        private const val MAX_VERSION = 40
        private val FINDER_LIKE = booleanArrayOf(true, false, true, true, true, false, true)

        /** Elige la versión más pequeña en la que caben los tramos. */
        fun encode(segments: List<QrSegment>, level: QrLevel): QrCode {
            for (version in 1..MAX_VERSION) {
                val capacity = dataCodewords(version, level) * 8
                val lengths = segments.map { it.bitLength(version) }
                if (lengths.any { it == null } || lengths.sumOf { it ?: 0 } > capacity) continue

                val bits = BitBuffer()
                segments.forEach { it.appendTo(bits, version) }
                bits.append(0, min(4, capacity - bits.bits.size))
                bits.append(0, (8 - bits.bits.size % 8) % 8)
                var pad = 0xEC
                while (bits.bits.size < capacity) {
                    bits.append(pad, 8)
                    pad = pad xor 0xEC xor 0x11
                }
                return QrCode(version, level, interleave(bits.toCodewords(), version, level))
            }
            throw QrTooLongException()
        }

        internal fun alignmentCenters(version: Int): List<Int> {
            if (version == 1) return emptyList()
            val count = version / 7 + 2
            val step = (version * 8 + count * 3 + 5) / (count * 4 - 4) * 2
            return listOf(6) + (0 until count - 1).map { version * 4 + 10 - it * step }.reversed()
        }

        private fun rawModules(version: Int): Int {
            var result = (16 * version + 128) * version + 64
            if (version >= 2) {
                val align = version / 7 + 2
                result -= (25 * align - 10) * align - 55
                if (version >= 7) result -= 36
            }
            return result
        }

        private fun dataCodewords(version: Int, level: QrLevel): Int =
            rawModules(version) / 8 - level.eccPerBlock[version - 1] * level.blocks[version - 1]

        private fun interleave(data: IntArray, version: Int, level: QrLevel): IntArray {
            val blocks = level.blocks[version - 1]
            val ecc = level.eccPerBlock[version - 1]
            val raw = rawModules(version) / 8
            val shortBlocks = blocks - raw % blocks
            val shortData = raw / blocks - ecc
            val generator = ReedSolomon.generator(ecc)

            var at = 0
            val dataBlocks = List(blocks) { i ->
                val length = shortData + if (i < shortBlocks) 0 else 1
                data.copyOfRange(at, at + length).also { at += length }
            }
            val eccBlocks = dataBlocks.map { ReedSolomon.remainder(it, generator) }
            val out = ArrayList<Int>(raw)
            for (i in 0..shortData) for (block in dataBlocks) if (i < block.size) out += block[i]
            for (i in 0 until ecc) for (block in eccBlocks) out += block[i]
            return out.toIntArray()
        }
    }
}

/** Corrección de errores sobre GF(2^8) con el polinomio 0x11D. */
internal object ReedSolomon {
    fun generator(degree: Int): IntArray {
        val result = IntArray(degree).also { it[degree - 1] = 1 }
        var root = 1
        repeat(degree) {
            for (j in 0 until degree) {
                result[j] = multiply(result[j], root)
                if (j + 1 < degree) result[j] = result[j] xor result[j + 1]
            }
            root = multiply(root, 2)
        }
        return result
    }

    fun remainder(data: IntArray, generator: IntArray): IntArray {
        val result = IntArray(generator.size)
        for (value in data) {
            val factor = value xor result[0]
            result.copyInto(result, 0, 1)
            result[result.lastIndex] = 0
            for (i in generator.indices) result[i] = result[i] xor multiply(generator[i], factor)
        }
        return result
    }

    fun multiply(a: Int, b: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor ((b ushr i) and 1) * a
        }
        return z
    }
}
