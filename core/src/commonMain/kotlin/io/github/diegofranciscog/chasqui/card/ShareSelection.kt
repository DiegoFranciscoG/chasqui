package io.github.diegofranciscog.chasqui.card

import io.github.diegofranciscog.chasqui.model.PatientSummary

/**
 * Qué partes de la ficha salen del teléfono. Lo que se quita viaja como "sin información" y nunca como "no tiene":
 * quien atiende debe saber que tiene que preguntar.
 */
data class ShareSelection(
    val allergies: Boolean = true,
    val medications: Boolean = true,
    val conditions: Boolean = true,
    val results: Boolean = true,
    val immunizations: Boolean = true,
    val contact: Boolean = true,
) {
    fun applyTo(summary: PatientSummary): PatientSummary = summary.copy(
        person = if (contact) summary.person else summary.person.copy(emergencyContact = null),
        allergies = if (allergies) summary.allergies else emptyList(),
        noKnownAllergies = allergies && summary.noKnownAllergies,
        medications = if (medications) summary.medications else emptyList(),
        noMedications = medications && summary.noMedications,
        conditions = if (conditions) summary.conditions else emptyList(),
        noConditions = conditions && summary.noConditions,
        results = if (results) summary.results else emptyList(),
        immunizations = if (immunizations) summary.immunizations else emptyList(),
    )
}

/** Datos anotados en la ficha, sin contar los de identidad. */
val PatientSummary.recordCount: Int
    get() = allergies.size + medications.size + conditions.size + results.size + immunizations.size
