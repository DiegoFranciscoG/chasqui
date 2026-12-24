package io.github.diegofranciscog.chasqui

import io.github.diegofranciscog.chasqui.rx.PrescriptionReader
import io.github.diegofranciscog.chasqui.rx.RxFeatures
import io.github.diegofranciscog.chasqui.rx.RxModel
import io.github.diegofranciscog.chasqui.rx.RxModelException
import io.github.diegofranciscog.chasqui.rx.RxText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RxTextTest {
    @Test
    fun splitsWordsNumbersAndSymbols() {
        assertEquals(
            listOf("Amoxicilina", "500", "mg", "#", "21", "\n", "c", "/", "8", "h", "x", "7", "d"),
            RxFeatures.tokenize("Amoxicilina 500mg  #21\nc/8h x7d"),
        )
        assertEquals(listOf("2,5", "ml", ".", "3", "."), RxFeatures.tokenize("2,5ml . 3."))
        assertTrue(RxFeatures.tokenize(" \t ").isEmpty())
    }

    @Test
    fun writesAbbreviationsAsPlainSentences() {
        mapOf(
            "c/8h" to "cada 8 horas",
            "C/ 12 HORAS" to "cada 12 horas",
            "cada 6 hrs" to "cada 6 horas",
            "1-0-1" to "en la mañana y en la noche",
            "1-1-1" to "en la mañana, en la tarde y en la noche",
            "2-0-1" to "2 en la mañana y 1 en la noche",
            "BID" to "2 veces al día",
            "al acostarse" to "al acostarse",
        ).forEach { (written, expected) -> assertEquals(expected, RxText.frequency(written)) }
        mapOf("x7d" to "por 7 días", "POR 10 DÍAS" to "por 10 días", "1 dia" to "por 1 día", "uso continuo" to "uso continuo")
            .forEach { (written, expected) -> assertEquals(expected, RxText.duration(written)) }
        mapOf("1 tab." to "1 tableta", "dos caps" to "2 cápsulas", "5 cc" to "5 ml", "2 puff" to "2 inhalaciones", "1/2 tab" to "1/2 tableta")
            .forEach { (written, expected) -> assertEquals(expected, RxText.take(written, null)) }
        assertEquals("2 tabletas", RxText.take("2", "comp."))
        assertEquals("250 mg/5 ml", RxText.strength("250MG/5ml"))
        assertEquals("2400000 UI", RxText.strength("2400000 ui"))
    }

    @Test
    fun similarNamesAreNotConfused() {
        assertEquals(1.0, PrescriptionReader.similarity("ÁCIDO FÓLICO", "acido folico"))
        assertTrue(PrescriptionReader.similarity("Losartan", "Losartán") >= PrescriptionReader.CATALOG_MATCH)
        assertTrue(PrescriptionReader.similarity("Amoxicilira", "Amoxicilina") >= PrescriptionReader.CATALOG_MATCH)
        assertTrue(PrescriptionReader.similarity("Prednisona", "Prednisolona") < PrescriptionReader.CATALOG_MATCH)
        assertTrue(PrescriptionReader.similarity("Clonazepam", "Lorazepam") < PrescriptionReader.CATALOG_MATCH)
    }

    @Test
    fun rejectsFilesThatAreNotAModel() {
        assertFailsWith<RxModelException> { RxModel.load("hola".encodeToByteArray()) }
        assertFailsWith<RxModelException> { RxModel.load("RXM1".encodeToByteArray()) }
        assertFailsWith<RxModelException> { RxModel.load("RXM1".encodeToByteArray() + 0) }
    }
}
