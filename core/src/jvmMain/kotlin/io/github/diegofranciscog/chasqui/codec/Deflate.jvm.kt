package io.github.diegofranciscog.chasqui.codec

import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

private const val CHUNK = 8 * 1024

internal actual suspend fun deflateRaw(data: ByteArray): ByteArray {
    val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
    try {
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream(data.size / 2 + 64)
        val buffer = ByteArray(CHUNK)
        while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
        return out.toByteArray()
    } finally {
        deflater.end()
    }
}

internal actual suspend fun inflateRaw(data: ByteArray, maxBytes: Int): ByteArray {
    val inflater = Inflater(true)
    try {
        inflater.setInput(data)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(CHUNK)
        while (!inflater.finished()) {
            val read = inflater.inflate(buffer)
            if (read == 0 && !inflater.finished() && (inflater.needsInput() || inflater.needsDictionary())) {
                throw InflateException("Datos comprimidos incompletos")
            }
            out.write(buffer, 0, read)
            if (out.size() > maxBytes) throw InflateException("El contenido supera el tamaño permitido")
        }
        return out.toByteArray()
    } catch (e: DataFormatException) {
        throw InflateException("Datos comprimidos dañados", e)
    } finally {
        inflater.end()
    }
}
