package io.github.diegofranciscog.chasqui.catalog

import io.github.diegofranciscog.chasqui.model.CodeSystem
import io.github.diegofranciscog.chasqui.model.Concept

data class MedicineEntry(val atc: String, val name: String, val strengths: List<String>) {
    fun toConcept(): Concept = Concept(name, CodeSystem.ATC, atc)
}

/** Un alérgeno puede ser un grupo de medicinas ([atcGroups]) o algo que no es medicina, como el látex. */
data class AllergenEntry(val concept: Concept, val atcGroups: List<String>)

data class LabEntry(val concept: Concept, val unit: String?)

/** Diccionarios que viajan dentro de la app y de la web, para leer un QR sin internet. */
object Catalog {
    val medicines: List<MedicineEntry> by lazy {
        rows(CatalogData.medicines).map { (atc, name, strengths) ->
            MedicineEntry(atc, name, strengths.split(';').filter { it.isNotBlank() })
        }
    }

    val conditions: List<Concept> by lazy { concepts(CatalogData.conditions, CodeSystem.ICD10) }

    val vaccines: List<Concept> by lazy { concepts(CatalogData.vaccines, CodeSystem.ATC) }

    val allergens: List<AllergenEntry> by lazy {
        rows(CatalogData.allergens).map { (system, code, name, groups) ->
            val codeSystem = if (system == "atc") CodeSystem.ATC else CodeSystem.ALLERGEN
            AllergenEntry(Concept(name, codeSystem, code), groups.split(';').filter { it.isNotBlank() })
        }
    }

    val labs: List<LabEntry> by lazy {
        rows(CatalogData.labs).map { (code, name, unit) ->
            LabEntry(Concept(name, CodeSystem.LOINC, code), unit.ifBlank { null })
        }
    }

    private val index: Map<Pair<CodeSystem, String>, String> by lazy {
        buildMap {
            allergens.forEach { put(it.concept.key(), it.concept.text) }
            (conditions + vaccines + labs.map { it.concept } + medicines.map { it.toConcept() }).forEach {
                put(it.key(), it.text)
            }
        }
    }

    /** Nombre en español de un código, o null si el diccionario no lo trae. */
    fun nameOf(system: CodeSystem, code: String): String? = index[system to code]

    /** Busca medicinas por nombre, sin importar tildes ni mayúsculas. */
    fun searchMedicines(query: String, limit: Int = 8): List<MedicineEntry> =
        search(medicines, query, limit) { it.name }

    fun searchConditions(query: String, limit: Int = 8): List<Concept> = search(conditions, query, limit) { it.text }

    private fun Concept.key(): Pair<CodeSystem, String> = checkNotNull(system) to checkNotNull(code)

    private fun <T> search(items: List<T>, query: String, limit: Int, text: (T) -> String): List<T> {
        val wanted = query.foldAccents()
        if (wanted.isBlank()) return emptyList()
        return items.mapNotNull { item ->
            val at = text(item).foldAccents().indexOf(wanted)
            if (at < 0) null else item to at
        }.sortedBy { (_, at) -> at }.take(limit).map { (item, _) -> item }
    }

    private fun concepts(csv: String, system: CodeSystem): List<Concept> =
        rows(csv).map { (code, name) -> Concept(name, system, code) }

    private fun rows(csv: String): List<List<String>> =
        csv.lineSequence().filter { it.isNotBlank() }.map { it.split(',') }.toList()
}
