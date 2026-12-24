package io.github.diegofranciscog.chasqui.model

import kotlinx.serialization.Serializable
import kotlin.jvm.JvmInline

/**
 * Fecha clínica con la precisión que recuerda la persona: `2019`, `2019-03` o `2019-03-14`.
 * Es el mismo formato que admite el tipo `dateTime` de FHIR R4.
 */
@Serializable
@JvmInline
value class PartialDate(val iso: String) : Comparable<PartialDate> {
    init {
        require(isValid(iso)) { "Fecha no válida: usa AAAA, AAAA-MM o AAAA-MM-DD" }
    }

    override fun compareTo(other: PartialDate): Int = iso.compareTo(other.iso)

    override fun toString(): String = iso

    companion object {
        private val SHAPE = Regex("""(\d{4})(?:-(\d{2})(?:-(\d{2}))?)?""")
        private val YEARS = 1880..2200

        fun isValid(text: String): Boolean {
            val (year, month, day) = SHAPE.matchEntire(text)?.destructured ?: return false
            val y = year.toInt()
            val m = month.ifEmpty { "01" }.toInt()
            val d = day.ifEmpty { "01" }.toInt()
            return y in YEARS && m in 1..12 && d in 1..daysInMonth(y, m)
        }

        fun orNull(text: String?): PartialDate? = text?.trim()?.takeIf(::isValid)?.let(::PartialDate)

        private fun daysInMonth(year: Int, month: Int): Int = when (month) {
            2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
    }
}
