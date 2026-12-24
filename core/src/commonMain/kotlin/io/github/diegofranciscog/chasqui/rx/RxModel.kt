package io.github.diegofranciscog.chasqui.rx

import kotlin.math.max

class RxModelException(message: String) : Exception(message)

/**
 * Ejecuta en el propio teléfono la red entrenada en `rxmodel/`: vectores de letras, tres convoluciones y una capa
 * de salida. Son unos 240 mil parámetros en 8 bits, así que no necesita ninguna biblioteca de inferencia.
 */
class RxModel private constructor(private val tensors: Map<String, Tensor>) {
    private val embed = tensor("embed")
    private val convolutions = DILATIONS.indices.map { tensor("conv${it}_w") to tensor("conv${it}_b") }
    private val outWeights = tensor("out_w")
    private val outBias = tensor("out_b")

    private fun tensor(name: String): Tensor = tensors[name] ?: throw RxModelException("Al modelo le falta $name")

    internal fun tag(tokens: List<String>): List<String> {
        if (tokens.isEmpty()) return emptyList()
        return tokens.chunked(MAX_TOKENS).flatMap { decode(logits(it)) }
    }

    internal fun logits(tokens: List<String>): Array<FloatArray> {
        var x = Array(tokens.size) { embedding(tokens, it) }
        convolutions.forEachIndexed { i, (weights, bias) ->
            val y = convolve(x, weights, bias, DILATIONS[i])
            if (i > 0) for (t in y.indices) for (c in y[t].indices) y[t][c] += x[t][c]
            x = y
        }
        val tags = outWeights.shape[1]
        return Array(tokens.size) { t ->
            FloatArray(tags) { tag ->
                var sum = outBias.values[tag]
                for (c in x[t].indices) sum += x[t][c] * outWeights.values[c * tags + tag]
                sum
            }
        }
    }

    private fun embedding(tokens: List<String>, index: Int): FloatArray {
        val size = embed.shape[1]
        val ids = RxFeatures.of(tokens, index)
        val out = FloatArray(size)
        for (id in ids) for (c in 0 until size) out[c] += embed.values[id * size + c]
        for (c in 0 until size) out[c] /= max(ids.size, 1)
        return out
    }

    /** Convolución de una dimensión con relleno de ceros, dilatación y ReLU. */
    private fun convolve(x: Array<FloatArray>, weights: Tensor, bias: Tensor, dilation: Int): Array<FloatArray> {
        val (width, inputs, outputs) = weights.shape
        val before = (width - 1) * dilation / 2
        return Array(x.size) { t ->
            val out = bias.values.copyOf()
            for (k in 0 until width) {
                val source = x.getOrNull(t - before + k * dilation) ?: continue
                for (i in 0 until inputs) {
                    val value = source[i]
                    if (value == 0f) continue
                    val at = (k * inputs + i) * outputs
                    for (o in 0 until outputs) out[o] += value * weights.values[at + o]
                }
            }
            for (o in out.indices) if (out[o] < 0f) out[o] = 0f
            out
        }
    }

    /** Viterbi con una sola regla: `I-X` solo puede seguir a `B-X` o a `I-X`. */
    private fun decode(logits: Array<FloatArray>): List<String> {
        val tags = RxFeatures.TAGS
        val back = Array(logits.size) { IntArray(tags.size) }
        var score = FloatArray(tags.size) { if (tags[it].startsWith("I-")) Float.NEGATIVE_INFINITY else logits[0][it] }
        for (t in 1 until logits.size) {
            score = FloatArray(tags.size) { tag ->
                var best = 0
                var bestScore = Float.NEGATIVE_INFINITY
                for (previous in tags.indices) {
                    if (score[previous] > bestScore && follows(tags[previous], tags[tag])) {
                        best = previous
                        bestScore = score[previous]
                    }
                }
                back[t][tag] = best
                bestScore + logits[t][tag]
            }
        }
        var at = score.indices.maxBy { score[it] }
        val path = IntArray(logits.size)
        for (t in logits.lastIndex downTo 0) {
            path[t] = at
            at = back[t][at]
        }
        return path.map { tags[it] }
    }

    private fun follows(previous: String, tag: String): Boolean =
        !tag.startsWith("I-") || (previous != "O" && previous.substring(2) == tag.substring(2))

    private class Tensor(val shape: IntArray, val values: FloatArray)

    companion object {
        internal const val MAX_TOKENS = 256
        private const val MAGIC = "RXM1"
        private val DILATIONS = intArrayOf(1, 2, 4)

        /** Lee `rxmodel.bin`. El formato está descrito en `rxmodel/export.py`. */
        fun load(bytes: ByteArray): RxModel {
            val reader = Reader(bytes)
            if (reader.text(MAGIC.length) != MAGIC) throw RxModelException("El archivo no es un modelo de recetas")
            val tensors = buildMap {
                repeat(reader.byte()) {
                    val name = reader.text(reader.byte())
                    val shape = IntArray(reader.byte()) { reader.int() }
                    val scale = Float.fromBits(reader.int())
                    val size = shape.fold(1) { total, side -> total * side }
                    put(name, Tensor(shape, FloatArray(size) { reader.signedByte() * scale }))
                }
            }
            return RxModel(tensors)
        }
    }

    private class Reader(private val bytes: ByteArray) {
        private var at = 0

        fun signedByte(): Byte = bytes.getOrNull(at++) ?: throw RxModelException("El modelo está incompleto")

        fun byte(): Int = signedByte().toInt() and 0xFF

        fun int(): Int = byte() or (byte() shl 8) or (byte() shl 16) or (byte() shl 24)

        fun text(length: Int): String = CharArray(length) { byte().toChar() }.concatToString()
    }
}
