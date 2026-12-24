package io.github.diegofranciscog.chasqui.model

import kotlinx.serialization.Serializable

/** Sistemas de códigos que usa la ficha. SNOMED CT queda fuera: Ecuador no es país miembro. */
enum class CodeSystem(val uri: String) {
    ATC("http://www.whocc.no/atc"),
    ICD10("http://hl7.org/fhir/sid/icd-10"),
    LOINC("http://loinc.org"),
    ALLERGEN("https://diegofranciscog.github.io/chasqui/fhir/CodeSystem/alergenos-ec"),
    ;

    companion object {
        fun fromUri(uri: String?): CodeSystem? = entries.firstOrNull { it.uri == uri }
    }
}

/** Concepto clínico. Sin [system] es texto libre escrito por la persona. */
@Serializable
data class Concept(val text: String, val system: CodeSystem? = null, val code: String? = null) {
    init {
        require(text.isNotBlank()) { "El concepto necesita un texto" }
        require(text.length <= MAX_TEXT) { "Texto demasiado largo" }
        require((system == null) == (code == null)) { "El sistema y el código van juntos" }
    }

    val isCoded: Boolean get() = code != null

    companion object {
        const val MAX_TEXT = 200
    }
}

enum class Sex { FEMALE, MALE, OTHER, UNKNOWN }

@Serializable
data class Person(
    val givenName: String,
    val familyName: String,
    val birthDate: PartialDate,
    val sex: Sex = Sex.UNKNOWN,
    val bloodType: String? = null,
    val emergencyContact: EmergencyContact? = null,
) {
    init {
        require(givenName.isNotBlank() && familyName.isNotBlank()) { "Faltan el nombre o el apellido" }
        require(bloodType == null || bloodType in BLOOD_TYPES) { "Grupo sanguíneo no válido" }
    }

    companion object {
        val BLOOD_TYPES = listOf("O+", "O-", "A+", "A-", "B+", "B-", "AB+", "AB-")
    }
}

@Serializable
data class EmergencyContact(val name: String, val phone: String)

enum class Severity { MILD, SEVERE, UNKNOWN }

@Serializable
data class Allergy(
    val id: String,
    val substance: Concept,
    val severity: Severity = Severity.UNKNOWN,
    val reaction: String? = null,
)

@Serializable
data class Medication(
    val id: String,
    val medicine: Concept,
    val strength: String? = null,
    val dosage: String? = null,
    val since: PartialDate? = null,
    val active: Boolean = true,
)

@Serializable
data class Condition(
    val id: String,
    val problem: Concept,
    val since: PartialDate? = null,
    val active: Boolean = true,
)

@Serializable
data class LabResult(
    val id: String,
    val test: Concept,
    val value: String,
    val unit: String? = null,
    val takenOn: PartialDate,
)

@Serializable
data class Immunization(val id: String, val vaccine: Concept, val givenOn: PartialDate, val dose: Int? = null)

/**
 * En una emergencia no es lo mismo "no tiene alergias" que "no lo ha llenado".
 * Cada lista crítica guarda esa diferencia, como pide el International Patient Summary.
 */
enum class Knowledge { NOT_ASKED, NONE_KNOWN, LISTED }

@Serializable
data class PatientSummary(
    val person: Person,
    val allergies: List<Allergy> = emptyList(),
    val medications: List<Medication> = emptyList(),
    val conditions: List<Condition> = emptyList(),
    val results: List<LabResult> = emptyList(),
    val immunizations: List<Immunization> = emptyList(),
    val noKnownAllergies: Boolean = false,
    val noMedications: Boolean = false,
    val noConditions: Boolean = false,
) {
    val allergyKnowledge: Knowledge get() = knowledge(allergies, noKnownAllergies)
    val medicationKnowledge: Knowledge get() = knowledge(medications.filter { it.active }, noMedications)
    val conditionKnowledge: Knowledge get() = knowledge(conditions, noConditions)

    private fun knowledge(items: List<Any>, none: Boolean): Knowledge = when {
        items.isNotEmpty() -> Knowledge.LISTED
        none -> Knowledge.NONE_KNOWN
        else -> Knowledge.NOT_ASKED
    }
}
