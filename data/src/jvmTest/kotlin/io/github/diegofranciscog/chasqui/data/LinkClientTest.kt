package io.github.diegofranciscog.chasqui.data

import io.github.diegofranciscog.chasqui.link.SealedFile
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.content.TextContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class LinkClientTest {
    private val seen = mutableListOf<HttpRequestData>()

    private fun client(answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        HttpClient(MockEngine { request -> seen += request; answer(request) })

    @Test
    fun readingKeyStaysOnThePhone() = runTest {
        val http = client {
            respond(
                """{"manifestUrl":"https://enlaces.example/m/abc","manageUrl":"https://enlaces.example/api/links",
                    "manageToken":"t0","expiresAt":"2027-01-01T00:00:00Z"}""",
                HttpStatusCode.Created,
            )
        }
        val shared = LinkClient(http, "https://enlaces.example/").share("""{"a":1}""", 3600, " ", "Ficha")

        val sent = (seen.single().body as TextContent).text
        assertFalse(Base64.UrlSafe.encode(shared.link.key).trimEnd('=') in sent)
        val body = Json.parseToJsonElement(sent).jsonObject
        assertNull(body["passcode"])
        assertEquals("""{"a":1}""", SealedFile.open(body.getValue("ciphertext").jsonPrimitive.content, shared.link.key))
        assertEquals(1_798_761_600, shared.link.expiresAt)
        assertFalse(shared.link.passcodeRequired)
    }

    @Test
    fun missingLinkIsNotAnError() = runTest {
        val http = client { respond("""{"error":"no"}""", HttpStatusCode.NotFound) }
        assertNull(LinkClient.activity(http, "https://enlaces.example/api/links", "t0"))
        LinkClient.revoke(http, "https://enlaces.example/api/links", "t0")
        assertEquals(listOf("Bearer t0", "Bearer t0"), seen.map { it.headers[HttpHeaders.Authorization] })
    }

    @Test
    fun failuresArriveAsReadableMessages() = runTest {
        val busy = client { respond("""{"error":"Demasiadas peticiones; espera un minuto"}""", HttpStatusCode.TooManyRequests) }
        val offline = client { throw IOException("sin red") }
        val other = client { respond("<html>", HttpStatusCode.OK) }
        suspend fun failure(http: HttpClient) = assertFailsWith<LinkClientException> {
            LinkClient(http, "https://enlaces.example").share("{}", 3600, null, null)
        }.message
        assertEquals("Demasiadas peticiones; espera un minuto", failure(busy))
        assertEquals("No hay conexión con el servidor de enlaces", failure(offline))
        assertEquals("La respuesta no viene de un servidor de enlaces de chasqui", failure(other))
    }

    @Test
    fun rejectsInsecureServers() {
        assertFailsWith<IllegalArgumentException> { LinkClient(client { error("no") }, "http://enlaces.example") }
        assertFailsWith<IllegalArgumentException> { LinkClient(client { error("no") }, "https://") }
    }
}
