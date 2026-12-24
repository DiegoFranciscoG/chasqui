package io.github.diegofranciscog.chasqui.server

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.fhir.SummaryBundle
import io.github.diegofranciscog.chasqui.fhir.SummaryReader
import io.github.diegofranciscog.chasqui.link.HealthLink
import io.github.diegofranciscog.chasqui.link.SealedFile
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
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
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.TestInstance
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Recorre la API contra un PostgreSQL 18 real, con archivos cifrados por el mismo código que usa la app. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LinkApiTest {
    private val postgres = PostgreSQLContainer("postgres:18-alpine").apply { start() }
    private val source = HikariDataSource(
        HikariConfig().apply {
            jdbcUrl = postgres.jdbcUrl
            username = postgres.username
            password = postgres.password
        },
    ).also(::migrate)
    private val repository = LinkRepository(source)
    private val json = Json { ignoreUnknownKeys = true }

    @BeforeEach
    fun clean() {
        execute("TRUNCATE health_link CASCADE")
    }

    @AfterAll
    fun stop() {
        source.close()
        postgres.stop()
    }

    private fun execute(sql: String) = source.connection.use { it.createStatement().use { statement -> statement.execute(sql) } }

    private fun query(sql: String): String? = source.connection.use { connection ->
        connection.createStatement().use { statement ->
            statement.executeQuery(sql).use { if (it.next()) it.getString(1) else null }
        }
    }

    private fun server(test: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        application { chasqui(LinkService(repository, PUBLIC_URL), listOf("https://visor.example"), ready = repository::ping) }
        test()
    }

    private suspend fun HttpClient.send(path: String, body: String): HttpResponse = post(path) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    private suspend fun HttpClient.create(ciphertext: String, passcode: String? = null, lifetime: Long = 3600): CreatedLink {
        val request = CreateLinkRequest(ciphertext, SealedFile.FHIR_JSON, lifetime, passcode)
        val response = send("/api/links", Json.encodeToString(request))
        assertEquals(HttpStatusCode.Created, response.status, response.bodyAsText())
        return json.decodeFromString(response.bodyAsText())
    }

    private suspend fun HttpClient.open(link: CreatedLink, passcode: String? = null, max: Int? = null): HttpResponse =
        send(link.manifestUrl.removePrefix(PUBLIC_URL), Json.encodeToString(ManifestRequest("Dra. Ficticia, Centro de Salud", passcode, max)))

    private suspend fun sealed(key: ByteArray = HealthLink.newKey()) = SealedFile.seal(SummaryBundle.compact(DemoPatient), key)

    @Test
    fun aDoctorOpensTheSummaryAndThePatientSeesWhoDidIt() = server {
        val key = HealthLink.newKey()
        val created = client.create(sealed(key))
        val link = HealthLink.parse(HealthLink(created.manifestUrl, key, label = "Ficha de prueba").toUri())

        val response = client.open(created.copy(manifestUrl = link.url))
        assertEquals(HttpStatusCode.OK, response.status)
        val file = json.decodeFromString<Manifest>(response.bodyAsText()).files.single()
        assertEquals(SealedFile.FHIR_JSON, file.contentType)
        val summary = SummaryReader.read(SealedFile.open(file.embedded.orEmpty(), link.key)).summary
        assertEquals(DemoPatient.person, summary.person)

        val status = client.get("/api/links") { bearerAuth(created.manageToken) }
        val access = json.decodeFromString<LinkStatus>(status.bodyAsText()).accesses.single()
        assertEquals("Dra. Ficticia, Centro de Salud", access.recipient)
        assertTrue(access.granted)
    }

    @Test
    fun theDatabaseNeverHoldsWhatOpensALink() = server {
        val created = client.create(sealed(), passcode = "4821")
        val row = query("SELECT row_to_json(health_link)::text FROM health_link").orEmpty()
        val id = created.manifestUrl.substringAfterLast('/')
        assertEquals(43, id.length)
        listOf(id, created.manageToken, "4821", "Rosa", "Penicilina").forEach { assertFalse(it in row, it) }
    }

    @Test
    fun wrongCodesRunOutEvenInParallel() = server {
        val created = client.create(sealed(), passcode = "4821")
        val first = client.open(created, "0000")
        assertEquals(HttpStatusCode.Unauthorized, first.status)
        assertEquals(9, json.decodeFromString<WrongPasscode>(first.bodyAsText()).remainingAttempts)
        assertEquals(HttpStatusCode.Unauthorized, client.open(created).status, "sin código también gasta un intento")
        assertEquals(HttpStatusCode.OK, client.open(created, "4821").status)

        val statuses = coroutineScope { List(12) { async { client.open(created, "0000").status } }.awaitAll() }
        assertEquals(8, statuses.count { it == HttpStatusCode.Unauthorized })
        assertEquals(4, statuses.count { it == HttpStatusCode.NotFound })
        assertEquals(HttpStatusCode.NotFound, client.open(created, "4821").status, "agotados los intentos no abre ni con el código")
        assertEquals("0", query("SELECT remaining_attempts FROM health_link"))
    }

    @Test
    fun aRevokedLinkDisappearsWithItsLog() = server {
        val created = client.create(sealed())
        client.open(created)
        assertEquals(HttpStatusCode.NotFound, client.delete("/api/links") { bearerAuth("otro") }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.delete("/api/links").status)
        assertEquals(HttpStatusCode.NoContent, client.delete("/api/links") { bearerAuth(created.manageToken) }.status)
        assertEquals(HttpStatusCode.NotFound, client.open(created).status)
        assertNull(query("SELECT id FROM link_access"))
    }

    @Test
    fun expiredLinksDoNotOpenAndGetPurged() = server {
        val created = client.create(sealed())
        execute("UPDATE health_link SET created_at = now() - interval '2 hours', expires_at = now() - interval '1 second'")
        assertEquals(HttpStatusCode.NotFound, client.open(created).status)
        assertEquals(1, repository.deleteExpired())
    }

    @Test
    fun rejectsWhatIsNotEncryptedOrIsOutOfRange() = server {
        val good = sealed()
        val bad = listOf(
            CreateLinkRequest("""{"resourceType":"Bundle"}""", SealedFile.FHIR_JSON),
            CreateLinkRequest(good, "text/html"),
            CreateLinkRequest(good, SealedFile.FHIR_JSON, expiresInSeconds = 1),
            CreateLinkRequest(good, SealedFile.FHIR_JSON, expiresInSeconds = 400L * 24 * 3600),
            CreateLinkRequest(good, SealedFile.FHIR_JSON, passcode = "1"),
        )
        bad.forEach { assertEquals(HttpStatusCode.BadRequest, client.send("/api/links", Json.encodeToString(it)).status, it.contentType) }
        assertEquals(HttpStatusCode.BadRequest, client.send("/api/links", "{").status)
        assertEquals(HttpStatusCode.PayloadTooLarge, client.send("/api/links", "x".repeat(1_100_000)).status)

        val created = client.create(good)
        val path = created.manifestUrl.removePrefix(PUBLIC_URL)
        assertEquals(HttpStatusCode.BadRequest, client.send(path, """{"recipient":"  "}""").status)
        assertEquals(HttpStatusCode.BadRequest, client.open(created, max = 10).status)
        assertEquals(HttpStatusCode.NotFound, client.send("/m/no-existe", """{"recipient":"x"}""").status)
    }

    @Test
    fun limitsHowOftenLinksAreCreated() = server {
        val body = Json.encodeToString(CreateLinkRequest(sealed(), SealedFile.FHIR_JSON))
        val statuses = List(12) { client.send("/api/links", body).status }
        assertEquals(10, statuses.count { it == HttpStatusCode.Created })
        assertEquals(HttpStatusCode.TooManyRequests, statuses.last())
    }

    @Test
    fun onlyTheViewerMayCallFromABrowser() = server {
        val created = client.create(sealed())
        val path = created.manifestUrl.removePrefix(PUBLIC_URL)
        suspend fun from(origin: String) = client.post(path) {
            header(HttpHeaders.Origin, origin)
            contentType(ContentType.Application.Json)
            setBody("""{"recipient":"Web"}""")
        }
        assertEquals("https://visor.example", from("https://visor.example").headers[HttpHeaders.AccessControlAllowOrigin])
        assertEquals(HttpStatusCode.Forbidden, from("https://otro.example").status)
    }

    @Test
    fun answersHealthChecksWithSecurityHeaders() = server {
        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("nosniff", response.headers["X-Content-Type-Options"])
        assertEquals("no-store", response.headers[HttpHeaders.CacheControl])
    }

    private companion object {
        const val PUBLIC_URL = "https://enlaces.example"
    }
}
