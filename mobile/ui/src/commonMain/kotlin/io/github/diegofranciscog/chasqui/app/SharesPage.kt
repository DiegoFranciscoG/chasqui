package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.diegofranciscog.chasqui.data.LinkActivity
import io.github.diegofranciscog.chasqui.data.LinkClient
import io.github.diegofranciscog.chasqui.data.LinkClientException
import io.github.diegofranciscog.chasqui.data.ShareChannel
import io.github.diegofranciscog.chasqui.data.ShareEvent
import kotlinx.coroutines.launch
import kotlin.time.Instant

@Composable
fun SharesPage(services: Services, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var shares by remember { mutableStateOf<List<ShareEvent>?>(null) }
    val notes = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(Unit) { shares = services.store.shares() }

    fun onServer(event: ShareEvent, action: suspend (url: String, token: String) -> String) {
        val url = event.detail.manageUrl ?: return
        val token = event.detail.manageToken ?: return
        scope.launch {
            notes[event.id] = try {
                action(url, token)
            } catch (e: LinkClientException) {
                e.message.orEmpty()
            }
            shares = services.store.shares()
        }
    }

    Page("Lo que compartiste", onBack) {
        val palette = LocalPalette.current
        val known = shares ?: return@Page
        if (known.isEmpty()) {
            Text("Todavía no compartes tu ficha con nadie.", style = MaterialTheme.typography.bodyLarge)
        }
        for (event in known) {
            Text(event.detail.note, style = MaterialTheme.typography.titleMedium)
            Text(
                "${spokenMoment(event.createdAt)}. ${plural(event.detail.recordsSent, "dato", "datos")}. ${event.status(services.now())}",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.soft,
            )
            if (event.channel == ShareChannel.LINK && event.isOpen(services.now())) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    TextAction("Ver quién lo abrió", {
                        onServer(event) { url, token -> LinkClient.activity(services.http, url, token).sentence() }
                    })
                    TextAction("Anular", {
                        onServer(event) { url, token ->
                            LinkClient.revoke(services.http, url, token)
                            services.store.markRevoked(event.id)
                            "Anulado. El archivo cifrado ya no está en el servidor."
                        }
                    }, color = palette.alert)
                }
            }
            notes[event.id]?.let { Notice(it, Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            Rule()
            Spacer(Modifier.height(14.dp))
        }
    }
}

private fun ShareEvent.isOpen(now: Long) = revokedAt == null && (expiresAt ?: 0) > now

private fun ShareEvent.status(now: Long): String = when {
    channel == ShareChannel.QR -> "No se puede anular"
    revokedAt != null -> "Anulado"
    isOpen(now) -> "Vence el ${spokenMoment(checkNotNull(expiresAt))}"
    else -> "Ya venció"
}

private fun LinkActivity?.sentence(): String {
    if (this == null) return "El enlace ya no existe en el servidor."
    if (accesses.isEmpty()) return "Nadie lo ha abierto."
    return accesses.joinToString("\n") {
        val moment = spokenMoment(Instant.parse(it.accessedAt).epochSeconds)
        if (it.granted) "${it.recipient} lo abrió el $moment" else "${it.recipient} puso un código equivocado el $moment"
    }
}

internal fun isoNow(epochSeconds: Long): String = Instant.fromEpochSeconds(epochSeconds).toString()
