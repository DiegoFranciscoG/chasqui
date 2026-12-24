package io.github.diegofranciscog.chasqui

import io.github.diegofranciscog.chasqui.catalog.Catalog
import io.github.diegofranciscog.chasqui.catalog.CatalogSource
import io.github.diegofranciscog.chasqui.catalog.Listing
import io.github.diegofranciscog.chasqui.catalog.OfficialCatalog
import io.github.diegofranciscog.chasqui.catalog.OfficialMedicine
import io.github.diegofranciscog.chasqui.model.PartialDate
import io.github.diegofranciscog.chasqui.rx.PrescribedMedicine
import io.github.diegofranciscog.chasqui.rx.PrescriptionReader
import io.github.diegofranciscog.chasqui.rx.RxModel
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrescriptionReaderTest {
    private val weights = File("../rxmodel/weights")
    private val model = RxModel.load(weights.resolve("rxmodel.bin").readBytes())
    private val reader = PrescriptionReader(model)

    @Serializable
    private data class Golden(val tokens: List<String>, @SerialName("first_logits") val firstLogits: List<Float>, val tags: List<String>)

    @Test
    fun kotlinCalculatesTheSameAsPython() {
        val cases = Json.decodeFromString<List<Golden>>(weights.resolve("golden.json").readText())
        assertTrue(cases.size >= 10)
        for (case in cases) {
            val logits = model.logits(case.tokens)[0]
            case.firstLogits.forEachIndexed { i, expected ->
                assertTrue(abs(expected - logits[i]) < 0.002f, "etiqueta $i: Python $expected, Kotlin ${logits[i]}")
            }
            assertEquals(case.tags, model.tag(case.tokens))
        }
    }

    @Test
    fun readsATypicalPrescription() {
        val text = """
            Dra. Paola Cárdenas
            Medicina Interna
            Cuenca, 12 de marzo de 2026
            Paciente: Rosa Paciente
            Dx: J02.9 Faringitis aguda
            Rp.
            1. Amoxicilina 500 mg cápsulas #21
            Tomar 1 cápsula vía oral cada 8 horas por 7 días
            2. IBUPROFENO 400mg tab No. 10
            1 tab VO c/8h x 3 días si hay dolor
            Control en 15 días
        """.trimIndent()
        val read = reader.read(text)
        assertEquals(listOf("J01CA04", "M01AE01"), read.map { it.match?.atc })
        assertEquals(PrescribedMedicine("Amoxicilina", read[0].match, "500 mg", "1 cápsula cada 8 horas por 7 días"), read[0])
        assertEquals("400 mg", read[1].strength)
        assertEquals("1 tableta cada 8 horas por 3 días", read[1].dosage)
    }

    @Test
    fun findsAMedicineWhoseOfficialNameCarriesASynonym() {
        val official = OfficialMedicine("A03BB01", "Butilescopolamina (N-butilbromuro de hioscina)", listOf("10 mg"))
        val source = CatalogSource("Cuadro", "https://www.conasa.gob.ec/c.pdf")
        Catalog.install(OfficialCatalog(1, PartialDate("2026-12-24"), Listing(source, "2026-12-24", listOf(official))))
        try {
            val read = reader.read("Rp.\n1. Butilescopolamina 10 mg tabletas #10\nTomar 1 tableta cada 8 horas por 3 días").single()
            assertEquals("A03BB01", read.match?.atc)
        } finally {
            Catalog.reset()
        }
    }

    @Test
    fun amongMedicinesWithTheSameNameTheStrengthDecides() {
        fun code(line: String) = reader.read("Rp.\n$line").first().match?.atc
        assertEquals("J01FF01", code("Clindamicina 300 mg cápsulas # 21\nTomar 1 cápsula cada 8 horas por 7 días"))
        assertEquals("N02BA01", code("Ácido acetilsalicílico 500 mg tabletas # 10\nTomar 1 tableta cada 8 horas por 3 días"))
        assertEquals("B01AC06", code("Ácido acetilsalicílico 100 mg tabletas # 30\nTomar 1 tableta cada día por 30 días"))
        assertEquals("J01MA02", code("Ciprofloxacina 750 mg tabletas # 10\nTomar 1 tableta cada 12 horas"), "sin esa presentación, no son gotas")
    }

    @Test
    fun joinsAPrescriptionSplitInTwoParts() {
        val text = """
            Rp:
            - Losartán 50 mg tabletas #30
            - Metformina 850 mg tabletas #60

            INDICACIONES
            - Losartán: 1 tableta cada mañana, uso continuo
            - Metformina: 1 tableta con el desayuno y la merienda, uso continuo
        """.trimIndent()
        val read = reader.read(text)
        assertEquals(listOf("Losartán", "Metformina"), read.map { it.match?.name })
        assertEquals("1 tableta cada mañana uso continuo", read[0].dosage)
        assertEquals("50 mg", read[0].strength)
    }

    @Test
    fun keepsMedicinesThatAreNotInTheCatalogWithoutGuessing() {
        val read = reader.read("1. Zafirvastol 10 mg tabletas\nTomar 1 tableta cada noche por 30 días")
        assertEquals("Zafirvastol", read.single().written)
        assertNull(read.single().match)
    }

    @Test
    fun findsNothingInTextThatIsNotAPrescription() {
        assertTrue(reader.read("").isEmpty())
        assertTrue(reader.read("Paciente: Luis Tenesaca\nPróxima cita: 30 días\nDieta baja en sal").isEmpty())
    }
}
