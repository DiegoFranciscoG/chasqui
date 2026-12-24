package io.github.diegofranciscog.chasqui.qr

/** Tramo de un QR. Mezclar modos permite que los dígitos ocupen 3,3 bits en vez de 8. */
class QrSegment private constructor(
    private val mode: Int,
    private val countBits: IntArray,
    private val count: Int,
    private val data: List<Boolean>,
) {
    /** Bits que ocupa en [version], o null si la cantidad no cabe en su campo de longitud. */
    internal fun bitLength(version: Int): Int? {
        val width = countWidth(version)
        return if (count >= 1 shl width) null else MODE_BITS + width + data.size
    }

    internal fun appendTo(bits: BitBuffer, version: Int) {
        bits.append(mode, MODE_BITS)
        bits.append(count, countWidth(version))
        bits.append(data)
    }

    private fun countWidth(version: Int) = countBits[(version + 7) / 17]

    companion object {
        private const val MODE_BITS = 4

        fun bytes(text: String): QrSegment {
            val bits = BitBuffer()
            val bytes = text.encodeToByteArray()
            bytes.forEach { bits.append(it.toInt() and 0xFF, 8) }
            return QrSegment(4, intArrayOf(8, 16, 16), bytes.size, bits.bits)
        }

        fun numeric(digits: String): QrSegment {
            require(digits.all { it in '0'..'9' }) { "Solo dígitos" }
            val bits = BitBuffer()
            digits.chunked(3).forEach { bits.append(it.toInt(), it.length * 3 + 1) }
            return QrSegment(1, intArrayOf(10, 12, 14), digits.length, bits.bits)
        }
    }
}

internal class BitBuffer {
    val bits = ArrayList<Boolean>()

    fun append(value: Int, length: Int) {
        for (i in length - 1 downTo 0) bits += (value ushr i) and 1 != 0
    }

    fun append(other: List<Boolean>) {
        bits += other
    }

    fun toCodewords(): IntArray = IntArray(bits.size / 8) { i ->
        (0 until 8).fold(0) { acc, j -> (acc shl 1) or (if (bits[i * 8 + j]) 1 else 0) }
    }
}
