package io.github.diegofranciscog.chasqui.model

/** Cédula ecuatoriana: provincia 01-24 o 30, tercer dígito menor que 6 y verificador módulo 10. */
object NationalId {
    private val PROVINCES = (1..24) + 30

    fun isValid(id: String): Boolean {
        if (id.length != 10 || id.any { it !in '0'..'9' }) return false
        if (id.take(2).toInt() !in PROVINCES || id[2] > '5') return false
        val sum = id.take(9).mapIndexed { i, c ->
            val digit = c.digitToInt() * if (i % 2 == 0) 2 else 1
            if (digit > 9) digit - 9 else digit
        }.sum()
        return (10 - sum % 10) % 10 == id.last().digitToInt()
    }
}
