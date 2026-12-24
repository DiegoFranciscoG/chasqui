@file:OptIn(ExperimentalJsExport::class)

package io.github.diegofranciscog.chasqui.web

import io.github.diegofranciscog.chasqui.card.CardCode
import io.github.diegofranciscog.chasqui.card.DeviceKey
import io.github.diegofranciscog.chasqui.card.EmergencyCardBuilder
import io.github.diegofranciscog.chasqui.card.HealthCard
import io.github.diegofranciscog.chasqui.card.HealthCardException
import io.github.diegofranciscog.chasqui.card.Origin
import io.github.diegofranciscog.chasqui.catalog.Catalog
import io.github.diegofranciscog.chasqui.catalog.CatalogFormatException
import io.github.diegofranciscog.chasqui.catalog.CatalogSource
import io.github.diegofranciscog.chasqui.catalog.Listing
import io.github.diegofranciscog.chasqui.catalog.OfficialCatalog
import io.github.diegofranciscog.chasqui.catalog.SafetyReport
import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.fhir.SummaryFormatException
import io.github.diegofranciscog.chasqui.fhir.SummaryReader
import io.github.diegofranciscog.chasqui.link.HealthLink
import io.github.diegofranciscog.chasqui.link.HealthLinkException
import io.github.diegofranciscog.chasqui.link.SealedFile
import io.github.diegofranciscog.chasqui.model.Allergy
import io.github.diegofranciscog.chasqui.model.Concept
import io.github.diegofranciscog.chasqui.model.Condition
import io.github.diegofranciscog.chasqui.model.Immunization
import io.github.diegofranciscog.chasqui.model.Knowledge
import io.github.diegofranciscog.chasqui.model.LabResult
import io.github.diegofranciscog.chasqui.model.Medication
import io.github.diegofranciscog.chasqui.model.PatientSummary
import io.github.diegofranciscog.chasqui.model.Person
import io.github.diegofranciscog.chasqui.qr.QrCode
import io.github.diegofranciscog.chasqui.qr.QrLevel
import io.github.diegofranciscog.chasqui.safety.MedicationSafety
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.js.Promise

/*
 * Lo que la página para médicos usa del núcleo. Entra y sale texto JSON: los tipos de Kotlin no se traducen bien a
 * TypeScript y así el contrato queda a la vista en `viewer/src/lib/core.ts`.
 */

@Serializable
private class Opened(
    val origin: String,
    val issuer: String?,
    val issuedAt: Long?,
    val person: Person,
    val allergies: List<Allergy>,
    val medications: List<Medication>,
    val conditions: List<Condition>,
    val results: List<LabResult>,
    val immunizations: List<Immunization>,
    val allergyKnowledge: Knowledge,
    val medicationKnowledge: Knowledge,
    val conditionKnowledge: Knowledge,
    val alerts: List<Alert>,
    /** Reporte de ARCSA por identificador de medicina. */
    val reports: Map<String, SafetyReport>,
    val skipped: Int,
    val fhir: String,
)

@Serializable
private class Alert(val kind: String, val medicine: String, val because: String)

/** Lo que una persona escribe en la página. No se guarda: vive hasta que cierra la pestaña. */
@Serializable
private class Draft(
    val person: Person,
    val allergies: List<Allergy>,
    val medications: List<Medication>,
    val conditions: List<Condition>,
    val noKnownAllergies: Boolean,
    val noMedications: Boolean,
    val noConditions: Boolean,
) {
    fun toSummary() = PatientSummary(
        person, allergies, medications, conditions,
        noKnownAllergies = noKnownAllergies, noMedications = noMedications, noConditions = noConditions,
    )
}

@Serializable
private class Suggestion(val concept: Concept, val strengths: List<String> = emptyList(), val presentation: String? = null)

@Serializable
private class InstalledMedicines(val source: CatalogSource, val readOn: String, val count: Int)

@Serializable
private class InstalledCatalog(val medicines: InstalledMedicines?, val reports: Listing<SafetyReport>?)

@Serializable
private class LinkInfo(val url: String, val expiresAt: Long?, val passcodeRequired: Boolean, val label: String?)

@Serializable
private class Drawing(val size: Int, val path: String)

private const val SMART_HEALTH_CARD = "application/smart-health-card"

private val json = Json {
    encodeDefaults = true
    explicitNulls = true
}

/** Abre un código `shc:/`. */
@JsExport
fun openCard(code: String, nowSeconds: Double): Promise<String> = promise {
    val card = HealthCard.open(CardCode.decode(code), nowSeconds.toLong())
    describe(card.bundleJson, card.origin.name, card.issuer, card.issuedAt, nowSeconds)
}

/** Lee lo que dice un `shlink:/` sin conectarse todavía, para preguntar por el código de acceso si hace falta. */
@JsExport
fun describeLink(text: String): String = readable {
    val link = HealthLink.parse(text)
    json.encodeToString(LinkInfo.serializer(), LinkInfo(link.url, link.expiresAt, link.passcodeRequired, link.label))
}

/** Descifra el archivo que entregó el servidor con la clave que venía en el enlace. */
@JsExport
fun openLinkFile(text: String, jwe: String, contentType: String, nowSeconds: Double): Promise<String> = promise {
    val content = SealedFile.open(jwe, HealthLink.parse(text).key)
    if (contentType.startsWith(SMART_HEALTH_CARD)) {
        val card = HealthCard.open(firstCredential(content), nowSeconds.toLong())
        describe(card.bundleJson, card.origin.name, card.issuer, card.issuedAt, nowSeconds)
    } else {
        describe(content, "LINK", null, null, nowSeconds)
    }
}

/** Código de la paciente ficticia, firmado en el momento con una clave que se descarta. */
@JsExport
fun demoCard(nowSeconds: Double): Promise<String> = promise {
    CardCode.encode(EmergencyCardBuilder.build(DemoPatient, DeviceKey.generate(), nowSeconds.toLong()).jws)
}

private var pageKey: DeviceKey? = null

/** Código de la ficha que la persona escribió en la página. La clave de firma se crea al vuelo y se pierde al cerrar. */
@JsExport
fun writeCard(draft: String, nowSeconds: Double): Promise<String> = promise {
    val summary = try {
        json.decodeFromString(Draft.serializer(), draft).toSummary()
    } catch (e: IllegalArgumentException) {
        throw HealthCardException(e.message ?: "Revisa los datos", e)
    }
    val key = pageKey ?: DeviceKey.generate().also { pageKey = it }
    CardCode.encode(EmergencyCardBuilder.build(summary, key, nowSeconds.toLong()).jws)
}

/** Pone al día las medicinas y los reportes de ARCSA. Falla sin cambiar nada si el archivo no es el esperado. */
@JsExport
fun installCatalog(text: String): String = readable {
    val catalog = OfficialCatalog.parse(text)
    Catalog.install(catalog)
    val medicines = catalog.medicines?.let { InstalledMedicines(it.source, it.readOn, it.items.size) }
    json.encodeToString(InstalledCatalog.serializer(), InstalledCatalog(medicines, catalog.safetyReports))
}

/** Vuelve a la lista que viene con la página. */
@JsExport
fun resetCatalog() = Catalog.reset()

/** Sugerencias para `medicine`, `allergen` o `condition` mientras la persona escribe. */
@JsExport
fun suggest(kind: String, query: String): String {
    val found = when (kind) {
        "medicine" -> Catalog.searchMedicines(query).map {
            Suggestion(it.toConcept(), it.strengths, Catalog.presentationOf(it.toConcept()))
        }
        "allergen" -> Catalog.searchAllergens(query).map { Suggestion(it.concept) }
        "condition" -> Catalog.searchConditions(query).map { Suggestion(it) }
        else -> emptyList()
    }
    return json.encodeToString(ListSerializer(Suggestion.serializer()), found)
}

/** Dibujo del código como trazo SVG, en filas de cuadros seguidos para que el archivo sea pequeño. */
@JsExport
fun drawCard(code: String): String = readable {
    val qr = QrCode.encode(CardCode.segments(CardCode.decode(code)), QrLevel.LOW)
    val path = buildString {
        for (y in 0 until qr.size) {
            var x = 0
            while (x < qr.size) {
                val from = x
                while (x < qr.size && qr[x, y]) x++
                if (x > from) append("M$from ${y}h${x - from}v1H${from}z") else x++
            }
        }
    }
    json.encodeToString(Drawing.serializer(), Drawing(qr.size, path))
}

private fun firstCredential(content: String): String = try {
    val cards = json.parseToJsonElement(content).jsonObject["verifiableCredential"] as? JsonArray
    cards?.firstOrNull()?.jsonPrimitive?.content ?: throw HealthCardException("El archivo no trae ninguna tarjeta de salud")
} catch (e: SerializationException) {
    throw HealthCardException("El archivo no trae ninguna tarjeta de salud", e)
}

private const val SECONDS_PER_YEAR = 31_556_952.0

private fun describe(bundle: String, origin: String, issuer: String?, issuedAt: Long?, nowSeconds: Double): String {
    val read = SummaryReader.read(bundle)
    val summary = read.summary
    val alerts = MedicationSafety.check(summary).map { Alert(it.kind.name, it.medicine, it.because) }
    val year = 1970 + (nowSeconds / SECONDS_PER_YEAR).toInt()
    val reports = summary.medications.filter { it.active }
        .mapNotNull { medication -> Catalog.recentReport(medication.medicine, year)?.let { medication.id to it } }.toMap()
    val opened = Opened(
        origin, issuer, issuedAt, summary.person, summary.allergies, summary.medications, summary.conditions,
        summary.results, summary.immunizations, summary.allergyKnowledge, summary.medicationKnowledge,
        summary.conditionKnowledge, alerts, reports, read.skipped, bundle,
    )
    return json.encodeToString(Opened.serializer(), opened)
}

private fun promise(block: suspend () -> String): Promise<String> = Promise { resolve, reject ->
    block.startCoroutine(Continuation(EmptyCoroutineContext) { result ->
        result.fold(resolve) { reject(it.toJsError()) }
    })
}

private fun readable(block: () -> String): String = try {
    block()
} catch (e: Exception) {
    throw e.toJsError()
}

/** Los mensajes propios están escritos para el médico; cualquier otro error se resume, porque podría citar datos. */
private fun Throwable.toJsError(): Throwable = when (this) {
    is HealthCardException, is HealthLinkException, is SummaryFormatException, is CatalogFormatException -> Error(message)
    else -> Error("No se pudo abrir el código")
}
