package io.github.diegofranciscog.chasqui.codec

/** Un QR o un archivo pequeño podría inflarse hasta llenar la memoria; ningún resumen real se acerca a 2 MB. */
internal const val MAX_INFLATED_BYTES: Int = 2 * 1024 * 1024

internal class InflateException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** DEFLATE sin cabecera (RFC 1951), el que exigen SMART Health Cards y JWE con `zip: DEF`. */
internal expect suspend fun deflateRaw(data: ByteArray): ByteArray

/** Lanza [InflateException] si los datos están dañados o superan [maxBytes]. */
internal expect suspend fun inflateRaw(data: ByteArray, maxBytes: Int = MAX_INFLATED_BYTES): ByteArray
