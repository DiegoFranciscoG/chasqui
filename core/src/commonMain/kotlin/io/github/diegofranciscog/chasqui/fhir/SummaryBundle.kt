package io.github.diegofranciscog.chasqui.fhir

import io.github.diegofranciscog.chasqui.model.Allergy
import io.github.diegofranciscog.chasqui.model.CodeSystem
import io.github.diegofranciscog.chasqui.model.Concept
import io.github.diegofranciscog.chasqui.model.Condition
import io.github.diegofranciscog.chasqui.model.Immunization
import io.github.diegofranciscog.chasqui.model.Knowledge
import io.github.diegofranciscog.chasqui.model.LabResult
import io.github.diegofranciscog.chasqui.model.Medication
import io.github.diegofranciscog.chasqui.model.PatientSummary
import io.github.diegofranciscog.chasqui.model.Severity
import io.github.diegofranciscog.chasqui.model.Sex
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.ExperimentalSerializationApi

/** Escribe la ficha como FHIR R4: documento completo (perfil resumen-ec, basado en IPS) o colección mínima para QR. */
object SummaryBundle {
    const val PROFILE_BASE = "https://diegofranciscog.github.io/chasqui/fhir/StructureDefinition/"
    internal const val BLOOD_TYPE_LOINC = "882-1"
    internal const val EMPTY_REASON = "http://terminology.hl7.org/CodeSystem/list-empty-reason"
    private const val UCUM = "http://unitsofmeasure.org"
    private const val DATA_ABSENT = "http://hl7.org/fhir/StructureDefinition/data-absent-reason"
    private const val ALLERGY_STATUS = "http://terminology.hl7.org/CodeSystem/allergyintolerance-clinical"
    private const val CONDITION_STATUS = "http://terminology.hl7.org/CodeSystem/condition-clinical"
    private const val OBSERVATION_CATEGORY = "http://terminology.hl7.org/CodeSystem/observation-category"
    private const val CONTACT_ROLE = "http://terminology.hl7.org/CodeSystem/v2-0131"

    private val pretty = Json(FhirJson) { prettyPrint = true }

    /**
     * Documento FHIR completo. [documentId] y [uuid] entregan identificadores únicos y [timestamp] es un
     * instante ISO 8601 con zona, para que el resultado se pueda repetir en las pruebas.
     */
    fun document(
        summary: PatientSummary,
        documentId: String,
        timestamp: String,
        uuid: () -> String,
        indent: Boolean = false,
    ): String {
        val patientUrl = "urn:uuid:${uuid()}"
        val patient = Reference(patientUrl)
        val allergies = summary.allergies.map { entry(uuid, allergy(it, patient, full = true)) }
        val medications = summary.medications.map { entry(uuid, medication(it, patient, full = true)) }
        val conditions = summary.conditions.map { entry(uuid, condition(it, patient, full = true)) }
        val results = (listOfNotNull(bloodType(summary, patient, full = true)) +
            summary.results.map { result(it, patient, full = true) }).map { entry(uuid, it) }
        val vaccines = summary.immunizations.map { entry(uuid, immunization(it, patient, full = true)) }

        val sections = listOfNotNull(
            section("Problemas de salud", "11450-4", conditions, summary.conditionKnowledge) { conditionLine(it) },
            section("Alergias e intolerancias", "48765-2", allergies, summary.allergyKnowledge) { allergyLine(it) },
            section("Medicinas", "10160-0", medications, summary.medicationKnowledge) { medicationLine(it) },
            section("Vacunas", "11369-6", vaccines, null) { vaccineLine(it) },
            section("Exámenes", "30954-2", results, null) { resultLine(it) },
        )
        val composition = CompositionResource(
            meta = profile("resumen-ec"),
            language = "es",
            text = narrative(listOf("Resumen de salud de ${summary.person.givenName} ${summary.person.familyName}")),
            status = "final",
            type = loinc("60591-5"),
            subject = patient,
            date = timestamp,
            author = listOf(patient),
            title = "Resumen de salud declarado por el paciente",
            section = sections,
        )
        val entries = listOf(
            entry(uuid, composition),
            BundleEntry(patientUrl, patient(summary, full = true)),
        ) + conditions + allergies + medications + vaccines + results
        val bundle = Bundle(
            meta = profile("documento-resumen-ec"),
            identifier = Identifier("urn:ietf:rfc:3986", "urn:uuid:$documentId"),
            type = "document",
            timestamp = timestamp,
            entry = entries,
        )
        return (if (indent) pretty else FhirJson).encodeToString(Bundle.serializer(), bundle)
    }

    /**
     * Colección mínima para un QR: sin `id`, `meta`, textos ni nombres de códigos, como pide SMART Health Cards.
     * El texto se conserva solo cuando el dato no tiene código, porque si no se perdería.
     */
    fun compact(summary: PatientSummary): String {
        val patient = Reference("resource:0")
        val resources = listOf(patient(summary, full = false)) +
            absent(summary, patient) +
            summary.allergies.map { allergy(it, patient, full = false) } +
            summary.medications.filter { it.active }.map { medication(it, patient, full = false) } +
            summary.conditions.map { condition(it, patient, full = false) } +
            listOfNotNull(bloodType(summary, patient, full = false)) +
            summary.results.map { result(it, patient, full = false) } +
            summary.immunizations.map { immunization(it, patient, full = false) }
        val bundle = Bundle(
            type = "collection",
            entry = resources.mapIndexed { i, resource -> BundleEntry("resource:$i", resource) },
        )
        return FhirJson.encodeToString(Bundle.serializer(), bundle)
    }

    /** En el QR no hay secciones: "ninguna conocida" viaja como una alergia, medicina o problema con ese código. */
    private fun absent(summary: PatientSummary, patient: Reference): List<Resource> = listOfNotNull(
        AllergyIntoleranceResource(code = none(), patient = patient)
            .takeIf { summary.allergyKnowledge == Knowledge.NONE_KNOWN },
        MedicationStatementResource(status = "unknown", medicationCodeableConcept = none(), subject = patient)
            .takeIf { summary.medicationKnowledge == Knowledge.NONE_KNOWN },
        ConditionResource(code = none(), subject = patient)
            .takeIf { summary.conditionKnowledge == Knowledge.NONE_KNOWN },
    )

    private fun none() = CodeableConcept(listOf(Coding(EMPTY_REASON, "nilknown")))

    private fun patient(summary: PatientSummary, full: Boolean): PatientResource {
        val person = summary.person
        return PatientResource(
            meta = profile("paciente-ec").takeIf { full },
            name = listOf(HumanName(family = person.familyName, given = person.givenName.split(' '))),
            gender = when (person.sex) {
                Sex.FEMALE -> "female"
                Sex.MALE -> "male"
                Sex.OTHER -> "other"
                Sex.UNKNOWN -> null
            },
            birthDate = person.birthDate.iso,
            contact = listOfNotNull(
                person.emergencyContact?.let {
                    PatientContact(
                        relationship = if (full) listOf(CodeableConcept(listOf(Coding(CONTACT_ROLE, "C")))) else emptyList(),
                        name = HumanName(text = it.name),
                        telecom = listOf(ContactPoint("phone", it.phone)),
                    )
                },
            ),
        )
    }

    private fun allergy(item: Allergy, patient: Reference, full: Boolean) = AllergyIntoleranceResource(
        meta = profile("alergia-ec").takeIf { full },
        clinicalStatus = status(ALLERGY_STATUS, active = true).takeIf { full },
        criticality = when (item.severity) {
            Severity.MILD -> "low"
            Severity.SEVERE -> "high"
            Severity.UNKNOWN -> null
        },
        code = item.substance.toFhir(full),
        patient = patient,
        reaction = item.reaction?.let { listOf(AllergyReaction(listOf(CodeableConcept(text = it)))) }.orEmpty(),
    )

    private fun medication(item: Medication, patient: Reference, full: Boolean): MedicationStatementResource {
        val instructions = listOfNotNull(item.strength, item.dosage).joinToString(", ").ifEmpty { null }
        return MedicationStatementResource(
            meta = profile("medicacion-ec").takeIf { full },
            status = if (item.active) "active" else "completed",
            medicationCodeableConcept = item.medicine.toFhir(full),
            subject = patient,
            effectivePeriod = when {
                item.since != null -> Period(start = item.since.iso)
                full -> Period(extension = listOf(Extension(DATA_ABSENT, "unknown")))
                else -> null
            },
            dosage = listOfNotNull(instructions?.let(::Dosage)),
        )
    }

    private fun condition(item: Condition, patient: Reference, full: Boolean) = ConditionResource(
        meta = profile("problema-ec").takeIf { full },
        clinicalStatus = status(CONDITION_STATUS, item.active).takeIf { full || !item.active },
        code = item.problem.toFhir(full),
        subject = patient,
        onsetDateTime = item.since?.iso,
    )

    private fun result(item: LabResult, patient: Reference, full: Boolean) = ObservationResource(
        meta = profile("examen-ec").takeIf { full },
        status = "final",
        category = if (full) laboratory() else emptyList(),
        code = item.test.toFhir(full),
        subject = patient,
        effectiveDateTime = item.takenOn.iso,
        performer = if (full) listOf(patient) else emptyList(),
        valueQuantity = quantity(item, full),
        valueString = item.value.takeIf { quantity(item, full) == null },
    )

    private fun bloodType(summary: PatientSummary, patient: Reference, full: Boolean): ObservationResource? =
        summary.person.bloodType?.let {
            ObservationResource(
                meta = profile("examen-ec").takeIf { full },
                status = "final",
                category = if (full) laboratory() else emptyList(),
                code = Concept("Grupo sanguíneo ABO y Rh", CodeSystem.LOINC, BLOOD_TYPE_LOINC).toFhir(full),
                subject = patient,
                effectiveAbsent = PrimitiveElement(listOf(Extension(DATA_ABSENT, "unknown"))).takeIf { full },
                performer = if (full) listOf(patient) else emptyList(),
                valueString = it,
            )
        }

    private fun immunization(item: Immunization, patient: Reference, full: Boolean) = ImmunizationResource(
        meta = profile("vacuna-ec").takeIf { full },
        status = "completed",
        vaccineCode = item.vaccine.toFhir(full),
        patient = patient,
        occurrenceDateTime = item.givenOn.iso,
        protocolApplied = listOfNotNull(item.dose?.let { Protocol(it) }),
    )

    private fun laboratory() = listOf(CodeableConcept(listOf(Coding(OBSERVATION_CATEGORY, "laboratory"))))

    @OptIn(ExperimentalSerializationApi::class)
    private fun quantity(item: LabResult, full: Boolean): Quantity? {
        val number = item.value.replace(',', '.').takeIf { DECIMAL.matches(it) } ?: return null
        val unit = item.unit ?: return null
        // El número se escribe tal cual: pasarlo por Double cambiaría 7.10 por 7.1 y la precisión importa.
        return Quantity(JsonUnquotedLiteral(number), unit, UCUM.takeIf { full }, unit.takeIf { full })
    }

    private fun Concept.toFhir(full: Boolean) = CodeableConcept(
        coding = listOfNotNull(system?.let { Coding(it.uri, code) }),
        text = text.takeIf { full || !isCoded },
    )

    private fun status(system: String, active: Boolean) =
        CodeableConcept(listOf(Coding(system, if (active) "active" else "inactive")))

    private fun loinc(code: String) = CodeableConcept(listOf(Coding(CodeSystem.LOINC.uri, code)))

    private fun profile(name: String) = Meta(listOf(PROFILE_BASE + name))

    private fun entry(uuid: () -> String, resource: Resource) = BundleEntry("urn:uuid:${uuid()}", resource)

    private fun section(
        title: String,
        code: String,
        entries: List<BundleEntry>,
        knowledge: Knowledge?,
        line: (Resource) -> String,
    ): Section? {
        if (entries.isEmpty() && knowledge == null) return null
        val none = knowledge == Knowledge.NONE_KNOWN
        val lines = entries.map { line(it.resource) }
            .ifEmpty { listOf(if (none) "Ninguna conocida, según el paciente." else "Sin información.") }
        return Section(
            title = title,
            code = loinc(code),
            text = narrative(lines),
            entry = entries.map { Reference(it.fullUrl) },
            emptyReason = CodeableConcept(listOf(Coding(EMPTY_REASON, if (none) "nilknown" else "notasked")))
                .takeIf { entries.isEmpty() },
        )
    }

    private fun narrative(lines: List<String>) = Narrative(
        status = "generated",
        div = lines.joinToString("", """<div xmlns="http://www.w3.org/1999/xhtml">""", "</div>") { "<p>${it.escapeXml()}</p>" },
    )

    private fun conditionLine(r: Resource) = (r as ConditionResource).let {
        listOfNotNull(it.code?.text, it.onsetDateTime?.let { d -> "desde $d" }).joinToString(", ")
    }

    private fun allergyLine(r: Resource) = (r as AllergyIntoleranceResource).let {
        listOfNotNull(
            it.code?.text,
            "grave".takeIf { _ -> it.criticality == "high" },
            it.reaction.firstOrNull()?.manifestation?.firstOrNull()?.text,
        ).joinToString(", ")
    }

    private fun medicationLine(r: Resource) = (r as MedicationStatementResource).let {
        listOfNotNull(
            it.medicationCodeableConcept?.text,
            it.dosage.firstOrNull()?.text,
            "ya no la toma".takeIf { _ -> it.status == "completed" },
        ).joinToString(", ")
    }

    private fun vaccineLine(r: Resource) = (r as ImmunizationResource).let { "${it.vaccineCode.text}, ${it.occurrenceDateTime}" }

    private fun resultLine(r: Resource) = (r as ObservationResource).let {
        val value = it.valueString ?: "${it.valueQuantity?.value} ${it.valueQuantity?.unit}"
        listOfNotNull("${it.code.text}: $value", it.effectiveDateTime).joinToString(", ")
    }

    private fun String.escapeXml(): String =
        replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private val DECIMAL = Regex("""\d{1,9}(\.\d{1,6})?""")
}
