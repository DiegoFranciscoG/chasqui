package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.diegofranciscog.chasqui.catalog.Catalog
import io.github.diegofranciscog.chasqui.data.TextReaderException
import io.github.diegofranciscog.chasqui.model.Concept
import io.github.diegofranciscog.chasqui.model.Medication
import io.github.diegofranciscog.chasqui.rx.PrescribedMedicine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface Reading {
    data object Waiting : Reading
    data object Working : Reading
    data class Done(val photo: ByteArray, val drafts: List<Draft>) : Reading
}

/** Una medicina leída que la persona corrige. No se guarda hasta que marca que la revisó. */
@Stable
private class Draft(read: PrescribedMedicine) {
    val written = read.written
    var name by mutableStateOf(read.match?.name ?: read.written)
    var strength by mutableStateOf(read.strength.orEmpty())
    var dosage by mutableStateOf(read.dosage.orEmpty())
    var reviewed by mutableStateOf(false)

    fun concept(): Concept = Catalog.searchMedicines(name).firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }?.toConcept()
        ?: Concept(name.trim())
}

@Composable
fun PrescriptionPage(services: Services, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf<Reading>(Reading.Waiting) }
    var failure by remember { mutableStateOf<String?>(null) }

    fun read(photo: suspend () -> ByteArray?) {
        scope.launch {
            failure = null
            try {
                val image = photo() ?: return@launch
                reading = Reading.Working
                val found = withContext(Dispatchers.Default) {
                    services.prescriptionReader().read(services.device.textReader.read(image))
                }
                if (found.isEmpty()) {
                    failure = "No encontré medicinas en la foto. Prueba con más luz y la receta completa dentro del cuadro."
                    reading = Reading.Waiting
                } else {
                    reading = Reading.Done(image, found.map(::Draft))
                }
            } catch (e: TextReaderException) {
                failure = e.message
                reading = Reading.Waiting
            }
        }
    }

    when (val now = reading) {
        is Reading.Done -> Review(now, services, onAgain = { reading = Reading.Waiting }, onSaved = onBack)
        else -> Page(
            "Leer una receta",
            onBack,
            footer = {
                val busy = now is Reading.Working
                PrimaryButton(if (busy) "Leyendo la receta" else "Tomar una foto", { read(services.device.photos::take) }, enabled = !busy)
                if (!busy) SecondaryButton("Elegir una foto", { read(services.device.photos::choose) })
            },
        ) {
            Text(
                "Toma una foto de la receta y el teléfono anota las medicinas. Tú revisas cada una antes de guardarla.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Lee recetas impresas. Con letra a mano se equivoca mucho. La foto no sale del teléfono ni se guarda.",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalPalette.current.soft,
            )
            failure?.let { Notice(it, Modifier.padding(top = 18.dp), alert = true) }
        }
    }
}

@Composable
private fun Review(done: Reading.Done, services: Services, onAgain: () -> Unit, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ready = done.drafts.count { it.reviewed && it.name.isNotBlank() }
    Page(
        "Compara con la receta",
        onAgain,
        footer = {
            val text = if (ready == 0) "Marca las que ya revisaste" else "Guardar ${plural(ready, "medicina", "medicinas")}"
            PrimaryButton(text, {
                scope.launch {
                    for (draft in done.drafts.filter { it.reviewed && it.name.isNotBlank() }) {
                        services.store.save(
                            Medication(
                                services.store.newId(), draft.concept(),
                                draft.strength.trim().ifEmpty { null }, draft.dosage.trim().ifEmpty { null },
                            ),
                        )
                    }
                    onSaved()
                }
            }, enabled = ready > 0)
        },
    ) {
        val photo = remember(done.photo) { services.device.decode(done.photo) }
        if (photo != null) {
            Image(photo, "Foto de la receta", Modifier.fillMaxWidth().heightIn(max = 300.dp), contentScale = ContentScale.Fit)
            Spacer(Modifier.height(18.dp))
        }
        Text(
            "La lectura puede fallar. Una medicina o una cantidad equivocada hace daño: revisa letra por letra.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(18.dp))
        done.drafts.forEach { DraftFields(it) }
    }
}

@Composable
private fun DraftFields(draft: Draft) {
    Column(Modifier.fillMaxWidth().padding(bottom = 22.dp)) {
        Rule(Modifier.padding(bottom = 16.dp))
        val known = remember(draft.name) { draft.concept().isCoded }
        Field(
            "Medicina", draft.name, { draft.name = it; draft.reviewed = false },
            help = if (known) "En la receta dice: ${draft.written}" else "No está en el catálogo. Se guarda como la escribas; en la receta dice: ${draft.written}",
        )
        Field("Cantidad", draft.strength, { draft.strength = it; draft.reviewed = false }, sentence = false, help = "No se leyó".takeIf { draft.strength.isEmpty() })
        Field("Cómo se toma", draft.dosage, { draft.dosage = it; draft.reviewed = false }, help = "No se leyó".takeIf { draft.dosage.isEmpty() })
        Check("Ya la comparé con la receta", draft.reviewed, { draft.reviewed = it })
    }
}
