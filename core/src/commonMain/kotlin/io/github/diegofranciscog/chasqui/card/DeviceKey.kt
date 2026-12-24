package io.github.diegofranciscog.chasqui.card

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.algorithms.EC
import dev.whyoleg.cryptography.algorithms.ECDSA
import dev.whyoleg.cryptography.algorithms.SHA256
import io.github.diegofranciscog.chasqui.codec.fromBase64Url
import io.github.diegofranciscog.chasqui.codec.toBase64Url
import kotlinx.serialization.Serializable

/** Clave pública P-256 en formato JWK (RFC 7517), solo con los campos que exige SMART Health Cards. */
@Serializable
data class PublicJwk(
    val kty: String,
    val crv: String,
    val x: String,
    val y: String,
    val use: String = "sig",
    val alg: String = "ES256",
    val kid: String? = null,
) {
    /** Huella RFC 7638: SHA-256 del JWK con sus campos obligatorios en orden alfabético. */
    suspend fun thumbprint(): String {
        val canonical = """{"crv":"$crv","kty":"$kty","x":"$x","y":"$y"}"""
        return CryptographyProvider.Default.get(SHA256).hasher().hash(canonical.encodeToByteArray()).toBase64Url()
    }

    internal suspend fun verify(signed: ByteArray, signature: ByteArray): Boolean {
        if (kty != "EC" || crv != "P-256") return false
        val point = byteArrayOf(UNCOMPRESSED) + x.fromBase64Url() + y.fromBase64Url()
        if (point.size != POINT_BYTES || signature.size != SIGNATURE_BYTES) return false
        return CryptographyProvider.Default.get(ECDSA).publicKeyDecoder(EC.Curve.P256)
            .decodeFromByteArray(EC.PublicKey.Format.RAW, point)
            .signatureVerifier(SHA256, ECDSA.SignatureFormat.RAW)
            .tryVerifySignature(signed, signature)
    }

    internal companion object {
        const val UNCOMPRESSED: Byte = 4
        const val COORDINATE_BYTES = 32
        const val POINT_BYTES = 1 + 2 * COORDINATE_BYTES
        const val SIGNATURE_BYTES = 64
    }
}

/** Par de claves del teléfono. La privada solo sale de aquí cifrada, a través de [exportPrivate]. */
class DeviceKey private constructor(
    private val private: ECDSA.PrivateKey,
    private val public: ECDSA.PublicKey,
    val publicJwk: PublicJwk,
) {
    internal suspend fun sign(data: ByteArray): ByteArray =
        private.signatureGenerator(SHA256, ECDSA.SignatureFormat.RAW).generateSignature(data)

    /** PKCS#8 en DER. Quien llama debe cifrarla antes de guardarla. */
    suspend fun exportPrivate(): ByteArray = private.encodeToByteArray(EC.PrivateKey.Format.DER)

    suspend fun exportPublic(): ByteArray = public.encodeToByteArray(EC.PublicKey.Format.RAW)

    companion object {
        suspend fun generate(): DeviceKey {
            val pair = CryptographyProvider.Default.get(ECDSA).keyPairGenerator(EC.Curve.P256).generateKey()
            return of(pair.privateKey, pair.publicKey)
        }

        suspend fun import(privateDer: ByteArray, publicRaw: ByteArray): DeviceKey {
            val ecdsa = CryptographyProvider.Default.get(ECDSA)
            return of(
                ecdsa.privateKeyDecoder(EC.Curve.P256).decodeFromByteArray(EC.PrivateKey.Format.DER, privateDer),
                ecdsa.publicKeyDecoder(EC.Curve.P256).decodeFromByteArray(EC.PublicKey.Format.RAW, publicRaw),
            )
        }

        private suspend fun of(private: ECDSA.PrivateKey, public: ECDSA.PublicKey): DeviceKey {
            val raw = public.encodeToByteArray(EC.PublicKey.Format.RAW)
            val x = raw.copyOfRange(1, 1 + PublicJwk.COORDINATE_BYTES).toBase64Url()
            val y = raw.copyOfRange(1 + PublicJwk.COORDINATE_BYTES, PublicJwk.POINT_BYTES).toBase64Url()
            val jwk = PublicJwk(kty = "EC", crv = "P-256", x = x, y = y)
            return DeviceKey(private, public, jwk.copy(kid = jwk.thumbprint()))
        }
    }
}
