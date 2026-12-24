package io.github.diegofranciscog.chasqui.card

import io.github.diegofranciscog.chasqui.fhir.SummaryBundle
import io.github.diegofranciscog.chasqui.model.PatientSummary

/** Lo que quedó fuera del QR por espacio, para decírselo al paciente antes de que lo muestre. */
data class Omitted(val immunizations: Int = 0, val results: Int = 0, val inactiveConditions: Int = 0) {
    val total: Int get() = immunizations + results + inactiveConditions
}

data class EmergencyCard(val jws: String, val omitted: Omitted)

/** Arma el QR de emergencia y, si no cabe, quita primero lo menos urgente. */
object EmergencyCardBuilder {
    /**
     * Alergias, medicinas activas y problemas activos nunca se recortan: si ni así cabe, falla y la app
     * ofrece el enlace con la ficha completa.
     */
    suspend fun build(
        summary: PatientSummary,
        key: DeviceKey,
        nowSeconds: Long,
        maxJwsLength: Int = CardCode.SCREEN_JWS,
    ): EmergencyCard {
        for (candidate in candidates(summary)) {
            val jws = HealthCard.issue(SummaryBundle.compact(candidate), key, nowSeconds)
            if (jws.length <= maxJwsLength) return EmergencyCard(jws, omitted(summary, candidate))
        }
        throw HealthCardException("La ficha es demasiado larga para un QR; comparte un enlace")
    }

    private fun candidates(summary: PatientSummary): Sequence<PatientSummary> = sequence {
        var current = summary
        yield(current)
        while (current.immunizations.isNotEmpty()) {
            current = current.copy(immunizations = current.immunizations.sortedByDescending { it.givenOn }.dropLast(1))
            yield(current)
        }
        while (current.results.isNotEmpty()) {
            current = current.copy(results = current.results.sortedByDescending { it.takenOn }.dropLast(1))
            yield(current)
        }
        if (current.conditions.any { !it.active }) yield(current.copy(conditions = current.conditions.filter { it.active }))
    }

    private fun omitted(full: PatientSummary, sent: PatientSummary) = Omitted(
        immunizations = full.immunizations.size - sent.immunizations.size,
        results = full.results.size - sent.results.size,
        inactiveConditions = full.conditions.size - sent.conditions.size,
    )
}
