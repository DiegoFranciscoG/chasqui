package io.github.diegofranciscog.chasqui.catalog

import io.github.diegofranciscog.chasqui.model.Concept
import io.github.diegofranciscog.chasqui.model.PartialDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class CatalogFormatException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

/** De dónde salió una lista. */
@Serializable
data class CatalogSource(val name: String, val url: String)

/** Una lista con su origen y el día en que se leyó. */
@Serializable
data class Listing<T>(val source: CatalogSource, val readOn: String, val items: List<T>)

@Serializable
data class OfficialMedicine(val atc: String, val name: String, val strengths: List<String> = emptyList())

/** Reporte de farmacovigilancia de ARCSA. [atc] trae códigos completos o grupos; vacío si no se reconoció la medicina. */
@Serializable
data class SafetyReport(
    val title: String,
    val date: PartialDate,
    val url: String,
    val number: Int? = null,
    val atc: List<String> = emptyList(),
    /** El título no deja saber de qué medicina habla: sale en la lista, nunca junto a una medicina. */
    val general: Boolean = false,
)

/**
 * Archivo que publica la corrida programada (`sources/`) después de leer las páginas oficiales.
 * Si una fuente no respondió, su lista llega con la fecha de la última lectura buena, o no llega.
 */
@Serializable
data class OfficialCatalog(
    val version: Int,
    val checkedOn: PartialDate,
    val medicines: Listing<OfficialMedicine>? = null,
    val safetyReports: Listing<SafetyReport>? = null,
) {
    companion object {
        const val VERSION = 1
        private val ATC = Regex("[A-Z]\\d{2}[A-Z]{2}(\\d{2})?")
        private val ATC_GROUP = Regex("[A-Z]\\d{2}([A-Z]([A-Z](\\d{2})?)?)?")

        /** Solo páginas del Estado ecuatoriano: el enlace se muestra a la persona. */
        private val OFFICIAL_URL = Regex("https?://([a-z0-9-]+\\.)+gob\\.ec(/[^\\s\"'<>]*)?", RegexOption.IGNORE_CASE)
        private val json = Json { ignoreUnknownKeys = true }

        /** Lee y comprueba el archivo completo. Si algo no cuadra se rechaza todo y se sigue con la lista anterior. */
        fun parse(text: String): OfficialCatalog = try {
            json.decodeFromString(serializer(), text).also { it.check() }
        } catch (e: IllegalArgumentException) {
            throw CatalogFormatException("La lista descargada no se pudo leer", e)
        }

        private fun OfficialCatalog.check() {
            require(version == VERSION) { "versión $version" }
            listOfNotNull(medicines, safetyReports).forEach { list ->
                require(PartialDate.isValid(list.readOn)) { "fecha de lectura" }
                require(OFFICIAL_URL.matches(list.source.url)) { "origen ${list.source.url}" }
            }
            medicines?.items?.forEach {
                require(ATC.matches(it.atc)) { "código ${it.atc}" }
                require(it.name.isNotBlank() && it.name.length <= Concept.MAX_TEXT) { "nombre de ${it.atc}" }
            }
            safetyReports?.items?.forEach { report ->
                require(OFFICIAL_URL.matches(report.url)) { "enlace ${report.url}" }
                require(report.title.isNotBlank()) { "título" }
                require(report.atc.all { ATC_GROUP.matches(it) }) { "código en ${report.title}" }
            }
        }
    }
}
