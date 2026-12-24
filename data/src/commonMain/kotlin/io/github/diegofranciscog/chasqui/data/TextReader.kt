package io.github.diegofranciscog.chasqui.data

/** Lector óptico del sistema (ML Kit en Android, Vision en iOS). Los dos trabajan sin enviar la foto a internet. */
fun interface TextReader {
    /** Texto de la foto, una línea por renglón y en orden de lectura. */
    suspend fun read(image: ByteArray): String
}

class TextReaderException(message: String) : Exception(message)
