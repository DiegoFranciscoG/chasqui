package io.github.diegofranciscog.chasqui.server

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Identificadores al azar y resúmenes. Nada de lo que sirve para abrir un enlace se guarda tal cual. */
internal object Secrets {
    private const val TOKEN_BYTES = 32
    private const val SALT_BYTES = 16

    /** Recomendación vigente de OWASP para PBKDF2-HMAC-SHA256. */
    private const val PBKDF2_ROUNDS = 600_000
    private const val HASH_BITS = 256
    private val random = SecureRandom()
    private val encoder = Base64.getUrlEncoder().withoutPadding()

    /** 256 bits en 43 caracteres, el mínimo que pide SMART Health Links. */
    fun newToken(): String = encoder.encodeToString(bytes(TOKEN_BYTES))

    fun newSalt(): ByteArray = bytes(SALT_BYTES)

    fun sha256(text: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray())

    /** Los códigos son cortos, así que se resumen con una función lenta y sal propia. */
    fun passcodeHash(passcode: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passcode.toCharArray(), salt, PBKDF2_ROUNDS, HASH_BITS)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Compara en tiempo constante. */
    fun same(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)

    private fun bytes(size: Int) = ByteArray(size).also(random::nextBytes)
}
