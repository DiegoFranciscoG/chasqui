package io.github.diegofranciscog.chasqui.app

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily

/** Piezas de lana de un color: un tramo que se repite, un nudo y la punta deshilachada. */
@Immutable
class Wool(val length: ImageBitmap, val knot: ImageBitmap, val end: ImageBitmap)

/** Letras e imágenes de la app. Las imágenes se dibujan con `art/quipu.py`. */
@Immutable
class Look(
    val text: FontFamily,
    val display: FontFamily,
    val cover: ImageBitmap,
    val mainCord: ImageBitmap,
    val wool: Map<Category, Wool>,
)

val LocalLook = staticCompositionLocalOf<Look> { error("Falta ChasquiTheme") }
