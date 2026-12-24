package io.github.diegofranciscog.chasqui.rx

import io.github.diegofranciscog.chasqui.catalog.foldAccents

/** Pasa las abreviaturas de una receta a frases que cualquier persona entiende. */
internal object RxText {
    private val HOURS = Regex("""c(?:/|ada)?\s*/?\s*(\d{1,2})\s*(?:h|hr|hrs|hora|horas)\.?""")
    private val PATTERN = Regex("""([01234])\s*-\s*([01234])\s*-\s*([01234])""")
    private val DAYS = Regex("""(?:por|x|durante)?\s*(\d{1,3})\s*(?:d|dia|dias)\.?""")
    private val AMOUNT = Regex("""([\d.,/]+|\p{L}+)\s*(.*)""")
    private val UNIT_GAP = Regex("""(\d)\s*(mg|mcg|g|ml|ui|%)""", RegexOption.IGNORE_CASE)
    private val WORDS = mapOf("una" to "1", "un" to "1", "dos" to "2", "tres" to "3", "media" to "1/2")
    private val UNITS = mapOf(
        "tab" to "tableta", "tabs" to "tableta", "tableta" to "tableta", "tabletas" to "tableta",
        "comprimido" to "tableta", "comprimidos" to "tableta", "comp" to "tableta",
        "cap" to "cápsula", "caps" to "cápsula", "capsula" to "cápsula", "capsulas" to "cápsula",
        "ml" to "ml", "cc" to "ml", "gota" to "gota", "gotas" to "gota",
        "puff" to "inhalación", "inhalacion" to "inhalación", "inhalaciones" to "inhalación",
        "amp" to "ampolla", "ampolla" to "ampolla", "ampollas" to "ampolla",
        "aplicacion" to "aplicación", "aplicaciones" to "aplicación",
    )
    private val LATIN = mapOf("bid" to "2 veces al día", "tid" to "3 veces al día", "qd" to "una vez al día", "diario" to "cada día")

    /** Une palabras como en el papel: `c/8h`, `875/125 mg`, `0-0-1`. */
    fun join(tokens: List<String>): String = buildString {
        tokens.forEachIndexed { i, token ->
            val glued = i == 0 || token in GLUE || tokens[i - 1] in GLUE_AFTER
            if (!glued) append(' ')
            append(token)
        }
    }

    fun strength(text: String): String =
        UNIT_GAP.replace(text) { "${it.groupValues[1]} ${it.groupValues[2].let { u -> if (u.equals("ui", true)) "UI" else u.lowercase() }}" }

    fun take(text: String, form: String?): String {
        val (amount, unit) = AMOUNT.matchEntire(text.trim())?.destructured ?: return text
        val number = WORDS[amount.foldAccents()] ?: amount
        val known = UNITS[unit.key()] ?: UNITS[form.orEmpty().key()] ?: return "$number $unit".trim()
        return "$number ${plural(known, number)}"
    }

    fun frequency(text: String): String {
        val plain = text.foldAccents()
        LATIN[plain.trimEnd('.')]?.let { return it }
        HOURS.matchEntire(plain)?.let { return "cada ${it.groupValues[1]} horas" }
        PATTERN.matchEntire(plain)?.let { return moments(it.groupValues.drop(1).map(String::toInt)) }
        return text.lowercase()
    }

    fun duration(text: String): String {
        val days = DAYS.matchEntire(text.foldAccents())?.groupValues?.get(1)?.toInt() ?: return text.lowercase()
        return "por $days ${if (days == 1) "día" else "días"}"
    }

    /** `1-0-1` es mañana, tarde y noche. Si las cantidades cambian durante el día las escribe todas. */
    private fun moments(counts: List<Int>): String {
        val names = listOf("en la mañana", "en la tarde", "en la noche")
        val used = counts.zip(names).filter { (count, _) -> count > 0 }
        val same = used.map { it.first }.distinct().size <= 1
        val parts = used.map { (count, name) -> if (same) name else "$count $name" }
        return if (parts.size < 2) parts.joinToString("") else parts.dropLast(1).joinToString(", ") + " y " + parts.last()
    }

    private fun String.key() = foldAccents().trim().trimEnd('.')

    private fun plural(unit: String, number: String): String = when {
        unit == "ml" || number == "1" || number == "1/2" || number.startsWith("0") -> unit
        unit.endsWith("ón") -> unit.dropLast(2) + "ones"
        else -> unit + "s"
    }

    private val GLUE = setOf("/", "-", ".", ",", ")", "%")
    private val GLUE_AFTER = setOf("/", "-", "(")
}
