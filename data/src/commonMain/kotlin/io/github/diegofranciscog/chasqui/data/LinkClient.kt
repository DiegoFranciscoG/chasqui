package io.github.diegofranciscog.chasqui.data

import io.github.diegofranciscog.chasqui.link.HealthLink
import io.github.diegofranciscog.chasqui.link.SealedFile
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Instant

class LinkClientException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Enlace recién creado. [manageToken] es lo único que permite ver los accesos o anularlo: vive solo en este teléfono. */
data class SharedLink(val link: HealthLink, val manageUrl: String, val manageToken: String, val expiresAt: Long)

@Serializable
data class LinkAccess(val recipient: String, val granted: Boolean, val accessedAt: String)

@Serializable
data class LinkActivity(val expiresAt: String, val remainingAttempts: Int, val accesses: List<LinkAccess>)

/** Sube la ficha ya cifrada y administra los enlaces. La clave de lectura nunca sale en estas peticiones. */
class LinkClient(private val http: HttpClient, serverUrl: String) {
    private val server = serverUrl.trim().trimEnd('/').also {
        require(isSafeServer(it)) { "La dirección del servidor debe empezar con https://" }
    }

    suspend fun share(bundleJson: String, lifetimeSeconds: Long, passcode: String?, label: String?): SharedLink {
        val key = HealthLink.newKey()
        val body = NewLink(SealedFile.seal(bundleJson, key), SealedFile.FHIR_JSON, lifetimeSeconds, passcode?.ifBlank { null })
        val response = call {
            http.post("$server/api/links") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(NewLink.serializer(), body))
            }
        }
        val created = decode(Created.serializer(), response)
        val expiresAt = Instant.parse(created.expiresAt).epochSeconds
        return SharedLink(
            HealthLink(created.manifestUrl, key, expiresAt, body.passcode != null, label),
            created.manageUrl, created.manageToken, expiresAt,
        )
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

        /** HTTPS siempre; HTTP solo hacia esta misma máquina, para probar en local. */
        fun isSafeServer(url: String): Boolean =
            url.startsWith("https://") && url.length > "https://".length || url.startsWith("http://localhost:")

        /** Quién abrió el enlace. Devuelve null si ya venció o fue anulado. */
        suspend fun activity(http: HttpClient, manageUrl: String, manageToken: String): LinkActivity? {
            val response = call(allowMissing = true) { http.get(manageUrl) { bearer(manageToken) } }
            return if (response.status == HttpStatusCode.NotFound) null else decode(LinkActivity.serializer(), response)
        }

        /** Borra el archivo cifrado del servidor. Si ya no estaba, el resultado es el mismo: nadie más lo puede abrir. */
        suspend fun revoke(http: HttpClient, manageUrl: String, manageToken: String) {
            call(allowMissing = true) { http.delete(manageUrl) { bearer(manageToken) } }
        }

        private fun HttpRequestBuilder.bearer(token: String) = header(HttpHeaders.Authorization, "Bearer $token")

        private suspend fun call(allowMissing: Boolean = false, request: suspend () -> HttpResponse): HttpResponse {
            val response = try {
                request()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw LinkClientException("No hay conexión con el servidor de enlaces", e)
            }
            if (response.status.isSuccess() || allowMissing && response.status == HttpStatusCode.NotFound) return response
            val reason = runCatching { json.decodeFromString(Failure.serializer(), response.bodyAsText()).error }.getOrNull()
            throw LinkClientException(reason ?: "El servidor de enlaces respondió ${response.status.value}")
        }

        private suspend fun <T> decode(serializer: KSerializer<T>, response: HttpResponse): T = try {
            json.decodeFromString(serializer, response.bodyAsText())
        } catch (e: SerializationException) {
            throw LinkClientException("La respuesta no viene de un servidor de enlaces de chasqui", e)
        }
    }

    @Serializable
    private data class NewLink(
        val ciphertext: String,
        val contentType: String,
        val expiresInSeconds: Long,
        val passcode: String? = null,
    )

    @Serializable
    private data class Created(val manifestUrl: String, val manageUrl: String, val manageToken: String, val expiresAt: String)

    @Serializable
    private data class Failure(val error: String)
}
