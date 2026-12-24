package io.github.diegofranciscog.chasqui.server

import kotlinx.serialization.Serializable

class InvalidRequestException(message: String) : Exception(message)

@Serializable
data class CreateLinkRequest(
    val ciphertext: String,
    val contentType: String,
    val expiresInSeconds: Long = DEFAULT_LIFETIME,
    val passcode: String? = null,
) {
    fun validate() {
        if (ciphertext.length > MAX_CIPHERTEXT) throw InvalidRequestException("El archivo supera el tamaño permitido")
        if (!JWE.matches(ciphertext)) throw InvalidRequestException("El archivo debe llegar cifrado como JWE compacto")
        if (contentType !in CONTENT_TYPES) throw InvalidRequestException("Tipo de contenido no admitido")
        if (expiresInSeconds !in MIN_LIFETIME..MAX_LIFETIME) {
            throw InvalidRequestException("La vigencia debe estar entre 5 minutos y 30 días")
        }
        if (passcode != null && passcode.length !in PASSCODE_LENGTH) {
            throw InvalidRequestException("El código debe tener entre 4 y 64 caracteres")
        }
    }

    companion object {
        const val DEFAULT_LIFETIME = 24 * 60 * 60L
        private const val MIN_LIFETIME = 5 * 60L
        private const val MAX_LIFETIME = 30 * DEFAULT_LIFETIME
        const val MAX_CIPHERTEXT = 1_000_000
        private val PASSCODE_LENGTH = 4..64

        /** Cinco partes con la segunda vacía, que es la forma de un JWE con cifrado directo. */
        private val JWE = Regex("""[A-Za-z0-9_-]{10,500}\.\.[A-Za-z0-9_-]{16}\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]{22}""")
        private val CONTENT_TYPES = setOf(
            "application/fhir+json;fhirVersion=4.0.1", "application/fhir+json", "application/smart-health-card",
        )
    }
}

@Serializable
data class CreatedLink(val manifestUrl: String, val manageUrl: String, val manageToken: String, val expiresAt: String)

@Serializable
data class ManifestRequest(val recipient: String, val passcode: String? = null, val embeddedLengthMax: Int? = null)

@Serializable
data class Manifest(val status: String, val files: List<ManifestFile>)

@Serializable
data class ManifestFile(val contentType: String, val embedded: String? = null, val location: String? = null)

@Serializable
data class WrongPasscode(val remainingAttempts: Int)

@Serializable
data class AccessEntry(val recipient: String, val granted: Boolean, val accessedAt: String)

@Serializable
data class LinkStatus(val expiresAt: String, val remainingAttempts: Int, val accesses: List<AccessEntry>)

@Serializable
data class ErrorBody(val error: String)
