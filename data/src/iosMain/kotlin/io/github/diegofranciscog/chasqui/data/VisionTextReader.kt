@file:OptIn(ExperimentalForeignApi::class)

package io.github.diegofranciscog.chasqui.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNRecognizeTextRequest
import platform.Vision.VNRecognizedText
import platform.Vision.VNRecognizedTextObservation
import platform.Vision.VNRequestTextRecognitionLevelAccurate

/** Lee la foto con Vision, el lector que trae iOS. */
class VisionTextReader : TextReader {
    override suspend fun read(image: ByteArray): String = withContext(Dispatchers.IO) {
        val request = VNRecognizeTextRequest().apply {
            recognitionLevel = VNRequestTextRecognitionLevelAccurate
            recognitionLanguages = listOf("es-ES")
            // El corrector cambia nombres de medicinas por palabras comunes.
            usesLanguageCorrection = false
        }
        val done = VNImageRequestHandler(image.toNSData(), emptyMap<Any?, Any>()).performRequests(listOf(request), null)
        if (!done) throw TextReaderException("No se pudo leer la foto")
        val seen = request.results.orEmpty().filterIsInstance<VNRecognizedTextObservation>().mapNotNull { found ->
            val text = (found.topCandidates(1u).firstOrNull() as? VNRecognizedText)?.string ?: return@mapNotNull null
            // Vision mide desde la esquina inferior izquierda.
            found.boundingBox.useContents { SeenText(text, origin.x, 1 - origin.y - size.height / 2, size.height) }
        }
        inReadingOrder(seen)
    }
}
