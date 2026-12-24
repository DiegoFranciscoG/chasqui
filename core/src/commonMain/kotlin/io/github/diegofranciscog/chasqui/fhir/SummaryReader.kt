package io.github.diegofranciscog.chasqui.fhir

import io.github.diegofranciscog.chasqui.catalog.Catalog
import io.github.diegofranciscog.chasqui.model.Allergy
import io.github.diegofranciscog.chasqui.model.CodeSystem
import io.github.diegofranciscog.chasqui.model.Concept
import io.github.diegofranciscog.chasqui.model.Condition
import io.github.diegofranciscog.chasqui.model.EmergencyContact
import io.github.diegofranciscog.chasqui.model.Immunization
import io.github.diegofranciscog.chasqui.model.LabResult
import io.github.diegofranciscog.chasqui.model.Medication
import io.github.diegofranciscog.chasqui.model.PartialDate
import io.github.diegofranciscog.chasqui.model.PatientSummary
import io.github.diegofranciscog.chasqui.model.Person
import io.github.diegofranciscog.chasqui.model.Severity
import io.github.diegofranciscog.chasqui.model.Sex
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.jsonPrimitive

class SummaryFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Resultado de leer un Bundle. [skipped] cuenta lo que venía y no se pudo mostrar: nunca se omite en silencio. */
data class ReadSummary(val summary: PatientSummary, val skipped: Int)

/** Lee un Bundle FHIR R4, sea el documento completo o la colección mínima del QR. */
object SummaryReader {
    fun read(json: String): ReadSummary {
        val bundle = try {
            FhirJson.decodeFromString(Bundle.serializer(), json)
        } catch (e: SerializationException) {
            throw SummaryFormatException("El contenido no es un resumen FHIR válido", e)
        } catch (e: IllegalArgumentException) {
            throw SummaryFormatException("El contenido no es un resumen FHIR válido", e)
        }
        val resources = bundle.entry.map { it.resource }
        val patients = resources.filterIsInstance<PatientResource>()
        val patient = patients.singleOrNull()
            ?: throw SummaryFormatException("El resumen debe tener un solo paciente y trae ${patients.size}")
        return Collector(resources).collect(patient)
    }

    private class Collector(private val resources: List<Resource>) {
        private var skipped = 0
        private var nextId = 0

        fun collect(patient: PatientResource): ReadSummary {
            val valid = resources.filterNot { it.isMistake() }
            val observations = valid.filterIsInstance<ObservationResource>()
            val (blood, labs) = observations.partition { it.code.hasCode(CodeSystem.LOINC, SummaryBundle.BLOOD_TYPE_LOINC) }
            val allergies = resources.filterIsInstance<AllergyIntoleranceResource>()
            val medications = valid.filterIsInstance<MedicationStatementResource>()
            val conditions = resources.filterIsInstance<ConditionResource>()
            val sections = resources.filterIsInstance<CompositionResource>().flatMap { it.section }
            skipped += resources.count { it is UnknownResource || it.isMistake() }

            val summary = PatientSummary(
                person = person(patient, blood.firstOrNull()?.valueString),
                allergies = allergies.filterNot { it.code.isNone() }.read(::allergy),
                medications = medications.filterNot { it.medicationCodeableConcept.isNone() }.read(::medication),
                conditions = conditions.filterNot { it.code.isNone() }.read(::condition),
                results = labs.read(::result),
                immunizations = valid.filterIsInstance<ImmunizationResource>().read(::immunization),
                noKnownAllergies = allergies.any { it.code.isNone() } || sections.saysNone("48765-2"),
                noMedications = medications.any { it.medicationCodeableConcept.isNone() } || sections.saysNone("10160-0"),
                noConditions = conditions.any { it.code.isNone() } || sections.saysNone("11450-4"),
            )
            return ReadSummary(summary, skipped)
        }

        private fun <T, R : Any> List<T>.read(convert: (T) -> R?): List<R> = mapNotNull { item ->
            convert(item).also { if (it == null) skipped++ }
        }

        private fun id() = (nextId++).toString()

        private fun person(patient: PatientResource, bloodType: String?): Person {
            val name = patient.name.firstOrNull()
            val birthDate = PartialDate.orNull(patient.birthDate)
            if (name == null || birthDate == null) {
                throw SummaryFormatException("El resumen no trae el nombre o la fecha de nacimiento")
            }
            val contact = patient.contact.firstOrNull()
            val phone = contact?.telecom?.firstOrNull { it.system == "phone" }?.value
            val contactName = contact?.name?.text
            return Person(
                givenName = name.given.joinToString(" ").ifBlank { name.text ?: UNNAMED },
                familyName = name.family ?: UNNAMED,
                birthDate = birthDate,
                sex = when (patient.gender) {
                    "female" -> Sex.FEMALE
                    "male" -> Sex.MALE
                    "other" -> Sex.OTHER
                    else -> Sex.UNKNOWN
                },
                bloodType = bloodType.takeIf { it in Person.BLOOD_TYPES },
                emergencyContact = if (contactName != null && phone != null) EmergencyContact(contactName, phone) else null,
            )
        }

        private fun allergy(r: AllergyIntoleranceResource): Allergy? = concept(r.code)?.let {
            Allergy(
                id = id(),
                substance = it,
                severity = when (r.criticality) {
                    "high" -> Severity.SEVERE
                    "low" -> Severity.MILD
                    else -> Severity.UNKNOWN
                },
                reaction = r.reaction.firstOrNull()?.manifestation?.firstOrNull()?.text,
            )
        }

        private fun medication(r: MedicationStatementResource): Medication? = concept(r.medicationCodeableConcept)?.let {
            Medication(
                id = id(),
                medicine = it,
                dosage = r.dosage.firstOrNull()?.text,
                since = PartialDate.orNull(r.effectivePeriod?.start),
                active = r.status !in INACTIVE_STATUS,
            )
        }

        private fun condition(r: ConditionResource): Condition? = concept(r.code)?.let {
            val status = r.clinicalStatus?.coding?.firstOrNull()?.code
            Condition(id(), it, PartialDate.orNull(r.onsetDateTime), status == null || status in ACTIVE_CONDITION)
        }

        private fun result(r: ObservationResource): LabResult? {
            val test = concept(r.code) ?: return null
            val date = PartialDate.orNull(r.effectiveDateTime?.take(ISO_DAY)) ?: return null
            val value = r.valueQuantity?.value?.jsonPrimitive?.content ?: r.valueString ?: return null
            return LabResult(id(), test, value, r.valueQuantity?.unit, date)
        }

        private fun immunization(r: ImmunizationResource): Immunization? {
            val vaccine = concept(r.vaccineCode) ?: return null
            val date = PartialDate.orNull(r.occurrenceDateTime?.take(ISO_DAY)) ?: return null
            return Immunization(id(), vaccine, date, r.protocolApplied.firstOrNull()?.doseNumberPositiveInt)
        }
    }

    /** Prefiere un código conocido; si el diccionario no lo trae, muestra el código en vez de esconder el dato. */
    private fun concept(value: CodeableConcept?): Concept? {
        if (value == null) return null
        val known = value.coding.firstNotNullOfOrNull { coding ->
            CodeSystem.fromUri(coding.system)?.let { system -> coding.code?.let { Triple(system, it, coding.display) } }
        }
        if (known != null) {
            val (system, code, display) = known
            val name = value.text ?: display ?: Catalog.nameOf(system, code) ?: "Código $code sin nombre en el diccionario"
            return Concept(name.take(Concept.MAX_TEXT), system, code)
        }
        val text = value.text ?: value.coding.firstNotNullOfOrNull { it.display }
        return text?.takeIf { it.isNotBlank() }?.let { Concept(it.take(Concept.MAX_TEXT)) }
    }

    /** Registros que el sistema de origen marcó como error: mostrarlos sería peligroso. */
    private fun Resource.isMistake(): Boolean = when (this) {
        is MedicationStatementResource -> status == MISTAKE
        is ObservationResource -> status == MISTAKE
        is ImmunizationResource -> status != "completed"
        else -> false
    }

    private fun CodeableConcept?.isNone(): Boolean =
        this != null && coding.any { it.system == SummaryBundle.EMPTY_REASON && it.code == "nilknown" }

    private fun CodeableConcept.hasCode(system: CodeSystem, code: String): Boolean =
        coding.any { it.system == system.uri && it.code == code }

    private fun List<Section>.saysNone(loinc: String): Boolean =
        any { it.code.hasCode(CodeSystem.LOINC, loinc) && it.emptyReason.isNone() }

    private const val UNNAMED = "Sin nombre"
    private const val MISTAKE = "entered-in-error"
    private const val ISO_DAY = 10
    private val INACTIVE_STATUS = setOf("completed", "stopped", "not-taken", "on-hold")
    private val ACTIVE_CONDITION = setOf("active", "recurrence", "relapse")
}
