package io.github.diegofranciscog.chasqui.rx

import io.github.diegofranciscog.chasqui.catalog.foldAccents

/** Separación en palabras y rasgos. Repite `rxmodel/tokens.py`: si cambia una, cambia la otra. */
internal object RxFeatures {
    const val BUCKETS = 4096
    private const val MAX_FEATURES = 40
    private const val FNV_OFFSET = 0x811C9DC5u
    private const val FNV_PRIME = 0x01000193u

    val ENTITIES = RxEntity.entries
    val TAGS: List<String> = listOf("O") + ENTITIES.flatMap { listOf("B-$it", "I-$it") }

    fun tokenize(text: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val end = when {
                c == '\n' -> i + 1
                c.isWhitespace() -> {
                    i++
                    continue
                }
                c in '0'..'9' -> numberEnd(text, i)
                c.isLetter() -> text.endOf(i) { it.isLetter() }
                else -> i + 1
            }
            out += text.substring(i, end)
            i = end
        }
        return out
    }

    private fun numberEnd(text: String, start: Int): Int {
        val whole = text.endOf(start) { it in '0'..'9' }
        val hasDecimals = whole + 1 < text.length && text[whole] in ".," && text[whole + 1] in '0'..'9'
        return if (hasDecimals) text.endOf(whole + 1) { it in '0'..'9' } else whole
    }

    private inline fun String.endOf(start: Int, accept: (Char) -> Boolean): Int {
        var end = start
        while (end < length && accept(this[end])) end++
        return end
    }

    /** Casillas de la tabla de vectores que describen una palabra: sus letras y su forma. */
    fun of(tokens: List<String>, index: Int): IntArray {
        val word = tokens[index]
        val names = mutableListOf<String>()
        when {
            word == "\n" -> names += "#newline"
            word[0] in '0'..'9' -> {
                val whole = word.takeWhile { it in '0'..'9' }
                names += "#number"
                names += if (whole.length == 1) "#small" else "#digits${minOf(whole.length, 5)}"
                if (whole.length != word.length) names += "#decimal"
                if (word.length <= 2) names += "=$word"
            }
            !word[0].isLetter() -> {
                names += "#symbol"
                names += "=$word"
            }
            else -> addWord(word, names)
        }
        if (index == 0 || tokens[index - 1] == "\n") names += "#line-start"
        return IntArray(minOf(names.size, MAX_FEATURES)) { (fnv1a(names[it]) % BUCKETS.toUInt()).toInt() }
    }

    private fun addWord(word: String, names: MutableList<String>) {
        val plain = "<${word.foldAccents()}>"
        names += "=$plain"
        for (n in 2..4) for (i in 0..plain.length - n) names += plain.substring(i, i + n)
        names += "#length${minOf(word.length, 8)}"
        val allCaps = word == word.uppercase() && word != word.lowercase()
        if (allCaps) names += "#upper" else if (word[0].isUpperCase()) names += "#capital"
    }

    private fun fnv1a(text: String): UInt =
        text.encodeToByteArray().fold(FNV_OFFSET) { hash, byte -> (hash xor byte.toUByte().toUInt()) * FNV_PRIME }
}

enum class RxEntity { DRUG, STRENGTH, FORM, QUANTITY, TAKE, FREQUENCY, DURATION, ROUTE }
