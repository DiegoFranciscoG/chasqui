package io.github.diegofranciscog.chasqui

import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.fhir.SummaryBundle
import io.github.diegofranciscog.chasqui.fhir.SummaryFormatException
import io.github.diegofranciscog.chasqui.fhir.SummaryReader
import io.github.diegofranciscog.chasqui.model.Concept
import io.github.diegofranciscog.chasqui.model.Knowledge
import io.github.diegofranciscog.chasqui.model.LabResult
import io.github.diegofranciscog.chasqui.model.Medication
import io.github.diegofranciscog.chasqui.model.PartialDate
import io.github.diegofranciscog.chasqui.model.PatientSummary
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SummaryBundleTest {
    private var counter = 0
    private fun uuid() = "00000000-0000-4000-8000-" + (counter++).toString().padStart(12, '0')
    private fun document(summary: PatientSummary) =
        SummaryBundle.document(summary, "00000000-0000-4000-8000-ffffffffffff", "2026-12-24T12:00:00-05:00", ::uuid)

    /** Los identificadores internos se renumeran al leer y la concentración viaja dentro de la indicación. */
    private fun PatientSummary.comparable() = copy(
        allergies = allergies.map { it.copy(id = "") },
        medications = medications.map {
            it.copy(id = "", strength = null, dosage = listOfNotNull(it.strength, it.dosage).joinToString(", ").ifEmpty { null })
        },
        conditions = conditions.map { it.copy(id = "") },
        results = results.map { it.copy(id = "") },
        immunizations = immunizations.map { it.copy(id = "") },
    )

    @Test
    fun documentSurvivesARoundTrip() {
        val read = SummaryReader.read(document(DemoPatient))
        assertEquals(DemoPatient.comparable(), read.summary.comparable())
        assertEquals(0, read.skipped)
    }

    @Test
    fun compactBundleSurvivesARoundTripUsingTheOfflineDictionary() {
        val read = SummaryReader.read(SummaryBundle.compact(DemoPatient))
        assertEquals(DemoPatient.comparable(), read.summary.comparable())
    }

    @Test
    fun compactBundleFollowsTheSmartHealthCardRules() {
        val json = SummaryBundle.compact(DemoPatient)
        listOf("\"meta\"", "\"id\"", "\"display\"", "\"div\"", "urn:uuid").forEach { assertFalse(it in json, it) }
        assertContains(json, "\"fullUrl\":\"resource:0\"")
        assertFalse("Hipertensión" in json, "el nombre sale del diccionario, no del QR")
    }

    @Test
    fun freeTextIsKeptBecauseNoCodeCanReplaceIt() {
        val summary = DemoPatient.copy(medications = listOf(Medication("m", Concept("Agua de toronjil"), dosage = "Una taza")))
        assertEquals("Agua de toronjil", SummaryReader.read(SummaryBundle.compact(summary)).summary.medications.single().medicine.text)
    }

    @Test
    fun noneKnownAndNotAskedStayDifferentInBothFormats() {
        val blank = PatientSummary(DemoPatient.person, noKnownAllergies = true)
        listOf(document(blank), SummaryBundle.compact(blank)).forEach {
            val read = SummaryReader.read(it).summary
            assertEquals(Knowledge.NONE_KNOWN, read.allergyKnowledge)
            assertEquals(Knowledge.NOT_ASKED, read.medicationKnowledge)
            assertEquals(Knowledge.NOT_ASKED, read.conditionKnowledge)
        }
    }

    @Test
    fun numbersKeepTheirPrecision() {
        assertContains(SummaryBundle.compact(DemoPatient), "\"value\":0.90,")
        val text = DemoPatient.copy(results = listOf(LabResult("r", Concept("Cultivo"), "Negativo", null, PartialDate("2026"))))
        assertEquals("Negativo", SummaryReader.read(SummaryBundle.compact(text)).summary.results.single().value)
    }

    @Test
    fun narrativeEscapesWhatThePatientTyped() {
        val json = document(DemoPatient.copy(medications = listOf(Medication("m", Concept("<script>alert(1)</script>")))))
        assertFalse("<script>" in json.substringAfter("\"div\"").substringBefore("\"entry\""))
        assertContains(json, "&lt;script&gt;")
    }

    @Test
    fun readerCountsWhatItCannotShow() {
        val json = """{"resourceType":"Bundle","type":"collection","entry":[
            {"resource":{"resourceType":"Patient","name":[{"family":"Vera","given":["Ana"]}],"birthDate":"1990-01-02"}},
            {"resource":{"resourceType":"Procedure","status":"completed"}},
            {"resource":{"resourceType":"MedicationStatement","status":"entered-in-error","subject":{},
              "medicationCodeableConcept":{"text":"Warfarina"}}},
            {"resource":{"resourceType":"Immunization","status":"completed","patient":{},"vaccineCode":{"text":"Sin fecha"}}},
            {"resource":{"resourceType":"Condition","subject":{},"code":{"coding":[
              {"system":"http://hl7.org/fhir/sid/icd-10","code":"Z99.9"}]}}}
        ]}"""
        val read = SummaryReader.read(json)
        assertEquals(3, read.skipped)
        assertTrue(read.summary.medications.isEmpty(), "un registro marcado como error no se muestra")
        assertEquals("Código Z99.9 sin nombre en el diccionario", read.summary.conditions.single().problem.text)
    }

    @Test
    fun readerRejectsBrokenOrAmbiguousBundles() {
        val patient = """{"resource":{"resourceType":"Patient","name":[{"family":"V"}],"birthDate":"1990"}}"""
        listOf(
            "no es json",
            "{}",
            """{"resourceType":"Bundle","type":"collection","entry":[]}""",
            """{"resourceType":"Bundle","type":"collection","entry":[$patient,$patient]}""",
            """{"resourceType":"Bundle","type":"collection","entry":[{"resource":{"resourceType":"Patient","name":[]}}]}""",
        ).forEach { assertFailsWith<SummaryFormatException>(it) { SummaryReader.read(it) } }
    }
}
