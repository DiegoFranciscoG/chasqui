package io.github.diegofranciscog.chasqui

import io.github.diegofranciscog.chasqui.catalog.Catalog
import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.model.CodeSystem
import io.github.diegofranciscog.chasqui.model.Knowledge
import io.github.diegofranciscog.chasqui.model.NationalId
import io.github.diegofranciscog.chasqui.model.PartialDate
import io.github.diegofranciscog.chasqui.model.Person
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModelTest {
    @Test
    fun partialDatesAcceptOnlyRealCalendarDays() {
        listOf("2019", "2019-03", "2024-02-29", "2000-02-29", "2026-12-31").forEach { assertTrue(PartialDate.isValid(it), it) }
        listOf("", "19", "2019-13", "2023-02-29", "1900-02-29", "2026-04-31", "2026-1-1", "14/03/2019", "2019-03-14T10:00")
            .forEach { assertFalse(PartialDate.isValid(it), it) }
    }

    @Test
    fun nationalIdChecksProvinceThirdDigitAndCheckDigit() {
        // Números armados con el algoritmo, no de personas reales.
        assertTrue(NationalId.isValid("0100000009"))
        assertFalse(NationalId.isValid("0100000008"), "dígito verificador")
        assertFalse(NationalId.isValid("2500000000"), "provincia que no existe")
        assertFalse(NationalId.isValid("0190000000"), "tercer dígito de persona jurídica")
        assertFalse(NationalId.isValid("01000000O9"), "letra en vez de cero")
        assertFalse(NationalId.isValid("010000000"), "nueve dígitos")
    }

    @Test
    fun emptyListsDoNotMeanTheSameAsNoneKnown() {
        val blank = DemoPatient.copy(allergies = emptyList())
        assertEquals(Knowledge.NOT_ASKED, blank.allergyKnowledge)
        assertEquals(Knowledge.NONE_KNOWN, blank.copy(noKnownAllergies = true).allergyKnowledge)
        assertEquals(Knowledge.LISTED, DemoPatient.copy(noKnownAllergies = true).allergyKnowledge)
    }

    @Test
    fun personRejectsMissingNameAndUnknownBloodType() {
        assertFailsWith<IllegalArgumentException> { Person(" ", "Vera", PartialDate("1990")) }
        assertFailsWith<IllegalArgumentException> { Person("Ana", "Vera", PartialDate("1990"), bloodType = "C+") }
    }

    @Test
    fun catalogsAreCompleteAndSearchable() {
        assertTrue(Catalog.medicines.size > 150)
        assertTrue(Catalog.medicines.all { Regex("[A-Z]\\d{2}[A-Z]{2}(\\d{2})?").matches(it.atc) })
        assertTrue(Catalog.medicines.none { it.atc.endsWith("00") }, "código inventado")
        assertTrue(Catalog.conditions.all { Regex("[A-Z]\\d{2}(\\.\\d)?").matches(it.code.orEmpty()) })
        assertEquals("Ácido valproico", Catalog.searchMedicines("ACIDO VALP").first().name)
        assertEquals("I10", Catalog.searchConditions("hipertension").first().code)
        assertTrue(Catalog.searchMedicines("  ").isEmpty())
        assertEquals("Losartán", Catalog.nameOf(CodeSystem.ATC, "C09CA01"))
        assertNull(Catalog.nameOf(CodeSystem.ATC, "Z99"))
    }

    @Test
    fun loincCodesHaveAValidCheckDigit() {
        Catalog.labs.forEach { lab ->
            val (number, check) = lab.concept.code.orEmpty().split('-')
            assertEquals(check.toInt(), mod10(number), lab.concept.text)
        }
    }

    /** Dígito verificador de LOINC: módulo 10 de Luhn sobre los números antes del guion. */
    private fun mod10(number: String): Int {
        val sum = number.reversed().mapIndexed { i, c ->
            val digit = c.digitToInt() * if (i % 2 == 0) 2 else 1
            if (digit > 9) digit - 9 else digit
        }.sum()
        return (10 - sum % 10) % 10
    }
}
