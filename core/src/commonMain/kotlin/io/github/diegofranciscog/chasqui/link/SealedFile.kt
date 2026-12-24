package io.github.diegofranciscog.chasqui.link

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.operations.IvAuthenticatedCipher
import dev.whyoleg.cryptography.random.CryptographyRandom
import io.github.diegofranciscog.chasqui.codec.InflateException
import io.github.diegofranciscog.chasqui.codec.deflateRaw
import io.github.diegofranciscog.chasqui.codec.fromBase64Url
import io.github.diegofranciscog.chasqui.codec.inflateRaw
import io.github.diegofranciscog.chasqui.codec.toBase64Url
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

/** Cifra y abre archivos como JWE compacto (`dir` + `A256GCM` + `DEF`), lo que pide SMART Health Links. */
@OptIn(DelicateCryptographyApi::class)
object SealedFile {
    const val FHIR_JSON = "application/fhir+json;fhirVersion=4.0.1"
    private const val IV_BYTES = 12
    private const val TAG_BYTES = 16

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun seal(content: String, key: ByteArray, contentType: String = FHIR_JSON): String {
        val header = json.encodeToString(Header.serializer(), Header("dir", "A256GCM", "DEF", contentType))
            .encodeToByteArray().toBase64Url()
        val iv = CryptographyRandom.nextBytes(IV_BYTES)
        val sealed = cipher(key).encryptWithIv(iv, deflateRaw(content.encodeToByteArray()), header.encodeToByteArray())
        val text = sealed.copyOfRange(0, sealed.size - TAG_BYTES).toBase64Url()
        val tag = sealed.copyOfRange(sealed.size - TAG_BYTES, sealed.size).toBase64Url()
        return "$header..${iv.toBase64Url()}.$text.$tag"
    }

    /** Lanza [HealthLinkException] si la clave no corresponde o si alguien cambió un solo bit. */
    suspend fun open(jwe: String, key: ByteArray): String {
        val parts = jwe.trim().split('.')
        if (parts.size != 5 || parts[1].isNotEmpty()) throw HealthLinkException("El archivo cifrado está dañado")
        return try {
            val header = json.decodeFromString(Header.serializer(), parts[0].fromBase64Url().decodeToString())
            if (header.alg != "dir" || header.enc != "A256GCM") throw HealthLinkException("Cifrado no admitido")
            val sealed = parts[3].fromBase64Url() + parts[4].fromBase64Url()
            val iv = parts[2].fromBase64Url()
            if (iv.size != IV_BYTES) throw HealthLinkException("El archivo cifrado está dañado")
            val plain = cipher(key).decryptWithIv(iv, sealed, parts[0].encodeToByteArray())
            (if (header.zip == "DEF") inflateRaw(plain) else plain).decodeToString()
        } catch (e: HealthLinkException) {
            throw e
        } catch (e: SerializationException) {
            throw HealthLinkException("El archivo cifrado está dañado", e)
        } catch (e: InflateException) {
            throw HealthLinkException("El archivo cifrado está dañado", e)
        } catch (e: Throwable) {
            // Si la etiqueta no coincide cada plataforma lanza su propio error, y el de los navegadores
            // (OperationError) no hereda de Exception.
            if (e is CancellationException) throw e
            throw HealthLinkException("La clave no abre este archivo o el archivo fue alterado", e)
        }
    }

    private suspend fun cipher(key: ByteArray): IvAuthenticatedCipher = CryptographyProvider.Default.get(AES.GCM)
        .keyDecoder().decodeFromByteArray(AES.Key.Format.RAW, key).cipher()

    @Serializable
    private data class Header(val alg: String, val enc: String, val zip: String? = null, val cty: String? = null)
}
