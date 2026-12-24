package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.diegofranciscog.chasqui.data.LinkClient
import io.github.diegofranciscog.chasqui.data.Settings
import io.github.diegofranciscog.chasqui.fhir.SummaryBundle
import io.github.diegofranciscog.chasqui.model.PartialDate
import kotlinx.coroutines.launch

@Composable
fun SettingsPage(services: Services, onBack: () -> Unit, onErased: () -> Unit) {
    val scope = rememberCoroutineScope()
    val summary by services.store.summary.collectAsState()
    val settings by services.store.settings.collectAsState()
    var server by remember { mutableStateOf(settings.linkServer.orEmpty()) }
    var serverNote by remember { mutableStateOf<String?>(null) }
    var serverError by remember { mutableStateOf<String?>(null) }
    val official by services.catalogs.official.collectAsState()
    var updateNote by remember { mutableStateOf<String?>(null) }
    var exported by remember { mutableStateOf(false) }
    var erasing by remember { mutableStateOf(false) }

    Page("Ajustes", onBack) {
        Heading("Llevarte tus datos")
        Paragraph("Guarda tu ficha en un archivo FHIR, el formato que usan los sistemas de los hospitales. El archivo no va cifrado.")
        val known = summary
        SecondaryButton("Guardar archivo", {
            if (known != null) {
                scope.launch {
                    val store = services.store
                    val json = SummaryBundle.document(known, store.newId(), isoNow(services.now()), store::newId, indent = true)
                    exported = services.device.saveFile("chasqui-ficha.json", json)
                }
            }
        })
        if (exported) Notice("Archivo guardado.", Modifier.padding(top = 10.dp))

        Heading("Lista de medicinas")
        val lists = listOfNotNull(
            official?.medicines?.let { "${it.source.name}, leído ${PartialDate(it.readOn).spokenWhen()}." },
            official?.safetyReports?.let { "${it.source.name}, leídos ${PartialDate(it.readOn).spokenWhen()}." },
        )
        if (lists.isEmpty()) {
            Paragraph("Todavía usas la lista que vino con la app. Cuando haya internet se descarga la oficial.")
        } else {
            lists.forEach { Text(it, Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodyLarge) }
        }
        Paragraph("Se descarga sola una vez al día. Baja completa, así que nadie puede saber cuáles tomas.")
        SecondaryButton("Buscar cambios", {
            scope.launch { updateNote = if (services.catalogs.refresh()) "Lista al día" else "No se pudo descargar. Se queda la que tienes." }
        })
        updateNote?.let { Notice(it, Modifier.padding(top = 10.dp)) }

        Heading("Servidor de enlaces")
        Paragraph("Solo hace falta para compartir con un enlace que vence. El código QR funciona sin esto.")
        Field(
            "Dirección del servidor", server,
            {
                server = it.trim()
                serverNote = null
                serverError = null
            },
            help = serverNote, error = serverError, keyboard = KeyboardType.Uri, sentence = false,
        )
        SecondaryButton("Guardar dirección", {
            val url = server.trimEnd('/')
            if (url.isNotEmpty() && !LinkClient.isSafeServer(url)) {
                serverError = "La dirección debe empezar con https://"
            } else {
                scope.launch {
                    services.store.save(Settings(url.ifEmpty { null }))
                    serverNote = if (url.isEmpty()) "Sin servidor" else "Dirección guardada"
                }
            }
        })

        Heading("Borrar todo")
        Paragraph("Borra tu ficha, lo que compartiste y la clave que la cifra. No hay copia en ningún otro lado.")
        SecondaryButton("Borrar mi ficha", { erasing = true }, danger = true)

        Heading("Sobre chasqui")
        Paragraph(
            "Es un cuaderno para llevar tus datos. No da diagnósticos ni consejos médicos. Los avisos sobre medicinas " +
                "comparan solo alergias y grupos; que no aparezcan no significa que todo esté bien.",
        )
    }
    if (erasing) {
        ConfirmDialog(
            title = "¿Borrar toda tu ficha?",
            text = "No se puede recuperar. Los enlaces que ya creaste siguen activos hasta que venzan; anúlalos antes si quieres.",
            confirm = "Borrar todo",
            onConfirm = {
                scope.launch {
                    services.store.eraseEverything()
                    onErased()
                }
            },
            onDismiss = { erasing = false },
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.padding(top = 26.dp, bottom = 6.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun Paragraph(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalPalette.current.soft)
    Spacer(Modifier.height(14.dp))
}
