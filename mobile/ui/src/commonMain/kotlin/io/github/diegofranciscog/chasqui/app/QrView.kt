package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.diegofranciscog.chasqui.qr.QrCode
import kotlin.math.floor

/** Margen blanco que necesitan los lectores alrededor del código, en cuadros. */
private const val QUIET_ZONE = 4

/** El código va siempre en negro sobre blanco, también en modo oscuro: invertido, muchos lectores no lo leen. */
@Composable
fun QrView(qr: QrCode, description: String, modifier: Modifier = Modifier) {
    Canvas(
        modifier.fillMaxWidth().aspectRatio(1f).background(Color.White).semantics { contentDescription = description },
    ) {
        val cells = qr.size + 2 * QUIET_ZONE
        // Cuadros de un número entero de píxeles: los bordes quedan nítidos y no aparecen líneas grises.
        val cell = floor(size.minDimension / cells).coerceAtLeast(1f)
        val start = floor((size.minDimension - cell * qr.size) / 2)
        for (y in 0 until qr.size) {
            var x = 0
            while (x < qr.size) {
                if (!qr[x, y]) {
                    x++
                    continue
                }
                val from = x
                while (x < qr.size && qr[x, y]) x++
                drawRect(Color.Black, Offset(start + from * cell, start + y * cell), Size((x - from) * cell, cell))
            }
        }
    }
}
