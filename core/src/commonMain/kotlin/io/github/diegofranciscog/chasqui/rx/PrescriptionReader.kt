package io.github.diegofranciscog.chasqui.rx

import io.github.diegofranciscog.chasqui.catalog.Catalog
import io.github.diegofranciscog.chasqui.catalog.MedicineEntry
import io.github.diegofranciscog.chasqui.catalog.foldAccents

/**
 * Medicina propuesta a partir del texto de una receta. Es un borrador: la app lo muestra junto a la foto y la
 * persona corrige y confirma cada campo antes de guardar.
 */
data class PrescribedMedicine(
    val written: String,
    val match: MedicineEntry?,
    val strength: String?,
    val dosage: String?,
)

/** Convierte el texto que entrega el lector óptico del teléfono en medicinas por revisar. */
class PrescriptionReader(private val model: RxModel) {
    fun read(text: String): List<PrescribedMedicine> {
        val tokens = RxFeatures.tokenize(text)
        val drafts = mutableListOf<Draft>()
        var current: Draft? = null
        for (span in spans(tokens, model.tag(tokens))) {
            if (span.entity == RxEntity.DRUG) {
                // En la receta partida en dos el nombre se repite en las indicaciones: es la misma medicina.
                current = drafts.firstOrNull { similarity(it.name, span.text) >= SAME_NAME }
                    ?: Draft(span.text).also { drafts += it }
            } else {
                current?.add(span)
            }
        }
        return drafts.map(::toMedicine)
    }

    private fun toMedicine(draft: Draft): PrescribedMedicine {
        val form = draft.fields[RxEntity.FORM]
        val take = draft.fields[RxEntity.TAKE]?.let { RxText.take(it, form) }
        val frequency = draft.fields[RxEntity.FREQUENCY]?.let(RxText::frequency)
        val duration = draft.fields[RxEntity.DURATION]?.let(RxText::duration)
        val strength = draft.fields[RxEntity.STRENGTH]?.let(RxText::strength)
        return PrescribedMedicine(
            written = draft.name,
            match = match(draft.name, strength),
            strength = strength,
            dosage = listOfNotNull(take, frequency, duration).joinToString(" ").ifEmpty { null },
        )
    }

    /** Busca el nombre más parecido del catálogo. Si ninguno se parece lo suficiente no propone nada. */
    private fun match(name: String, strength: String?): MedicineEntry? {
        // El cuadro nacional pone sinónimos entre paréntesis, y en una receta casi nunca vienen.
        val scored = Catalog.medicines.map { it to similarity(it.name.substringBefore(" ("), name) }
        val best = scored.maxOf { (_, score) -> score }
        if (best < CATALOG_MATCH) return null
        return Catalog.sameNamed(scored.filter { (_, score) -> score == best }.map { (medicine, _) -> medicine }, strength)
    }

    private class Draft(val name: String) {
        val fields = mutableMapOf<RxEntity, String>()

        /** Vale la primera lectura de cada dato; las repeticiones suelen ser notas del pie. */
        fun add(span: Span) {
            if (span.entity !in fields) fields[span.entity] = span.text
        }
    }

    private data class Span(val entity: RxEntity, val text: String)

    private fun spans(tokens: List<String>, tags: List<String>): List<Span> {
        val out = mutableListOf<Span>()
        var start = 0
        while (start < tags.size) {
            if (!tags[start].startsWith("B-")) {
                start++
                continue
            }
            val entity = RxEntity.valueOf(tags[start].substring(2))
            var end = start + 1
            while (end < tags.size && tags[end] == "I-$entity") end++
            out += Span(entity, RxText.join(tokens.subList(start, end)))
            start = end
        }
        return out
    }

    internal companion object {
        /** Con menos de esto, "Prednisona" y "Prednisolona" se confundirían. */
        const val CATALOG_MATCH = 0.86
        const val SAME_NAME = 0.8

        /** 1 es igual y 0 es totalmente distinto, sin contar tildes ni mayúsculas. */
        fun similarity(a: String, b: String): Double {
            val x = a.foldAccents()
            val y = b.foldAccents()
            val longest = maxOf(x.length, y.length)
            return if (longest == 0) 1.0 else 1.0 - editDistance(x, y).toDouble() / longest
        }

        private fun editDistance(a: String, b: String): Int {
            var previous = IntArray(b.length + 1) { it }
            for (i in a.indices) {
                val row = IntArray(b.length + 1)
                row[0] = i + 1
                for (j in b.indices) {
                    val change = previous[j] + if (a[i] == b[j]) 0 else 1
                    row[j + 1] = minOf(change, previous[j + 1] + 1, row[j] + 1)
                }
                previous = row
            }
            return previous[b.length]
        }
    }
}
