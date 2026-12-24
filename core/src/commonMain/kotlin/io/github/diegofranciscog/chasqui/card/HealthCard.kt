package io.github.diegofranciscog.chasqui.card

import io.github.diegofranciscog.chasqui.codec.InflateException
import io.github.diegofranciscog.chasqui.codec.deflateRaw
import io.github.diegofranciscog.chasqui.codec.fromBase64Url
import io.github.diegofranciscog.chasqui.codec.inflateRaw
import io.github.diegofranciscog.chasqui.codec.toBase64Url
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonUnquotedLiteral

class HealthCardException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Qué se puede afirmar de quien firmó la tarjeta. Ninguno de estos estados certifica que los datos sean ciertos. */
enum class Origin {
    /** Firmada por el teléfono del paciente. Prueba que nadie la cambió después, no que un médico la revisara. */
    PATIENT,

    /** Firmada por una institución cuya clave está en la lista de confianza de quien lee. */
    TRUSTED_ISSUER,

    /** Trae firma, pero sin internet no hay con qué comprobarla. */
    UNVERIFIED,
}

data class OpenedCard(val bundleJson: String, val issuer: String, val issuedAt: Long, val origin: Origin)

/**
 * Tarjeta en formato SMART Health Card: un JWS ES256 con el resumen FHIR comprimido.
 *
 * El estándar supone que emite una institución con sus claves publicadas en internet. Aquí emite el paciente, así
 * que la clave pública viaja en la cabecera `jwk` (RFC 7515, 4.1.3) y la tarjeta se puede comprobar sin conexión.
 */
object HealthCard {
    const val SELF_ISSUER = "https://diegofranciscog.github.io/chasqui/paciente"
    private const val CARD_TYPE = "https://smarthealth.cards#health-card"
    private const val FHIR_VERSION = "4.0.1"
    private const val CLOCK_SKEW_SECONDS = 300L

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    suspend fun issue(bundleJson: String, key: DeviceKey, nowSeconds: Long): String {
        val public = key.publicJwk
        val header = Header(
            alg = "ES256",
            zip = "DEF",
            kid = checkNotNull(public.kid),
            jwk = HeaderKey(public.kty, public.crv, public.x, public.y),
        )
        val payload = Payload(
            iss = SELF_ISSUER,
            nbf = nowSeconds,
            vc = Credential(
                type = listOf(CARD_TYPE),
                credentialSubject = Subject(FHIR_VERSION, verbatim(bundleJson)),
            ),
        )
        val signed = json.encodeToString(Header.serializer(), header).encodeToByteArray().toBase64Url() + "." +
            deflateRaw(json.encodeToString(Payload.serializer(), payload).encodeToByteArray()).toBase64Url()
        return signed + "." + key.sign(signed.encodeToByteArray()).toBase64Url()
    }

    /** Abre la tarjeta y comprueba la firma. Si la firma no coincide no devuelve nada: los datos no son confiables. */
    suspend fun open(jws: String, nowSeconds: Long, trusted: Map<String, List<PublicJwk>> = emptyMap()): OpenedCard {
        val parts = jws.split('.')
        if (parts.size != 3) throw HealthCardException("El código no contiene una tarjeta de salud")
        val (headerPart, payloadPart, signaturePart) = parts
        val (header, payload) = try {
            val header = json.decodeFromString(Header.serializer(), headerPart.fromBase64Url().decodeToString())
            if (header.alg != "ES256") throw HealthCardException("Firma no admitida: ${header.alg}")
            val body = payloadPart.fromBase64Url()
            val plain = if (header.zip == "DEF") inflateRaw(body) else body
            header to json.decodeFromString(Payload.serializer(), plain.decodeToString())
        } catch (e: SerializationException) {
            throw HealthCardException("La tarjeta de salud está dañada", e)
        } catch (e: IllegalArgumentException) {
            throw HealthCardException("La tarjeta de salud está dañada", e)
        } catch (e: InflateException) {
            throw HealthCardException("La tarjeta de salud está dañada", e)
        }
        if (CARD_TYPE !in payload.vc.type) throw HealthCardException("El código no es una tarjeta de salud")

        val signed = "$headerPart.$payloadPart".encodeToByteArray()
        val origin = origin(header, payload, signed, signaturePart, trusted)
        if (payload.nbf > nowSeconds + CLOCK_SKEW_SECONDS) {
            throw HealthCardException("La tarjeta tiene fecha futura; revisa la hora de este equipo")
        }
        if (payload.exp != null && payload.exp < nowSeconds) throw HealthCardException("La tarjeta ya caducó")
        // toString() conserva los números como llegaron; volver a serializar convertiría 0.90 en 0.9.
        val bundle = payload.vc.credentialSubject.fhirBundle.toString()
        return OpenedCard(bundle, payload.iss, payload.nbf, origin)
    }

    /** Mete el resumen en la tarjeta tal como está escrito, sin reinterpretar sus números. */
    @OptIn(ExperimentalSerializationApi::class)
    private fun verbatim(bundleJson: String): JsonElement {
        require(json.parseToJsonElement(bundleJson) is JsonObject) { "El resumen no es un recurso FHIR" }
        return JsonUnquotedLiteral(bundleJson)
    }

    private suspend fun origin(
        header: Header,
        payload: Payload,
        signed: ByteArray,
        signaturePart: String,
        trusted: Map<String, List<PublicJwk>>,
    ): Origin {
        val signature = try {
            signaturePart.fromBase64Url()
        } catch (e: IllegalArgumentException) {
            throw HealthCardException("La firma está dañada", e)
        }
        val issuerKey = trusted[payload.iss]?.firstOrNull { it.kid == header.kid }
        // Una clave que viaja en la tarjeta solo vale para el emisor "paciente": si no, cualquiera
        // podría firmar con la suya diciendo ser un hospital.
        val ownKey = header.jwk?.takeIf { payload.iss == SELF_ISSUER }
            ?.let { PublicJwk(it.kty, it.crv, it.x, it.y) }
        val (key, origin) = when {
            issuerKey != null -> issuerKey to Origin.TRUSTED_ISSUER
            ownKey != null -> ownKey to Origin.PATIENT
            else -> return Origin.UNVERIFIED
        }
        val valid = try {
            key.thumbprint() == header.kid && key.verify(signed, signature)
        } catch (e: IllegalArgumentException) {
            throw HealthCardException("La clave de la tarjeta no es válida", e)
        }
        if (!valid) throw HealthCardException("La firma no coincide: el código fue alterado o se leyó mal")
        return origin
    }

    @Serializable
    private data class Header(val zip: String? = null, val alg: String, val kid: String, val jwk: HeaderKey? = null)

    @Serializable
    private data class HeaderKey(val kty: String, val crv: String, val x: String, val y: String)

    @Serializable
    private data class Payload(
        val iss: String,
        val nbf: EpochSeconds,
        val exp: EpochSeconds? = null,
        val vc: Credential,
    )

    @Serializable
    private data class Credential(val type: List<String>, val credentialSubject: Subject)

    @Serializable
    private data class Subject(val fhirVersion: String, val fhirBundle: JsonElement)
}
