package io.github.diegofranciscog.chasqui

import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.model.Allergy
import io.github.diegofranciscog.chasqui.model.CodeSystem
import io.github.diegofranciscog.chasqui.model.Concept
import io.github.diegofranciscog.chasqui.model.Medication
import io.github.diegofranciscog.chasqui.safety.AlertKind
import io.github.diegofranciscog.chasqui.safety.MedicationSafety
import io.github.diegofranciscog.chasqui.safety.SafetyAlert
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MedicationSafetyTest {
    private fun medicine(name: String, atc: String, active: Boolean = true) =
        Medication(atc, Concept(name, CodeSystem.ATC, atc), active = active)

    private fun allergy(name: String, atc: String) = Allergy(atc, Concept(name, CodeSystem.ATC, atc))

    @Test
    fun warnsWhenAMedicineBelongsToTheAllergyGroup() {
        val summary = DemoPatient.copy(medications = listOf(medicine("Amoxicilina con ácido clavulánico", "J01CR02")))
        assertEquals(
            listOf(SafetyAlert(AlertKind.ALLERGY, "Amoxicilina con ácido clavulánico", "Penicilinas", "J01C")),
            MedicationSafety.check(summary),
        )
    }

    @Test
    fun lowDoseAspirinCountsAsAnAntiinflammatory() {
        val summary = DemoPatient.copy(
            allergies = listOf(allergy("Antiinflamatorios (AINE)", "M01A")),
            medications = listOf(medicine("Ácido acetilsalicílico", "B01AC06"), medicine("Clopidogrel", "B01AC04")),
        )
        val alerts = MedicationSafety.check(summary).filter { it.kind == AlertKind.ALLERGY }
        assertEquals(listOf("Ácido acetilsalicílico"), alerts.map { it.medicine })
    }

    @Test
    fun warnsAboutTwoMedicinesOfTheSameChemicalSubgroup() {
        val summary = DemoPatient.copy(medications = listOf(medicine("Ibuprofeno", "M01AE01"), medicine("Naproxeno", "M01AE02")))
        val alert = MedicationSafety.check(summary).single()
        assertEquals(AlertKind.DUPLICATE, alert.kind)
        assertEquals("Naproxeno", alert.medicine)
        assertEquals("Ibuprofeno", alert.because)
    }

    @Test
    fun ignoresStoppedMedicinesFreeTextAndUnrelatedGroups() {
        val summary = DemoPatient.copy(
            medications = listOf(
                medicine("Amoxicilina", "J01CA04", active = false),
                Medication("x", Concept("Amoxicilina escrita a mano")),
                medicine("Azitromicina", "J01FA10"),
            ),
        )
        assertTrue(MedicationSafety.check(summary).isEmpty())
        assertTrue(MedicationSafety.check(DemoPatient).isEmpty())
    }
}
