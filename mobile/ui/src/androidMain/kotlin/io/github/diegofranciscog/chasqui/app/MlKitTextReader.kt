package io.github.diegofranciscog.chasqui.app

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import io.github.diegofranciscog.chasqui.data.SeenText
import io.github.diegofranciscog.chasqui.data.TextReader
import io.github.diegofranciscog.chasqui.data.TextReaderException
import io.github.diegofranciscog.chasqui.data.inReadingOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteBuffer

/** Lee la foto con ML Kit. El modelo va incluido en la app, así que funciona sin internet desde el primer uso. */
class MlKitTextReader : TextReader {
    override suspend fun read(image: ByteArray): String = withContext(Dispatchers.Default) {
        val bitmap = decodePhoto(image) ?: throw TextReaderException("No se pudo abrir la foto")
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val found = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            val seen = found.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                val box = line.boundingBox ?: return@mapNotNull null
                SeenText(
                    line.text,
                    x = box.left.toDouble() / bitmap.width,
                    middle = box.exactCenterY().toDouble() / bitmap.height,
                    height = box.height().toDouble() / bitmap.height,
                )
            }
            inReadingOrder(seen)
        } catch (e: MlKitException) {
            throw TextReaderException("No se pudo leer la foto")
        } finally {
            recognizer.close()
        }
    }
}

private const val LONGEST_SIDE = 3000

/** Abre la foto ya girada según la cámara y reducida, para no agotar la memoria de los teléfonos sencillos. */
internal fun decodePhoto(image: ByteArray): Bitmap? = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(image))) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val longest = maxOf(info.size.width, info.size.height)
        if (longest > LONGEST_SIDE) {
            decoder.setTargetSize(info.size.width * LONGEST_SIDE / longest, info.size.height * LONGEST_SIDE / longest)
        }
    }
} catch (_: IOException) {
    null
}
