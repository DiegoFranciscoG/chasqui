package io.github.diegofranciscog.chasqui.web

import io.github.diegofranciscog.chasqui.codec.await
import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.fhir.SummaryBundle
import io.github.diegofranciscog.chasqui.link.HealthLink
import io.github.diegofranciscog.chasqui.link.SealedFile
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ViewerTest {
    private val now = 1_798_142_400.0

    @Test
    fun opensTheDemoCard() = runTest {
        val opened = Json.parseToJsonElement(openCard(demoCard(now).await(), now + 60).await()).jsonObject
        assertEquals("PATIENT", opened.getValue("origin").jsonPrimitive.content)
        assertEquals(DemoPatient.medications.size, opened.getValue("medications").jsonArray.size)
        assertEquals("LISTED", opened.getValue("allergyKnowledge").jsonPrimitive.content)
    }

    @Test
    fun drawsTheCodeWithItsCornerSquares() = runTest {
        val drawing = Json.parseToJsonElement(drawCard(demoCard(now).await())).jsonObject
        assertTrue(drawing.getValue("size").jsonPrimitive.content.toInt() in 100..137)
        assertTrue(drawing.getValue("path").jsonPrimitive.content.startsWith("M0 0h7v1H0z"))
    }

    @Test
    fun opensALinkFile() = runTest {
        val link = HealthLink("https://enlaces.example/m/x", HealthLink.newKey(), passcodeRequired = true, label = "Ficha")
        assertTrue("\"passcodeRequired\":true" in describeLink("https://visor.example/#" + link.toUri()))
        val sealed = SealedFile.seal(SummaryBundle.compact(DemoPatient), link.key)
        val opened = openLinkFile(link.toUri(), sealed, SealedFile.FHIR_JSON, now).await()
        assertTrue("\"origin\":\"LINK\"" in opened)
    }

    @Test
    fun errorsAreReadableAndNeverQuoteThePayload() = runTest {
        assertEquals("El código no es una tarjeta de salud", assertFailsWith<Throwable> { openCard("hola", now).await() }.message)
        assertEquals("El código no es un enlace de salud", assertFailsWith<Throwable> { describeLink("hola") }.message)
    }
}
