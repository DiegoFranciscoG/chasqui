package io.github.diegofranciscog.chasqui.data

import io.github.diegofranciscog.chasqui.catalog.Catalog
import io.github.diegofranciscog.chasqui.catalog.CatalogFormatException
import io.github.diegofranciscog.chasqui.catalog.OfficialCatalog
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.coroutines.cancellation.CancellationException

/**
 * Mantiene al día la lista oficial. Se descarga completa y como mucho una vez al día, así que la petición es igual
 * para todos y no revela qué toma la persona. Sin señal se sigue con la última que llegó.
 */
class CatalogUpdater(
    private val store: SummaryStore,
    private val http: HttpClient,
    private val now: () -> Long,
    private val url: String = PUBLISHED,
) {
    private val state = MutableStateFlow<OfficialCatalog?>(null)

    /** Lista instalada, con sus fechas; null mientras solo está la que vino con la app. */
    val official: StateFlow<OfficialCatalog?> = state.asStateFlow()

    /** Instala la lista guardada y, si ya pasó un día, busca otra. */
    suspend fun start() {
        val saved = store.savedCatalog()
        val usable = saved != null && install(saved.content)
        if (!usable || now() - saved.fetchedAt >= DAY) refresh()
    }

    /** Devuelve false si no se pudo descargar o la respuesta no sirve. */
    suspend fun refresh(): Boolean {
        val text = try {
            http.get(url).takeIf { it.status.isSuccess() }?.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (text == null || !install(text)) return false
        store.saveCatalog(text)
        return true
    }

    private fun install(text: String): Boolean = try {
        val catalog = OfficialCatalog.parse(text)
        Catalog.install(catalog)
        state.value = catalog
        true
    } catch (_: CatalogFormatException) {
        false
    }

    companion object {
        const val PUBLISHED = "https://diegofranciscog.github.io/chasqui/catalogos/v1.json"
        private const val DAY = 24 * 3600L
    }
}
