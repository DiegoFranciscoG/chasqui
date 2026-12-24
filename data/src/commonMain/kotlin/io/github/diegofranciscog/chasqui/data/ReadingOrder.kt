package io.github.diegofranciscog.chasqui.data

/** Fragmento de texto encontrado en la foto. [x] y [middle] van de 0 a 1 desde la esquina superior izquierda. */
data class SeenText(val text: String, val x: Double, val middle: Double, val height: Double)

/**
 * Los lectores ópticos entregan fragmentos sueltos. En una receta el nombre, la cantidad y las indicaciones suelen
 * ir en columnas: se juntan los que están a la misma altura y se ordenan de izquierda a derecha.
 */
fun inReadingOrder(seen: List<SeenText>): String {
    val rows = mutableListOf<MutableList<SeenText>>()
    for (item in seen.sortedBy { it.middle }) {
        val row = rows.lastOrNull()?.takeIf { row ->
            val first = row.first()
            item.middle - first.middle < minOf(item.height, first.height) * SAME_ROW
        }
        if (row != null) row += item else rows += mutableListOf(item)
    }
    return rows.joinToString("\n") { row -> row.sortedBy { it.x }.joinToString("  ") { it.text } }
}

/** Dos fragmentos son del mismo renglón si sus centros se separan menos de media letra. */
private const val SAME_ROW = 0.5
