package io.github.diegofranciscog.chasqui.app

import androidx.compose.ui.graphics.ImageBitmap
import io.github.diegofranciscog.chasqui.data.CatalogUpdater
import io.github.diegofranciscog.chasqui.data.SummaryStore
import io.github.diegofranciscog.chasqui.data.TextReader
import io.github.diegofranciscog.chasqui.rx.PrescriptionReader
import io.ktor.client.HttpClient

/** Foto elegida por la persona. Vive en memoria: la app no la guarda. */
interface PhotoSource {
    suspend fun take(): ByteArray?
    suspend fun choose(): ByteArray?
}

/** Lo que cada teléfono hace a su manera. */
interface Device {
    val photos: PhotoSource
    val textReader: TextReader

    /** Abre el menú del sistema para enviar un texto por la app que la persona elija. */
    fun shareText(text: String)

    /** Guarda un archivo donde la persona diga. Devuelve false si cancela. */
    suspend fun saveFile(name: String, content: String): Boolean

    fun decode(image: ByteArray): ImageBitmap?
}

class Services(
    val store: SummaryStore,
    val device: Device,
    val http: HttpClient,
    val prescriptionReader: suspend () -> PrescriptionReader,
    val now: () -> Long,
) {
    /** Lista oficial de medicinas y reportes de ARCSA. */
    val catalogs = CatalogUpdater(store, http, now)
}
