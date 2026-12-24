package io.github.diegofranciscog.chasqui

import dev.ohs.fhir.model.r4.AllergyIntolerance
import dev.ohs.fhir.model.r4.Bundle
import dev.ohs.fhir.model.r4.Composition
import dev.ohs.fhir.model.r4.MedicationStatement
import dev.ohs.fhir.model.r4.Patient
import dev.ohs.fhir.model.r4.Resource
import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.fhir.SummaryBundle
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

/** Lee el resultado con kotlin-fhir, que modela R4 completo y rechaza campos que no existen en el estándar. */
class KotlinFhirCompatibilityTest {
    private val strict = Json { ignoreUnknownKeys = false }

    private fun parse(json: String): Bundle = strict.decodeFromString(Resource.serializer(), json) as Bundle

    @Test
    fun fullDocumentIsValidR4ForAnIndependentLibrary() {
        val json = SummaryBundle.document(DemoPatient, "$ID", "2026-12-24T12:00:00-05:00", { UUID.randomUUID().toString() })
        val resources = parse(json).entry.map { it.resource }
        assertEquals(1, resources.filterIsInstance<Composition>().size)
        assertEquals("1958-07-21", resources.filterIsInstance<Patient>().single().birthDate?.value.toString())
        assertEquals(2, resources.filterIsInstance<AllergyIntolerance>().size)
        assertEquals(4, resources.filterIsInstance<MedicationStatement>().size)
    }

    @Test
    fun compactBundleIsValidR4ForAnIndependentLibrary() {
        assertEquals(16, parse(SummaryBundle.compact(DemoPatient)).entry.size)
    }

    private companion object {
        val ID: UUID = UUID.fromString("5f0c2b1e-6d3c-4a49-9f7e-0c3b8d1f2a34")
    }
}
