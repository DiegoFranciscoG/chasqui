package io.github.diegofranciscog.chasqui.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.github.diegofranciscog.chasqui.data.LinkClient
import io.github.diegofranciscog.chasqui.data.Settings
import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.fhir.SummaryReader
import io.github.diegofranciscog.chasqui.link.HealthLink
import io.github.diegofranciscog.chasqui.model.CodeSystem
import io.github.diegofranciscog.chasqui.model.Concept
import io.github.diegofranciscog.chasqui.model.Knowledge
import io.github.diegofranciscog.chasqui.model.Severity
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppFlowTest {
    @get:Rule
    val rule: ComposeContentTestRule = createComposeRule()

    private fun start(services: Services, navigator: Navigator = Navigator()) = rule.setContent {
        ChasquiApp(services, TestLook, navigator)
    }

    private fun waitFor(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun field(label: String) = rule.onNode(hasSetTextAction() and hasText(label))

    @Test
    fun aNewPersonFillsTheSheetAndAnswersThatThereAreNoAllergies() {
        val services = services()
        start(services)
        rule.onNodeWithText("Empezar mi ficha").performClick()
        rule.onNodeWithText("Guardar").performClick()
        rule.onNodeWithText("Escribe tus nombres").assertIsDisplayed()

        field("Nombres").performTextInput("Ana")
        field("Apellidos").performTextInput("Prueba")
        field("Fecha de nacimiento").performTextInput("19900230")
        rule.onNodeWithText("Guardar").performClick()
        assertNull(services.store.summary.value, "el 30 de febrero no existe")
        field("Fecha de nacimiento").performTextReplacement("19900228")
        rule.onNodeWithText("Guardar").performClick()
        waitFor("Ana Prueba")
        rule.onNodeWithText("36 años").assertIsDisplayed()

        assertEquals(Knowledge.NOT_ASKED, services.store.summary.value?.allergyKnowledge)
        rule.onNode(androidx.compose.ui.test.hasScrollToIndexAction()).performScrollToNode(hasText("No tengo alergias"))
        rule.onNodeWithText("No tengo alergias").performClick()
        waitFor("No tiene alergias conocidas.")
        assertEquals(Knowledge.NONE_KNOWN, services.store.summary.value?.allergyKnowledge)
    }

    @Test
    fun theFirstScreenOnlyOffersToWriteYourOwnSheet() {
        start(services())
        rule.onNodeWithText("Empezar mi ficha").assertIsDisplayed()
        rule.onNode(hasText("Rosa Elena", substring = true)).assertDoesNotExist()
    }

    @Test
    fun aSafetyReportAppearsUnderTheMedicineItIsAbout() {
        val services = services(filled(), http = officialList())
        start(services)
        val list = rule.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
        rule.waitUntil(10_000) { services.catalogs.official.value != null }
        list.performScrollToNode(hasText("ARCSA publicó en noviembre de 2026", substring = true))
        rule.onNode(hasText("No dejes la medicina por tu cuenta", substring = true)).assertIsDisplayed()
        // Según el alto del texto, el enlace puede quedar debajo del borde.
        list.performScrollToNode(hasText("Leer el reporte"))
        rule.onNodeWithText("Leer el reporte").assertIsDisplayed()
        rule.onNode(hasText("reporte viejo", substring = true)).assertDoesNotExist()
    }

    @Test
    fun settingsSayWhereTheMedicineListComesFromAndWhenItWasRead() {
        val services = services(filled(), http = officialList())
        start(services, Navigator().apply { open(Screen.Settings) })
        waitFor("Cuadro Nacional de Medicamentos Básicos, leído el 24 de diciembre de 2026.")
        rule.onNodeWithText("Reportes de seguridad de ARCSA, leídos el 23 de diciembre de 2026.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Buscar cambios").performScrollTo().performClick()
        waitFor("Lista al día")
    }

    @Test
    fun aSuggestionSavesTheCodeAndTheSheetWarnsAboutTheAllergy() {
        val services = services(filled())
        start(services, Navigator().apply { open(Screen.ItemForm(Category.MEDICATIONS)) })
        field("Nombre de la medicina").performTextInput("amoxic")
        waitFor("Amoxicilina")
        rule.onNodeWithText("Amoxicilina").performClick()
        rule.onNodeWithText("Guardar").performClick()
        waitFor("Ojo con tus medicinas")

        val saved = services.store.summary.value!!.medications.single { it.medicine.text == "Amoxicilina" }
        assertEquals(Concept("Amoxicilina", CodeSystem.ATC, "J01CA04"), saved.medicine)
        rule.onNode(hasText("Amoxicilina es del grupo al que declaraste alergia: Penicilinas.", substring = true)).assertIsDisplayed()
    }

    @Test
    fun anUnknownAllergyIsKeptAsWritten() {
        val services = services(filled())
        start(services, Navigator().apply { open(Screen.ItemForm(Category.ALLERGIES)) })
        field("¿A qué tienes alergia?").performTextInput("Tinte de cabello")
        rule.onNodeWithText("Grave").performClick()
        rule.onNodeWithText("Guardar").performClick()
        waitFor("Rosa Elena Paciente Ficticia")
        val saved = services.store.summary.value!!.allergies.single { it.substance.text == "Tinte de cabello" }
        assertNull(saved.substance.code)
        assertEquals(Severity.SEVERE, saved.severity)
    }

    @Test
    fun theCodeIsShownWithoutInternetAndTheShareIsLogged() {
        val services = services(filled())
        start(services)
        rule.onNodeWithText("Mostrar mi código").performClick()
        rule.onNodeWithText("Vacunas").performClick()
        rule.onNodeWithText("Mostrar código").performClick()
        waitFor("Muestra este código")
        rule.onNodeWithContentDescription("Código QR con tu ficha").assertIsDisplayed()
        val event = runBlocking { services.store.shares() }.single()
        assertEquals(12, event.detail.recordsSent, "14 datos menos 2 vacunas")
    }

    @Test
    fun aLinkIsEncryptedBeforeLeavingAndCanBeRevoked() {
        var stored: String? = null
        val http = HttpClient(MockEngine { request ->
            when (request.method) {
                HttpMethod.Delete -> { stored = null; respond("", HttpStatusCode.NoContent) }
                else -> {
                    stored = (request.body as io.ktor.http.content.TextContent).text
                    respond(
                        """{"manifestUrl":"https://enlaces.example/m/x","manageUrl":"https://enlaces.example/api/links",
                            "manageToken":"t","expiresAt":"2026-12-25T20:00:00Z"}""",
                        HttpStatusCode.Created,
                    )
                }
            }
        })
        val device = FakeDevice()
        val services = services(filled(), device, http)
        runBlocking { services.store.save(Settings("https://enlaces.example")) }
        val navigator = Navigator().apply { open(Screen.Share) }
        start(services, navigator)
        rule.onNodeWithText("Enlace que vence").performScrollTo().performClick()
        rule.onNodeWithText("Crear enlace").assertIsEnabled().performClick()
        waitFor("Tu enlace está listo")
        assertTrue("Rosa" !in stored!!, "el nombre no puede viajar legible")

        rule.onNodeWithText("Enviar enlace").performClick()
        val link = HealthLink.parse(device.sharedTexts.single())
        val sealed = Regex("\"ciphertext\":\"([^\"]+)\"").find(stored!!)!!.groupValues[1]
        val opened = runBlocking { io.github.diegofranciscog.chasqui.link.SealedFile.open(sealed, link.key) }
        assertEquals(DemoPatient.medications.size, SummaryReader.read(opened).summary.medications.size)

        rule.runOnIdle { navigator.open(Screen.Shares) }
        waitFor("Anular")
        rule.onNodeWithText("Anular").performClick()
        waitFor("Anulado. El archivo cifrado ya no está en el servidor.")
        assertNull(stored)
        assertTrue(LinkClient.isSafeServer("https://enlaces.example"))
    }

    @Test
    fun withoutAServerTheLinkOptionExplainsWhatIsMissing() {
        start(services(filled()), Navigator().apply { open(Screen.Share) })
        rule.onNodeWithText("Enlace que vence").performScrollTo().performClick()
        rule.onNodeWithText("Falta el servidor").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Crear enlace").assertIsNotEnabled()
    }

    @Test
    fun aPrescriptionIsSavedOnlyAfterEachMedicineIsReviewed() {
        val text = "Rp.\n1. Losartán 50 mg tabletas #30\n   Tomar 1 tableta cada 24 horas por 30 días\n" +
            "2. Paracetamol 500 mg tabletas #10\n   Tomar 1 tableta cada 8 horas por 5 días"
        val services = services(filled(empty = true), FakeDevice(onePixel(), text))
        start(services, Navigator().apply { open(Screen.Prescription) })
        rule.onNodeWithText("Tomar una foto").performClick()
        waitFor("Compara con la receta")
        rule.onNodeWithText("Marca las que ya revisaste").assertIsNotEnabled()
        rule.onAllNodesWithText("Ya la comparé con la receta")[0].performScrollTo().performClick()
        rule.onNodeWithText("Guardar 1 medicina").performClick()
        waitFor("Rosa Elena Paciente Ficticia")
        val saved = services.store.summary.value!!.medications.single()
        assertEquals("C09CA01", saved.medicine.code)
        assertEquals("50 mg", saved.strength)
    }

    @Test
    fun exportsFhirAndErasesEverything() {
        val device = FakeDevice()
        val services = services(filled(), device)
        start(services, Navigator().apply { open(Screen.Settings) })
        rule.onNodeWithText("Guardar archivo").performClick()
        waitFor("Archivo guardado.")
        assertEquals(DemoPatient.allergies.size, SummaryReader.read(device.files.getValue("chasqui-ficha.json")).summary.allergies.size)

        rule.onNodeWithText("Borrar mi ficha").performScrollTo().performClick()
        rule.onAllNodesWithText("Borrar todo")[1].performClick()
        waitFor("Empezar mi ficha")
        assertNull(services.store.summary.value)
    }

    /** Lo que publica la corrida programada, recortado. Losartán está en la ficha de prueba. */
    private fun officialList() = HttpClient(
        MockEngine {
            respond(
                """{"version":1,"checkedOn":"2026-12-24",
                "medicines":{"source":{"name":"Cuadro Nacional de Medicamentos Básicos","url":"https://www.conasa.gob.ec/c.pdf"},
                "readOn":"2026-12-24","items":[{"atc":"C09CA01","name":"Losartán","strengths":["50 mg"]}]},
                "safetyReports":{"source":{"name":"Reportes de seguridad de ARCSA","url":"https://www.controlsanitario.gob.ec/r/"},
                "readOn":"2026-12-23","items":[
                {"number":1,"title":"Losartán, reporte viejo","date":"2016-08","url":"https://www.controlsanitario.gob.ec/1.pdf","atc":["C09CA01"]},
                {"number":120,"title":"Angioedema intestinal","date":"2026-11","url":"https://www.controlsanitario.gob.ec/120.pdf","atc":["C09C"]}]}}""",
            )
        },
    )

    @org.junit.After
    fun backToTheListInsideTheApp() = io.github.diegofranciscog.chasqui.catalog.Catalog.reset()

    private fun filled(empty: Boolean = false) = openStore().also { store ->
        runBlocking {
            store.fill(if (empty) DemoPatient.copy(allergies = emptyList(), medications = emptyList()) else DemoPatient)
        }
    }

    private fun onePixel(): ByteArray = java.io.ByteArrayOutputStream().also {
        javax.imageio.ImageIO.write(java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", it)
    }.toByteArray()
}
