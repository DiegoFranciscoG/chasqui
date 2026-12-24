package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.unit.dp
import io.github.diegofranciscog.chasqui.card.CardCode
import io.github.diegofranciscog.chasqui.card.EmergencyCardBuilder
import io.github.diegofranciscog.chasqui.card.HealthCardException
import io.github.diegofranciscog.chasqui.card.Omitted
import io.github.diegofranciscog.chasqui.card.ShareSelection
import io.github.diegofranciscog.chasqui.card.recordCount
import io.github.diegofranciscog.chasqui.data.LinkClient
import io.github.diegofranciscog.chasqui.data.LinkClientException
import io.github.diegofranciscog.chasqui.data.ShareChannel
import io.github.diegofranciscog.chasqui.data.ShareDetail
import io.github.diegofranciscog.chasqui.fhir.SummaryBundle
import io.github.diegofranciscog.chasqui.model.PatientSummary
import io.github.diegofranciscog.chasqui.qr.QrCode
import io.github.diegofranciscog.chasqui.qr.QrLevel
import io.github.diegofranciscog.chasqui.qr.QrSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface Shared {
    data class Card(val qr: QrCode, val at: Long, val omitted: Omitted) : Shared
    data class Link(val qr: QrCode, val uri: String, val expiresAt: Long, val hasPasscode: Boolean) : Shared
}

@Composable
fun SharePage(summary: PatientSummary, services: Services, navigator: Navigator) {
    val scope = rememberCoroutineScope()
    val settings by services.store.settings.collectAsState()
    var selection by remember { mutableStateOf(ShareSelection()) }
    var byLink by remember { mutableStateOf(false) }
    var lifetime by remember { mutableStateOf(Lifetime.DAY) }
    var passcode by remember { mutableStateOf("") }
    var shared by remember { mutableStateOf<Shared?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }

    fun make() {
        if (byLink && passcode.isNotEmpty() && passcode.length < 4) {
            failure = "El código de acceso debe tener al menos 4 caracteres"
            return
        }
        failure = null
        working = true
        scope.launch {
            try {
                val sent = selection.applyTo(summary)
                val server = settings.linkServer
                shared = if (byLink && server != null) {
                    services.link(sent, server, lifetime, passcode)
                } else {
                    services.card(sent)
                }
            } catch (e: HealthCardException) {
                failure = e.message
            } catch (e: LinkClientException) {
                failure = e.message
            } finally {
                working = false
            }
        }
    }

    when (val done = shared) {
        is Shared.Card -> CardResult(done, onBack = { shared = null })
        is Shared.Link -> LinkResult(done, services, onBack = { shared = null })
        null -> Page(
            "¿Qué quieres mostrar?",
            navigator::back,
            footer = {
                failure?.let { Notice(it, alert = true) }
                val action = if (byLink) "Crear enlace" else "Mostrar código"
                PrimaryButton(if (working) "Preparando" else action, ::make, enabled = !working && (!byLink || settings.linkServer != null))
            },
        ) {
            SelectionList(summary, selection) { selection = it }
            Spacer(Modifier.height(20.dp))
            Choice("¿Cómo?", listOf(false to "Código, sin internet", true to "Enlace que vence"), byLink, { byLink = it })
            if (byLink) {
                LinkOptions(settings.linkServer, lifetime, { lifetime = it }, passcode, { passcode = it }) { navigator.open(Screen.Settings) }
            } else {
                Text(
                    "Quien lo escanee se queda con una copia. No se puede anular después.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalPalette.current.soft,
                )
            }
            Spacer(Modifier.height(12.dp))
            TextAction("Ver lo que ya compartí", { navigator.open(Screen.Shares) })
        }
    }
}

@Composable
private fun SelectionList(summary: PatientSummary, selection: ShareSelection, onChange: (ShareSelection) -> Unit) {
    fun detail(category: Category): String {
        val count = category.count(summary)
        return if (count == 0) "Sin datos" else plural(count, "dato", "datos")
    }
    val critical = "Sin esto, quien te atienda verá \"sin información\""
    Column {
        Check("Alergias", selection.allergies, { onChange(selection.copy(allergies = it)) },
            detail = if (selection.allergies) detail(Category.ALLERGIES) else critical)
        Check("Medicinas", selection.medications, { onChange(selection.copy(medications = it)) },
            detail = if (selection.medications) detail(Category.MEDICATIONS) else critical)
        Check("Problemas de salud", selection.conditions, { onChange(selection.copy(conditions = it)) },
            detail = if (selection.conditions) detail(Category.CONDITIONS) else critical)
        Check("Exámenes", selection.results, { onChange(selection.copy(results = it)) }, detail = detail(Category.RESULTS))
        Check("Vacunas", selection.immunizations, { onChange(selection.copy(immunizations = it)) }, detail = detail(Category.IMMUNIZATIONS))
        summary.person.emergencyContact?.let { contact ->
            Check("Contacto de emergencia", selection.contact, { onChange(selection.copy(contact = it)) }, detail = contact.name)
        }
    }
}

enum class Lifetime(val label: String, val seconds: Long) {
    HOUR("1 hora", 3_600),
    DAY("1 día", 86_400),
    WEEK("7 días", 604_800),
}

@Composable
private fun LinkOptions(
    server: String?,
    lifetime: Lifetime,
    onLifetime: (Lifetime) -> Unit,
    passcode: String,
    onPasscode: (String) -> Unit,
    onSettings: () -> Unit,
) {
    if (server == null) {
        Notice("Para crear enlaces hace falta la dirección de un servidor de chasqui.", title = "Falta el servidor")
        TextAction("Escribir la dirección", onSettings, Modifier.padding(top = 6.dp))
        return
    }
    Choice("¿Hasta cuándo?", Lifetime.entries.map { it to it.label }, lifetime, onLifetime)
    Field(
        "Código de acceso, si quieres", passcode, { onPasscode(it.take(64)) },
        help = "Dilo por otro medio, no en el mismo mensaje", sentence = false,
    )
    Text(
        "El archivo sale cifrado. El servidor lo guarda sin poder leerlo, y tú puedes anularlo cuando quieras.",
        style = MaterialTheme.typography.bodyMedium,
        color = LocalPalette.current.soft,
    )
}

@Composable
internal fun CardResult(card: Shared.Card, onBack: () -> Unit) = Page("Muestra este código", onBack) {
    QrView(card.qr, "Código QR con tu ficha")
    Spacer(Modifier.height(16.dp))
    Text(
        "Se abre con cualquier lector de tarjetas de salud o en la página de chasqui para médicos. Funciona sin internet.",
        style = MaterialTheme.typography.bodyLarge,
    )
    Spacer(Modifier.height(10.dp))
    Text("Creado el ${spokenMoment(card.at)}", style = MaterialTheme.typography.bodyMedium, color = LocalPalette.current.soft)
    val out = card.omitted.sentence()
    if (out != null) Notice(out, Modifier.padding(top = 14.dp), title = "No cupo todo")
}

@Composable
private fun LinkResult(link: Shared.Link, services: Services, onBack: () -> Unit) = Page(
    "Tu enlace está listo",
    onBack,
    footer = { PrimaryButton("Enviar enlace", { services.device.shareText(link.uri) }) },
) {
    QrView(link.qr, "Código QR con el enlace a tu ficha")
    Spacer(Modifier.height(16.dp))
    Text("Vence el ${spokenMoment(link.expiresAt)}.", style = MaterialTheme.typography.bodyLarge)
    Text(
        if (link.hasPasscode) "Quien lo abra necesita también el código de acceso." else "Lo puede abrir cualquiera que tenga el enlace.",
        style = MaterialTheme.typography.bodyMedium,
        color = LocalPalette.current.soft,
    )
}

private fun Omitted.sentence(): String? {
    val parts = listOfNotNull(
        plural(immunizations, "vacuna", "vacunas").takeIf { immunizations > 0 },
        plural(results, "examen", "exámenes").takeIf { results > 0 },
        plural(inactiveConditions, "problema pasado", "problemas pasados").takeIf { inactiveConditions > 0 },
    )
    return if (parts.isEmpty()) null else "Quedaron fuera los datos más antiguos: ${parts.joinToString(", ")}. Con un enlace va la ficha completa."
}

internal suspend fun Services.card(sent: PatientSummary): Shared.Card = withContext(Dispatchers.Default) {
    val at = now()
    val card = EmergencyCardBuilder.build(sent, store.deviceKey(), at)
    val qr = QrCode.encode(CardCode.segments(card.jws), QrLevel.LOW)
    store.logShare(ShareChannel.QR, ShareDetail("Código mostrado en pantalla", sent.recordCount - card.omitted.total))
    Shared.Card(qr, at, card.omitted)
}

private suspend fun Services.link(sent: PatientSummary, server: String, lifetime: Lifetime, passcode: String): Shared.Link =
    withContext(Dispatchers.Default) {
        val bundle = SummaryBundle.document(sent, store.newId(), isoNow(now()), store::newId)
        val link = LinkClient(http, server).share(bundle, lifetime.seconds, passcode.trim().ifEmpty { null }, "Ficha de salud")
        store.logShare(
            ShareChannel.LINK,
            ShareDetail("Enlace de ${lifetime.label}", sent.recordCount, link.manageUrl, link.manageToken),
            link.expiresAt,
        )
        val uri = link.link.toUri()
        Shared.Link(QrCode.encode(listOf(QrSegment.bytes(uri)), QrLevel.MEDIUM), uri, link.expiresAt, link.link.passcodeRequired)
    }
