package io.github.diegofranciscog.chasqui.link

import dev.whyoleg.cryptography.random.CryptographyRandom
import io.github.diegofranciscog.chasqui.codec.fromBase64Url
import io.github.diegofranciscog.chasqui.codec.toBase64Url
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class HealthLinkException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * SMART Health Link: el QR lleva la dirección del archivo cifrado y la clave para abrirlo.
 * El servidor guarda solo el archivo cifrado y nunca ve esta clave.
 */
data class HealthLink(
    val url: String,
    val key: ByteArray,
    val expiresAt: Long? = null,
    val passcodeRequired: Boolean = false,
    val label: String? = null,
) {
    init {
        require(url.length <= MAX_URL) { "La dirección supera $MAX_URL caracteres" }
        require(key.size == KEY_BYTES) { "La clave debe tener $KEY_BYTES bytes" }
        require(label == null || label.length <= MAX_LABEL) { "La etiqueta supera $MAX_LABEL caracteres" }
    }

    fun toUri(): String = PREFIX + json.encodeToString(
        Payload.serializer(),
        Payload(url, key.toBase64Url(), expiresAt, "P".takeIf { passcodeRequired }, label),
    ).encodeToByteArray().toBase64Url()

    override fun equals(other: Any?): Boolean = other is HealthLink && other.toUri() == toUri()

    override fun hashCode(): Int = toUri().hashCode()

    /** Sin la clave ni la dirección, para que un registro de errores no entregue la ficha. */
    override fun toString(): String = "HealthLink(expiresAt=$expiresAt, passcodeRequired=$passcodeRequired)"

    @Serializable
    private data class Payload(
        val url: String,
        val key: String,
        val exp: Long? = null,
        val flag: String? = null,
        val label: String? = null,
        val v: Int? = null,
    )

    companion object {
        const val PREFIX = "shlink:/"
        const val KEY_BYTES = 32
        const val MAX_URL = 128
        const val MAX_LABEL = 80
        private const val SUPPORTED_VERSION = 1
        private const val DIRECT_FILE = 'U'

        private val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

        fun newKey(): ByteArray = CryptographyRandom.nextBytes(KEY_BYTES)

        /** Acepta `shlink:/…` solo o detrás de la dirección de un visor terminada en `#`. */
        fun parse(text: String): HealthLink {
            val body = text.trim().substringAfter(PREFIX, "")
            if (body.isEmpty()) throw HealthLinkException("El código no es un enlace de salud")
            val payload = try {
                json.decodeFromString(Payload.serializer(), body.fromBase64Url().decodeToString())
            } catch (e: SerializationException) {
                throw HealthLinkException("El enlace de salud está dañado", e)
            } catch (e: IllegalArgumentException) {
                throw HealthLinkException("El enlace de salud está dañado", e)
            }
            if ((payload.v ?: 1) > SUPPORTED_VERSION) throw HealthLinkException("El enlace usa una versión más nueva")
            if (!payload.url.isSafeUrl()) throw HealthLinkException("El enlace no usa una conexión segura")
            val flags = payload.flag.orEmpty()
            if (DIRECT_FILE in flags) throw HealthLinkException("Este tipo de enlace directo todavía no se admite")
            return try {
                HealthLink(payload.url, payload.key.fromBase64Url(), payload.exp, 'P' in flags, payload.label)
            } catch (e: IllegalArgumentException) {
                throw HealthLinkException("El enlace de salud está dañado", e)
            }
        }

        /** HTTPS siempre; HTTP solo hacia esta misma máquina, para probar en local. */
        private fun String.isSafeUrl(): Boolean =
            startsWith("https://") || startsWith("http://localhost:") || startsWith("http://127.0.0.1:")
    }
}
