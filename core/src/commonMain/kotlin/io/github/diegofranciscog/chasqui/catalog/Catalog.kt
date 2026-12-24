package io.github.diegofranciscog.chasqui.catalog

import io.github.diegofranciscog.chasqui.model.CodeSystem
import io.github.diegofranciscog.chasqui.model.Concept
import io.github.diegofranciscog.chasqui.model.PartialDate
import kotlin.concurrent.Volatile

data class MedicineEntry(val atc: String, val name: String, val strengths: List<String>) {
    fun toConcept(): Concept = Concept(name, CodeSystem.ATC, atc)
}

/** Un alérgeno puede ser un grupo de medicinas ([atcGroups]) o algo que no es medicina, como el látex. */
data class AllergenEntry(val concept: Concept, val atcGroups: List<String>)

data class LabEntry(val concept: Concept, val unit: String?)

/**
 * Diccionarios que viajan dentro de la app y de la web, para leer un QR sin internet.
 * [install] pone encima la última lista oficial descargada.
 */
object Catalog {
    private val builtIn: List<MedicineEntry> by lazy {
        rows(CatalogData.medicines).map { (atc, name, strengths) ->
            MedicineEntry(atc, name, strengths.split(';').filter { it.isNotBlank() })
        }
    }

    @Volatile
    private var installed: Installed? = null

    /** Última lista oficial instalada, con sus fechas; null si solo está la que vino con la app. */
    val official: OfficialCatalog? get() = installed?.catalog

    val medicines: List<MedicineEntry> get() = installed?.medicines ?: builtIn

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
            (conditions + vaccines + labs.map { it.concept } + builtIn.map { it.toConcept() }).forEach {
                put(it.key(), it.text)
            }
        }
    }

    /** Nombre en español de un código, o null si el diccionario no lo trae. */
    fun nameOf(system: CodeSystem, code: String): String? =
        installed?.names?.get(code)?.takeIf { system == CodeSystem.ATC } ?: index[system to code]

    /** Reemplaza la lista anterior completa. Lo que ya no está en el cuadro nacional conserva su nombre. */
    fun install(catalog: OfficialCatalog) {
        installed = Installed(catalog, builtIn)
    }

    /** Vuelve a la lista que vino con la app. */
    fun reset() {
        installed = null
    }

    /** Reportes de ARCSA sobre esa medicina o su grupo, el más nuevo primero. */
    fun reportsFor(medicine: Concept): List<SafetyReport> {
        val reports = official?.safetyReports?.items.orEmpty()
        val code = medicine.code?.takeIf { medicine.system == CodeSystem.ATC }
        val words = medicine.text.words()
        return reports.filter { report ->
            when {
                report.general -> false
                report.atc.isEmpty() -> words.isNotEmpty() && report.title.words().containsAll(words)
                else -> code != null && report.atc.any { code.startsWith(it) }
            }
        }.sortedByDescending { it.date }
    }

    /** Busca medicinas por nombre, sin importar tildes ni mayúsculas. */
    fun searchMedicines(query: String, limit: Int = 8): List<MedicineEntry> =
        search(medicines.distinctBy { it.name.foldAccents() to it.strengths }, query, limit) { it.name }

    /** Presentaciones de una medicina cuyo nombre se repite: la aspirina de 100 mg no se usa como la de 500 mg. */
    fun presentationOf(medicine: Concept): String? {
        val entry = medicines.firstOrNull { it.atc == medicine.code } ?: return null
        val repeated = medicines.any { it.atc != entry.atc && it.name.equals(entry.name, ignoreCase = true) }
        return if (repeated) entry.strengths.take(SHOWN_STRENGTHS).joinToString(", ").ifEmpty { null } else null
    }

    /**
     * Elige entre medicinas que se llaman igual: la que viene en esa presentación y, si ninguna la trae,
     * la que no es crema ni gotas, que son las que llevan su uso entre paréntesis.
     */
    fun sameNamed(candidates: List<MedicineEntry>, strength: String?): MedicineEntry? =
        candidates.minWithOrNull(compareBy({ strength !in it.strengths }, { it.name.length }))

    /** La medicina que se llama exactamente así, sin importar tildes ni mayúsculas. */
    fun medicineNamed(name: String, strength: String? = null): MedicineEntry? {
        val wanted = name.trim().foldAccents()
        return sameNamed(medicines.filter { it.name.foldAccents() == wanted }, strength)
    }

    fun searchAllergens(query: String, limit: Int = 8): List<AllergenEntry> =
        search(allergens, query, limit) { it.concept.text }

    fun searchConditions(query: String, limit: Int = 8): List<Concept> = search(conditions, query, limit) { it.text }

    /** El último reporte sobre esa medicina, si es de los tres años anteriores a [year]. Uno viejo alarma sin ayudar. */
    fun recentReport(medicine: Concept, year: Int): SafetyReport? =
        reportsFor(medicine).firstOrNull()?.takeIf { it.date >= PartialDate("${year - RECENT_YEARS}") }

    private const val RECENT_YEARS = 3
    private const val SHOWN_STRENGTHS = 3

    private fun Concept.key(): Pair<CodeSystem, String> = checkNotNull(system) to checkNotNull(code)

    private fun <T> search(items: List<T>, query: String, limit: Int, text: (T) -> String): List<T> {
        val wanted = query.foldAccents()
        if (wanted.isBlank()) return emptyList()
        return items.mapNotNull { item ->
            val at = text(item).foldAccents().indexOf(wanted)
            if (at < 0) null else item to at
        }.sortedBy { (_, at) -> at }.take(limit).map { (item, _) -> item }
    }

    private fun String.words(): Set<String> = foldAccents().split(NOT_A_WORD).filter { it.length > 3 }.toSet()

    private val NOT_A_WORD = Regex("[^a-z0-9]+")

    /** Lista oficial ya mezclada con la de la app, para no repetir el trabajo en cada búsqueda. */
    private class Installed(val catalog: OfficialCatalog, builtIn: List<MedicineEntry>) {
        val medicines: List<MedicineEntry> = run {
            val before = builtIn.associateBy { it.atc }
            val current = catalog.medicines?.items.orEmpty().associate {
                it.atc to MedicineEntry(it.atc, it.name, (it.strengths + before[it.atc]?.strengths.orEmpty()).distinct())
            }
            (before + current).values.toList()
        }
        val names: Map<String, String> = medicines.associate { it.atc to it.name }
    }

    private fun concepts(table: String, system: CodeSystem): List<Concept> =
        rows(table).map { (code, name) -> Concept(name, system, code) }

    private fun rows(table: String): List<List<String>> =
        table.lineSequence().filter { it.isNotBlank() }.map { it.split('\t') }.toList()
}
