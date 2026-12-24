package io.github.diegofranciscog.chasqui.app

import io.github.diegofranciscog.chasqui.model.PatientSummary

/** Partes de la ficha, en el orden en que le sirven a quien atiende una emergencia. */
enum class Category(val title: String, val short: String, val add: String, val change: String) {
    ALLERGIES("Alergias", "Alergias", "Agregar alergia", "Cambiar alergia"),
    MEDICATIONS("Medicinas", "Medicinas", "Agregar medicina", "Cambiar medicina"),
    CONDITIONS("Problemas de salud", "Problemas", "Agregar problema de salud", "Cambiar problema de salud"),
    RESULTS("Exámenes", "Exámenes", "Agregar examen", "Cambiar examen"),
    IMMUNIZATIONS("Vacunas", "Vacunas", "Agregar vacuna", "Cambiar vacuna"),
    ;

    fun count(summary: PatientSummary): Int = when (this) {
        ALLERGIES -> summary.allergies.size
        MEDICATIONS -> summary.medications.size
        CONDITIONS -> summary.conditions.size
        RESULTS -> summary.results.size
        IMMUNIZATIONS -> summary.immunizations.size
    }
}
