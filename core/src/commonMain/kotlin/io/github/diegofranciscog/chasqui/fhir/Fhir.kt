package io.github.diegofranciscog.chasqui.fhir

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic

/**
 * Subconjunto de FHIR R4 que usa chasqui. La biblioteca kotlin-fhir trae los 146 recursos y suma 8,9 MB de
 * JavaScript, demasiado para una web que debe abrir sin internet; en las pruebas sirve de lector independiente.
 */
internal val FhirJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    classDiscriminator = "resourceType"
    serializersModule = SerializersModule {
        polymorphic(Resource::class) {
            defaultDeserializer { _: String? -> UnknownResource.serializer() as DeserializationStrategy<Resource> }
        }
    }
}

@Serializable
internal sealed interface Resource {
    val id: String?
    val meta: Meta?
}

@Serializable
internal data class Meta(val profile: List<String> = emptyList())

@Serializable
internal data class Coding(val system: String? = null, val code: String? = null, val display: String? = null)

@Serializable
internal data class CodeableConcept(val coding: List<Coding> = emptyList(), val text: String? = null)

@Serializable
internal data class Reference(val reference: String? = null, val display: String? = null)

@Serializable
internal data class Extension(val url: String, val valueCode: String? = null)

/** Acompaña a un primitivo ausente, por ejemplo `_effectiveDateTime`. */
@Serializable
internal data class PrimitiveElement(val extension: List<Extension> = emptyList())

@Serializable
internal data class Period(
    val start: String? = null,
    val end: String? = null,
    val extension: List<Extension> = emptyList(),
)

@Serializable
internal data class Quantity(
    val value: JsonElement? = null,
    val unit: String? = null,
    val system: String? = null,
    val code: String? = null,
)

@Serializable
internal data class Narrative(val status: String, val div: String)

@Serializable
internal data class HumanName(
    val family: String? = null,
    val given: List<String> = emptyList(),
    val text: String? = null,
)

@Serializable
internal data class ContactPoint(val system: String? = null, val value: String? = null)

@Serializable
internal data class PatientContact(
    val relationship: List<CodeableConcept> = emptyList(),
    val name: HumanName? = null,
    val telecom: List<ContactPoint> = emptyList(),
)

@Serializable
internal data class Identifier(val system: String? = null, val value: String? = null)

@Serializable
internal data class Bundle(
    @EncodeDefault val resourceType: String = "Bundle",
    val meta: Meta? = null,
    val identifier: Identifier? = null,
    val type: String,
    val timestamp: String? = null,
    val entry: List<BundleEntry> = emptyList(),
)

@Serializable
internal data class BundleEntry(val fullUrl: String? = null, val resource: Resource)

@Serializable
@SerialName("Composition")
internal data class CompositionResource(
    override val id: String? = null,
    override val meta: Meta? = null,
    val language: String? = null,
    val text: Narrative? = null,
    val status: String,
    val type: CodeableConcept,
    val subject: Reference,
    val date: String,
    val author: List<Reference>,
    val title: String,
    val section: List<Section>,
) : Resource

@Serializable
internal data class Section(
    val title: String,
    val code: CodeableConcept,
    val text: Narrative? = null,
    val entry: List<Reference> = emptyList(),
    val emptyReason: CodeableConcept? = null,
)

@Serializable
@SerialName("Patient")
internal data class PatientResource(
    override val id: String? = null,
    override val meta: Meta? = null,
    val name: List<HumanName>,
    val gender: String? = null,
    val birthDate: String? = null,
    val contact: List<PatientContact> = emptyList(),
) : Resource

@Serializable
@SerialName("AllergyIntolerance")
internal data class AllergyIntoleranceResource(
    override val id: String? = null,
    override val meta: Meta? = null,
    val clinicalStatus: CodeableConcept? = null,
    val criticality: String? = null,
    val code: CodeableConcept? = null,
    val patient: Reference,
    val reaction: List<AllergyReaction> = emptyList(),
) : Resource

@Serializable
internal data class AllergyReaction(val manifestation: List<CodeableConcept>)

@Serializable
@SerialName("MedicationStatement")
internal data class MedicationStatementResource(
    override val id: String? = null,
    override val meta: Meta? = null,
    val status: String,
    val medicationCodeableConcept: CodeableConcept? = null,
    val subject: Reference,
    val effectivePeriod: Period? = null,
    val dosage: List<Dosage> = emptyList(),
) : Resource

@Serializable
internal data class Dosage(val text: String? = null)

@Serializable
@SerialName("Condition")
internal data class ConditionResource(
    override val id: String? = null,
    override val meta: Meta? = null,
    val clinicalStatus: CodeableConcept? = null,
    val code: CodeableConcept? = null,
    val subject: Reference,
    val onsetDateTime: String? = null,
) : Resource

@Serializable
@SerialName("Observation")
internal data class ObservationResource(
    override val id: String? = null,
    override val meta: Meta? = null,
    val status: String,
    val category: List<CodeableConcept> = emptyList(),
    val code: CodeableConcept,
    val subject: Reference,
    val effectiveDateTime: String? = null,
    @SerialName("_effectiveDateTime") val effectiveAbsent: PrimitiveElement? = null,
    val performer: List<Reference> = emptyList(),
    val valueQuantity: Quantity? = null,
    val valueString: String? = null,
) : Resource

@Serializable
@SerialName("Immunization")
internal data class ImmunizationResource(
    override val id: String? = null,
    override val meta: Meta? = null,
    val status: String,
    val vaccineCode: CodeableConcept,
    val patient: Reference,
    val occurrenceDateTime: String? = null,
    val protocolApplied: List<Protocol> = emptyList(),
) : Resource

@Serializable
internal data class Protocol(val doseNumberPositiveInt: Int? = null)

/** Recurso de otro sistema que chasqui no muestra; se cuenta para avisar que hay más datos. */
@Serializable
internal data class UnknownResource(override val id: String? = null, override val meta: Meta? = null) : Resource
