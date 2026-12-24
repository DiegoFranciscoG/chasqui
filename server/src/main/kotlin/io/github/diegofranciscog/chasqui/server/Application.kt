package io.github.diegofranciscog.chasqui.server

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.plugins.PayloadTooLargeException
import io.ktor.server.plugins.bodylimit.RequestBodyLimit
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.defaultheaders.DefaultHeaders
import io.ktor.server.plugins.forwardedheaders.XForwardedHeaders
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.header
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlin.time.Duration.Companion.minutes

private val CREATE_LIMIT = RateLimitName("create")
private val OPEN_LIMIT = RateLimitName("open")
private const val CREATES_PER_MINUTE = 10
private const val OPENS_PER_MINUTE = 30
private const val JSON_OVERHEAD = 4_096L

fun Application.chasqui(service: LinkService, viewerOrigins: List<String>, trustProxy: Boolean = false, ready: () -> Boolean) {
    install(ContentNegotiation) {
        json(Json {
            explicitNulls = false
            ignoreUnknownKeys = true
        })
    }
    install(DefaultHeaders) {
        header("X-Content-Type-Options", "nosniff")
        header("Referrer-Policy", "no-referrer")
        header("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'")
        header(HttpHeaders.CacheControl, "no-store")
        header(HttpHeaders.StrictTransportSecurity, "max-age=31536000")
    }
    install(RequestBodyLimit) { bodyLimit { CreateLinkRequest.MAX_CIPHERTEXT + JSON_OVERHEAD } }
    // Detrás de un proxy la IP real viene en X-Forwarded-For; sin proxy cualquiera podría inventarla.
    if (trustProxy) install(XForwardedHeaders) { useLastProxy() }
    install(CORS) {
        viewerOrigins.map(::Url).forEach {
            val port = if (it.port == it.protocol.defaultPort) "" else ":${it.port}"
            allowHost(it.host + port, schemes = listOf(if (it.protocol == URLProtocol.HTTPS) "https" else "http"))
        }
        allowMethod(HttpMethod.Delete)
        allowHeader(HttpHeaders.ContentType)
        allowHeader(HttpHeaders.Authorization)
    }
    install(RateLimit) {
        listOf(CREATE_LIMIT to CREATES_PER_MINUTE, OPEN_LIMIT to OPENS_PER_MINUTE).forEach { (name, limit) ->
            register(name) {
                rateLimiter(limit = limit, refillPeriod = 1.minutes)
                requestKey { it.request.origin.remoteHost }
            }
        }
    }
    install(StatusPages) {
        exception<InvalidRequestException> { call, cause -> call.fail(HttpStatusCode.BadRequest, cause.message.orEmpty()) }
        exception<BadRequestException> { call, _ -> call.fail(HttpStatusCode.BadRequest, "La petición no tiene el formato esperado") }
        exception<ContentTransformationException> { call, _ ->
            call.fail(HttpStatusCode.UnsupportedMediaType, "Envía la petición como application/json")
        }
        exception<PayloadTooLargeException> { call, _ -> call.fail(HttpStatusCode.PayloadTooLarge, "El archivo es demasiado grande") }
        exception<Throwable> { call, cause ->
            // El identificador del enlace va en la ruta, así que la ruta no se escribe en el registro.
            call.application.log.error("Error interno en ${call.request.local.method.value}", cause)
            call.fail(HttpStatusCode.InternalServerError, "Error interno")
        }
        status(HttpStatusCode.NotFound) { call, status -> call.fail(status, "El enlace no existe, venció o fue anulado") }
        status(HttpStatusCode.TooManyRequests) { call, status -> call.fail(status, "Demasiadas peticiones; espera un minuto") }
    }
    routing {
        get("/health") {
            val up = withContext(Dispatchers.IO) { runCatching(ready).getOrDefault(false) }
            call.respondText(
                if (up) """{"status":"ok"}""" else """{"status":"sin base de datos"}""",
                ContentType.Application.Json,
                if (up) HttpStatusCode.OK else HttpStatusCode.ServiceUnavailable,
            )
        }
        rateLimit(CREATE_LIMIT) {
            post("/api/links") {
                val request = call.receive<CreateLinkRequest>()
                call.respond(HttpStatusCode.Created, withContext(Dispatchers.IO) { service.create(request) })
            }
        }
        rateLimit(OPEN_LIMIT) {
            post("/m/{id}") {
                val request = call.receive<ManifestRequest>()
                val id = call.parameters["id"].orEmpty()
                when (val result = withContext(Dispatchers.IO) { service.open(id, request) }) {
                    is Opening.Granted -> call.respond(result.manifest)
                    is Opening.WrongCode -> call.respond(HttpStatusCode.Unauthorized, WrongPasscode(result.remainingAttempts))
                    Opening.NotFound -> call.respond(HttpStatusCode.NotFound)
                }
            }
            route("/api/links") {
                get {
                    val token = call.bearer() ?: return@get call.fail(HttpStatusCode.Unauthorized, "Falta el código de control")
                    val status = withContext(Dispatchers.IO) { service.status(token) }
                    if (status == null) call.respond(HttpStatusCode.NotFound) else call.respond(status)
                }
                delete {
                    val token = call.bearer() ?: return@delete call.fail(HttpStatusCode.Unauthorized, "Falta el código de control")
                    val deleted = withContext(Dispatchers.IO) { service.revoke(token) }
                    call.respond(if (deleted) HttpStatusCode.NoContent else HttpStatusCode.NotFound)
                }
            }
        }
    }
}

private fun ApplicationCall.bearer(): String? =
    request.header(HttpHeaders.Authorization)?.takeIf { it.startsWith("Bearer ") }?.removePrefix("Bearer ")?.ifBlank { null }

private suspend fun ApplicationCall.fail(status: HttpStatusCode, message: String) = respond(status, ErrorBody(message))
