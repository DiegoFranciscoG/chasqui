package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.diegofranciscog.chasqui.data.Answers
import io.github.diegofranciscog.chasqui.data.SummaryStore
import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.model.PatientSummary
import kotlinx.coroutines.launch

@Composable
fun Welcome(services: Services, navigator: Navigator) {
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(Yellow)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Image(
                LocalLook.current.cover,
                "Cinco cuerdas de lana de colores con nudos, atadas a una cuerda principal como en un quipu",
                Modifier.fillMaxWidth().height(330.dp).drawWithContent {
                    drawContent()
                    // La sombra de la foto se funde con el amarillo liso de abajo.
                    drawRect(Brush.verticalGradient(0.9f to Color.Transparent, 1f to Yellow))
                },
                // En vertical se ve la mitad derecha, donde cuelgan las cinco cuerdas.
                alignment = BiasAlignment(0.86f, -1f),
                contentScale = ContentScale.Crop,
            )
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(
                    "Lo que tomas y lo que te hace mal",
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.displaySmall,
                    color = Black,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "Anótalo una vez. Cuando alguien te atienda le muestras un código, y lo lee aunque no haya señal.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Black,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Queda cifrado en este teléfono. Sale de aquí cuando tú lo muestras.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Black,
                )
                Spacer(Modifier.height(20.dp))
            }
        }
        Column(
            Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PrimaryButton("Empezar mi ficha", { navigator.open(Screen.PersonForm) }, onYellow = true)
            SecondaryButton("Ver la ficha de Rosa Elena, inventada", { scope.launch { services.store.fill(DemoPatient) } }, onYellow = true)
        }
    }
}

/** Copia una ficha completa al teléfono. */
suspend fun SummaryStore.fill(summary: PatientSummary) {
    save(Answers(summary.noKnownAllergies, summary.noMedications, summary.noConditions))
    summary.allergies.forEach { save(it) }
    summary.medications.forEach { save(it) }
    summary.conditions.forEach { save(it) }
    summary.results.forEach { save(it) }
    summary.immunizations.forEach { save(it) }
    // La persona va al final: la ficha aparece completa y no dato por dato.
    save(summary.person)
}
