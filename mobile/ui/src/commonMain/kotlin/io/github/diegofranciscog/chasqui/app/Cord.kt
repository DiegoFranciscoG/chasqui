package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.diegofranciscog.chasqui.model.PatientSummary
import kotlin.math.roundToInt

// Medidas de las piezas en radios de cuerda, tal como las dibuja art/quipu.py.
private const val CORD_WIDTH = 5f
private const val TURN = 5.2f
private const val KNOT_WIDTH = 7.4f
private const val KNOT_HEIGHT = 7.8f
private const val END_HEIGHT = 6.8f

/** Radio de la cuerda en el resumen y en la lista. */
private val SmallUnit = 2.9.dp
private val RowUnit = 3.5.dp

/** Con más nudos la cuerda dejaría de caber; el número exacto va escrito debajo. */
private const val MAX_KNOTS = 5

/**
 * Resumen de la ficha como un quipu: una cuerda por cada parte y un nudo por cada dato anotado. Una cuerda lisa
 * muestra de un vistazo qué falta llenar. Al tocarla, la pantalla baja a esa parte. Va siempre sobre [Yellow].
 */
@Composable
fun Quipu(summary: PatientSummary, onOpen: (Category) -> Unit, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val most = Category.entries.maxOf { it.count(summary) }.coerceIn(2, MAX_KNOTS)
    val cordHeight = SmallUnit * (KNOT_HEIGHT + KNOT_HEIGHT * most + END_HEIGHT + 3)
    Row(
        modifier.fillMaxWidth().drawBehind { drawMainCord(look.mainCord, SmallUnit.toPx() * 1.25f, 12.dp.toPx()) }
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        for (category in Category.entries) {
            Pendant(category, category.count(summary), cordHeight, Modifier.weight(1f)) { onOpen(category) }
        }
    }
}

@Composable
private fun Pendant(category: Category, count: Int, cordHeight: Dp, modifier: Modifier, onOpen: () -> Unit) {
    val wool = LocalLook.current.wool.getValue(category)
    val said = if (count == 0) "${category.title}, sin datos" else "${category.title}, $count"
    Column(
        modifier.clickable(onClickLabel = "Ver ${category.title}", role = Role.Button, onClick = onOpen)
            .clearAndSetSemantics {
                contentDescription = said
                role = Role.Button
                onClick("Ver ${category.title}") { onOpen(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.fillMaxWidth().height(cordHeight)) {
            val u = SmallUnit.toPx()
            val x = size.width / 2
            val knots = count.coerceAtMost(MAX_KNOTS)
            val end = u * (KNOT_HEIGHT * (1 + knots) + 3)
            drawCord(wool, x, u * 3, end, u)
            drawPiece(wool.end, x, end, u * CORD_WIDTH, u * END_HEIGHT)
            drawPiece(wool.knot, x, 0f, u * KNOT_WIDTH, u * KNOT_HEIGHT)
            repeat(knots) { drawPiece(wool.knot, x, u * (KNOT_HEIGHT * (it + 1) + 2), u * KNOT_WIDTH, u * KNOT_HEIGHT) }
        }
        Text(count.toString(), style = MaterialTheme.typography.titleLarge, color = Black)
        Text(
            category.short,
            Modifier.padding(bottom = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = Black,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** Dónde va el nudo de un renglón: al empezar la parte, atado a la anterior, o a la altura del dato. */
enum class Tie { START, ENTRY, NONE }

/** Tramo de cuerda a la izquierda de un renglón. */
fun Modifier.cord(wool: Wool, tie: Tie): Modifier = drawBehind {
    val u = RowUnit.toPx()
    val x = u * KNOT_WIDTH / 2
    val top = if (tie == Tie.START) u * 2 else 0f
    drawCord(wool, x, top, size.height, u)
    if (tie != Tie.NONE) drawPiece(wool.knot, x, if (tie == Tie.START) -u / 2 else 6.dp.toPx(), u * KNOT_WIDTH, u * KNOT_HEIGHT)
}

private fun DrawScope.drawCord(wool: Wool, x: Float, from: Float, to: Float, u: Float) {
    clipRect(top = from, bottom = to) {
        // Se dibuja desde abajo para que el último tramo empalme con la punta.
        var bottom = to
        while (bottom > from) {
            drawPiece(wool.length, x, bottom - u * TURN, u * CORD_WIDTH, u * TURN + 1)
            bottom -= u * TURN
        }
    }
}

private fun DrawScope.drawMainCord(image: ImageBitmap, u: Float, middle: Float) {
    var x = 0f
    while (x < size.width) {
        drawPiece(image, x + u * TURN / 2, middle - u * CORD_WIDTH / 2, u * TURN + 1, u * CORD_WIDTH)
        x += u * TURN
    }
}

private fun DrawScope.drawPiece(image: ImageBitmap, centerX: Float, top: Float, width: Float, height: Float) = drawImage(
    image,
    srcOffset = IntOffset.Zero,
    srcSize = IntSize(image.width, image.height),
    dstOffset = IntOffset((centerX - width / 2).roundToInt(), top.roundToInt()),
    dstSize = IntSize(width.roundToInt(), height.roundToInt()),
    filterQuality = FilterQuality.Medium,
)
