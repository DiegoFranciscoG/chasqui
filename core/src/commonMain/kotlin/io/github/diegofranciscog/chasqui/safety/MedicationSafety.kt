package io.github.diegofranciscog.chasqui.safety

import io.github.diegofranciscog.chasqui.catalog.Catalog
import io.github.diegofranciscog.chasqui.model.CodeSystem
import io.github.diegofranciscog.chasqui.model.Medication
import io.github.diegofranciscog.chasqui.model.PatientSummary

enum class AlertKind { ALLERGY, DUPLICATE }

data class SafetyAlert(val kind: AlertKind, val medicine: String, val because: String, val atcGroup: String)

/**
 * Compara medicinas activas con alergias y entre sí usando la jerarquía ATC de la OMS.
 *
 * Solo avisa de dos cosas que se deducen del código: la medicina pertenece a un grupo al que la persona
 * declaró alergia, o hay dos medicinas del mismo subgrupo químico. No revisa interacciones ni dosis, y que
 * no haya avisos no significa que la combinación sea segura.
 */
object MedicationSafety {
    /** Longitud del subgrupo químico ATC (cuarto nivel), por ejemplo `M01AE`. */
    private const val CHEMICAL_SUBGROUP = 5

    fun check(summary: PatientSummary): List<SafetyAlert> {
        val active = summary.medications.filter { it.active && it.medicine.system == CodeSystem.ATC }
        return allergyAlerts(summary, active) + duplicateAlerts(active)
    }

    private fun allergyAlerts(summary: PatientSummary, active: List<Medication>): List<SafetyAlert> =
        summary.allergies.flatMap { allergy ->
            val groups = Catalog.allergens.firstOrNull {
                it.concept.system == allergy.substance.system && it.concept.code == allergy.substance.code
            }?.atcGroups ?: listOfNotNull(allergy.substance.code.takeIf { allergy.substance.system == CodeSystem.ATC })
            active.mapNotNull { medication ->
                val group = groups.firstOrNull { medication.medicine.code.orEmpty().startsWith(it) }
                group?.let { SafetyAlert(AlertKind.ALLERGY, medication.medicine.text, allergy.substance.text, it) }
            }
        }

    private fun duplicateAlerts(active: List<Medication>): List<SafetyAlert> =
        active.groupBy { it.medicine.code.orEmpty().take(CHEMICAL_SUBGROUP) }
            .filter { (subgroup, items) -> subgroup.length == CHEMICAL_SUBGROUP && items.size > 1 }
            .map { (subgroup, items) ->
                SafetyAlert(
                    AlertKind.DUPLICATE,
                    items.last().medicine.text,
                    items.dropLast(1).joinToString(" y ") { it.medicine.text },
                    subgroup,
                )
            }
}
