package io.github.diegofranciscog.chasqui.conformance

import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.fhir.SummaryBundle
import io.github.diegofranciscog.chasqui.model.NationalId
import io.github.diegofranciscog.chasqui.model.PatientSummary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** Pasa por el validador oficial de HL7 lo que escribe la app y lo compara con los perfiles de ig/. */
class GuideTest {
    private val example = File(System.getProperty("chasqui.ig"), "input/examples/Bundle-ficha-rosa-elena.json")

    private fun document(summary: PatientSummary = DemoPatient): String {
        var next = 0
        fun uuid() = "00000000-0000-4000-8000-${(++next).toString().padStart(12, '0')}"
        return SummaryBundle.document(summary, "5f0c2b1e-6d3c-4a49-9f7e-0c3b8d1f2a34", "2026-12-24T12:00:00-05:00", ::uuid, indent = true)
    }

    @Test
    fun theDocumentWrittenByTheAppFollowsTheGuide() {
        assertEquals(emptyList(), Validator.errors(document()))
    }

    @Test
    fun aPersonWithNothingToDeclareAlsoFollowsTheGuide() {
        val blank = PatientSummary(
            person = DemoPatient.person.copy(bloodType = null, emergencyContact = null),
            noKnownAllergies = true,
        )
        assertEquals(emptyList(), Validator.errors(document(blank)))
    }

    @Test
    fun theExampleInTheGuideIsWhatTheAppWrites() {
        val type = """"resourceType": "Bundle","""
        val written = document().replaceFirst(type, """$type "id": "ficha-rosa-elena",""") + "\n"
        if (System.getProperty("chasqui.update").toBoolean()) example.writeText(written)
        assertEquals(written, example.readText())
        assertEquals(emptyList(), Validator.errors(written))
    }

    @Test
    fun aMandatorySectionCannotStaySilent() {
        val silent = edit(parse(document())) { key, value ->
            if (key == "section") JsonArray(value.jsonArray.map { JsonObject(it.jsonObject - "entry" - "emptyReason") }) else value
        }
        assertContains(Validator.errors(silent.toString()).joinToString("\n"), "ec-sin-silencios")
    }

    @Test
    fun aMedicineNeedsAReadableName() {
        val coded = edit(parse(document())) { key, value ->
            if (key == "medicationCodeableConcept") JsonObject(value.jsonObject - "text") else value
        }
        assertContains(Validator.errors(coded.toString()).joinToString("\n"), "MedicationStatement.medication[x].text: minimum required = 1")
    }

    @Test
    fun theGuideAndTheAppAgreeOnWhichIdNumbersAreValid() {
        val numbers = listOf("0100000009", "1710034065", "1710034066", "2500000005", "3000000004", "0160000007", "171003406", "17100340A5")
        val byGuide = numbers.filter { id -> Validator.errors(withId(id)).none { "ec-cedula" in it } }
        assertEquals(numbers.filter(NationalId::isValid), byGuide)
        assertEquals(true, byGuide.isNotEmpty() && byGuide.size < numbers.size)
    }

    private fun withId(number: String): String {
        val identifier = parse(
            """{"identifier":[{"system":"https://diegofranciscog.github.io/chasqui/fhir/NamingSystem/cedula-ec","value":"$number",
               "type":{"coding":[{"system":"http://terminology.hl7.org/CodeSystem/v2-0203","code":"NI"}]}}]}""",
        )
        val patient = parse(document())["entry"]!!.jsonArray
            .map { it.jsonObject["resource"]!!.jsonObject }
            .first { it["resourceType"]!!.jsonPrimitive.content == "Patient" }
        return JsonObject(patient + identifier).toString()
    }

    private fun parse(json: String) = Json.parseToJsonElement(json).jsonObject

    private fun edit(element: JsonElement, change: (String, JsonElement) -> JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(element.mapValues { (key, value) -> edit(change(key, value), change) })
        is JsonArray -> JsonArray(element.map { edit(it, change) })
        else -> element
    }
}
