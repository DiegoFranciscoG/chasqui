package io.github.diegofranciscog.chasqui

import io.github.diegofranciscog.chasqui.card.ShareSelection
import io.github.diegofranciscog.chasqui.card.recordCount
import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.model.Knowledge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShareSelectionTest {
    @Test
    fun fullSelectionChangesNothing() = assertEquals(DemoPatient, ShareSelection().applyTo(DemoPatient))

    @Test
    fun removedCategoryIsUnknownAndNotDenied() {
        val healthy = DemoPatient.copy(allergies = emptyList(), noKnownAllergies = true)
        assertEquals(Knowledge.NONE_KNOWN, ShareSelection().applyTo(healthy).allergyKnowledge)
        assertEquals(Knowledge.NOT_ASKED, ShareSelection(allergies = false).applyTo(healthy).allergyKnowledge)
        assertEquals(Knowledge.NOT_ASKED, ShareSelection(medications = false).applyTo(DemoPatient).medicationKnowledge)
    }

    @Test
    fun removesOnlyWhatWasUnchecked() {
        val sent = ShareSelection(results = false, contact = false).applyTo(DemoPatient)
        assertNull(sent.person.emergencyContact)
        assertEquals(DemoPatient.recordCount - DemoPatient.results.size, sent.recordCount)
        assertEquals(DemoPatient.medications, sent.medications)
    }
}
