package io.github.diegofranciscog.chasqui.app

import io.github.diegofranciscog.chasqui.model.Allergy
import io.github.diegofranciscog.chasqui.model.Condition
import io.github.diegofranciscog.chasqui.model.Immunization
import io.github.diegofranciscog.chasqui.model.LabResult
import io.github.diegofranciscog.chasqui.model.Medication
import io.github.diegofranciscog.chasqui.model.PartialDate
import io.github.diegofranciscog.chasqui.model.Person
import io.github.diegofranciscog.chasqui.model.Severity
import io.github.diegofranciscog.chasqui.safety.AlertKind
import io.github.diegofranciscog.chasqui.safety.SafetyAlert
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

private val MONTHS = listOf(
    "enero", "febrero", "marzo", "abril", "mayo", "junio",
    "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
)

/** `2014`, `mayo de 2014` o `14 de mayo de 2014`, según lo que recuerde la persona. */
fun PartialDate.spoken(): String {
    val parts = iso.split('-').map { it.toInt() }
    return when (parts.size) {
        1 -> "${parts[0]}"
        2 -> "${MONTHS[parts[1] - 1]} de ${parts[0]}"
        else -> "${parts[2]} de ${MONTHS[parts[1] - 1]} de ${parts[0]}"
    }
}

/** `en 2014`, `en mayo de 2014` o `el 14 de mayo de 2014`. */
fun PartialDate.spokenWhen(): String = (if (iso.count { it == '-' } == 2) "el " else "en ") + spoken()

fun localDate(epochSeconds: Long, zone: TimeZone = TimeZoneContext.System.currentTimeZone()): LocalDate =
    Instant.fromEpochSeconds(epochSeconds).toLocalDateTime(zone).date

/** `24 de diciembre, 15:04`. */
fun spokenMoment(epochSeconds: Long, zone: TimeZone = TimeZoneContext.System.currentTimeZone()): String {
    val at = Instant.fromEpochSeconds(epochSeconds).toLocalDateTime(zone)
    return "${at.day} de ${MONTHS[at.month.ordinal]}, ${at.hour.twoDigits()}:${at.minute.twoDigits()}"
}

private fun Int.twoDigits() = toString().padStart(2, '0')

/** Años cumplidos. Sin mes ni día conocidos cuenta solo la diferencia de años. */
fun Person.ageOn(today: LocalDate): Int {
    val birth = birthDate.iso.split('-').map { it.toInt() }
    val hadBirthday = today.month.ordinal + 1 to today.day
    val before = birth.size > 1 && compareValuesBy(hadBirthday, birth[1] to birth.getOrElse(2) { 1 }, { it.first }, { it.second }) < 0
    return today.year - birth[0] - if (before) 1 else 0
}

val Person.fullName: String get() = "$givenName $familyName"

/** Línea principal y detalle de cada dato, tal como se leen en la ficha. */
data class Line(val id: String, val title: String, val detail: String?, val past: Boolean = false)

fun Allergy.line() = Line(
    id,
    substance.text,
    listOfNotNull(
        when (severity) {
            Severity.SEVERE -> "Grave"
            Severity.MILD -> "Leve"
            Severity.UNKNOWN -> "No sabe si es grave"
        },
        reaction,
    ).joinToString(". "),
)

fun Medication.line() = Line(
    id,
    listOfNotNull(medicine.text, strength).joinToString(" "),
    listOfNotNull(dosage, since?.let { "desde ${it.spoken()}" }).joinToString(", ").ifEmpty { null },
    past = !active,
)

fun Condition.line() = Line(
    id,
    problem.text,
    listOfNotNull(if (active) null else "Ya no lo tiene", since?.let { "Desde ${it.spoken()}" }).joinToString(". ").ifEmpty { null },
    past = !active,
)

fun LabResult.line() = Line(id, listOfNotNull("${test.text}:", value, unit).joinToString(" "), takenOn.spoken())

fun Immunization.line() = Line(
    id,
    vaccine.text,
    listOfNotNull(dose?.let { "Dosis $it" }, givenOn.spoken()).joinToString(", "),
)

fun SafetyAlert.sentence(): String = when (kind) {
    AlertKind.ALLERGY -> "$medicine es del grupo al que declaraste alergia: $because."
    AlertKind.DUPLICATE -> "$medicine y $because son del mismo tipo de medicina."
}

fun plural(count: Int, one: String, many: String): String = if (count == 1) "1 $one" else "$count $many"
