package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Amarillo de q'olle. Encima de él la tinta es siempre [Black], también en modo oscuro. */
val Yellow = Color(0xFFF5B800)
val Black = Color(0xFF16110D)

/** Rojo de cochinilla para lo que puede hacer daño. Encima va texto blanco. */
val Crimson = Color(0xFFA50F34)

/**
 * Colores de lana teñida: cada parte de la ficha tiene el de su cuerda. El color nunca es la única pista, siempre
 * va con su nombre.
 */
@Immutable
data class Palette(
    val paper: Color,
    val panel: Color,
    val ink: Color,
    val soft: Color,
    val line: Color,
    val alert: Color,
    val cords: Map<Category, Color>,
)

private val Light = Palette(
    paper = Color.White,
    panel = Color(0xFFF1EFEB),
    ink = Black,
    soft = Color(0xFF5B524A),
    line = Color(0xFFD5CFC7),
    alert = Crimson,
    cords = mapOf(
        Category.ALLERGIES to Crimson,
        Category.MEDICATIONS to Color(0xFF123F94),
        Category.CONDITIONS to Color(0xFF5E3417),
        Category.RESULTS to Color(0xFF6B2F92),
        Category.IMMUNIZATIONS to Color(0xFF0F6142),
    ),
)

private val Dark = Palette(
    paper = Color(0xFF17120E),
    panel = Color(0xFF29221C),
    ink = Color(0xFFF4EFE8),
    soft = Color(0xFFBDB1A5),
    line = Color(0xFF473D34),
    alert = Color(0xFFFF8FA6),
    cords = mapOf(
        Category.ALLERGIES to Color(0xFFFF8FA6),
        Category.MEDICATIONS to Color(0xFF93B8FF),
        Category.CONDITIONS to Color(0xFFE0B08A),
        Category.RESULTS to Color(0xFFD0A6EF),
        Category.IMMUNIZATIONS to Color(0xFF7FD0A8),
    ),
)

val LocalPalette = staticCompositionLocalOf { Light }

@Composable
fun ChasquiTheme(look: Look, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val palette = if (dark) Dark else Light
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(LocalPalette provides palette, LocalLook provides look) {
        MaterialTheme(
            colorScheme = scheme.copy(
                primary = palette.ink,
                onPrimary = palette.paper,
                background = palette.paper,
                onBackground = palette.ink,
                surface = palette.paper,
                onSurface = palette.ink,
                surfaceVariant = palette.panel,
                onSurfaceVariant = palette.soft,
                outline = palette.ink,
                error = palette.alert,
            ),
            typography = typography(look),
            content = content,
        )
    }
}

private fun typography(look: Look): Typography {
    fun style(family: FontFamily, size: Int, line: Int, weight: FontWeight = FontWeight.Normal, spacing: Double = 0.0) = TextStyle(
        fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = spacing.em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
    return Typography(
        displaySmall = style(look.display, 37, 37, spacing = -0.02),
        headlineLarge = style(look.display, 30, 31, spacing = -0.02),
        headlineSmall = style(look.display, 25, 27, spacing = -0.015),
        titleLarge = style(look.display, 19, 23, spacing = -0.01),
        titleMedium = style(look.text, 18, 23, FontWeight.Bold),
        bodyLarge = style(look.text, 18, 25),
        bodyMedium = style(look.text, 16, 22),
        bodySmall = style(look.text, 15, 20),
        labelLarge = style(look.text, 17, 22, FontWeight.Bold),
        labelMedium = style(look.text, 14, 18, FontWeight.SemiBold),
        labelSmall = style(look.text, 14, 18),
    )
}
