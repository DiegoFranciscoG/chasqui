package io.github.diegofranciscog.chasqui.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.diegofranciscog.chasqui.app.resources.Res
import io.github.diegofranciscog.chasqui.app.resources.alergias_nudo
import io.github.diegofranciscog.chasqui.app.resources.alergias_punta
import io.github.diegofranciscog.chasqui.app.resources.alergias_tramo
import io.github.diegofranciscog.chasqui.app.resources.atkinson_bold
import io.github.diegofranciscog.chasqui.app.resources.atkinson_regular
import io.github.diegofranciscog.chasqui.app.resources.atkinson_semibold
import io.github.diegofranciscog.chasqui.app.resources.examenes_nudo
import io.github.diegofranciscog.chasqui.app.resources.examenes_punta
import io.github.diegofranciscog.chasqui.app.resources.examenes_tramo
import io.github.diegofranciscog.chasqui.app.resources.medicinas_nudo
import io.github.diegofranciscog.chasqui.app.resources.medicinas_punta
import io.github.diegofranciscog.chasqui.app.resources.medicinas_tramo
import io.github.diegofranciscog.chasqui.app.resources.portada
import io.github.diegofranciscog.chasqui.app.resources.principal_tramo
import io.github.diegofranciscog.chasqui.app.resources.problemas_nudo
import io.github.diegofranciscog.chasqui.app.resources.problemas_punta
import io.github.diegofranciscog.chasqui.app.resources.problemas_tramo
import io.github.diegofranciscog.chasqui.app.resources.special_gothic_expanded
import io.github.diegofranciscog.chasqui.app.resources.vacunas_nudo
import io.github.diegofranciscog.chasqui.app.resources.vacunas_punta
import io.github.diegofranciscog.chasqui.app.resources.vacunas_tramo
import io.github.diegofranciscog.chasqui.rx.PrescriptionReader
import io.github.diegofranciscog.chasqui.rx.RxModel
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.imageResource

/** Special Gothic Expanded para titulares y Atkinson Hyperlegible, que distingue bien letras y números, para leer. */
@Composable
fun chasquiLook(): Look = Look(
    text = FontFamily(
        Font(Res.font.atkinson_regular, FontWeight.Normal),
        Font(Res.font.atkinson_semibold, FontWeight.SemiBold),
        Font(Res.font.atkinson_bold, FontWeight.Bold),
    ),
    display = FontFamily(Font(Res.font.special_gothic_expanded)),
    cover = imageResource(Res.drawable.portada),
    mainCord = imageResource(Res.drawable.principal_tramo),
    wool = mapOf(
        Category.ALLERGIES to wool(Res.drawable.alergias_tramo, Res.drawable.alergias_nudo, Res.drawable.alergias_punta),
        Category.MEDICATIONS to wool(Res.drawable.medicinas_tramo, Res.drawable.medicinas_nudo, Res.drawable.medicinas_punta),
        Category.CONDITIONS to wool(Res.drawable.problemas_tramo, Res.drawable.problemas_nudo, Res.drawable.problemas_punta),
        Category.RESULTS to wool(Res.drawable.examenes_tramo, Res.drawable.examenes_nudo, Res.drawable.examenes_punta),
        Category.IMMUNIZATIONS to wool(Res.drawable.vacunas_tramo, Res.drawable.vacunas_nudo, Res.drawable.vacunas_punta),
    ),
)

@Composable
private fun wool(length: DrawableResource, knot: DrawableResource, end: DrawableResource) =
    Wool(imageResource(length), imageResource(knot), imageResource(end))

suspend fun loadPrescriptionReader(): PrescriptionReader = PrescriptionReader(RxModel.load(Res.readBytes("files/rxmodel.bin")))
