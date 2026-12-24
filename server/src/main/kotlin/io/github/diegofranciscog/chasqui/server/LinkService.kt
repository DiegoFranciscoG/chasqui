package io.github.diegofranciscog.chasqui.server

import java.time.Clock
import java.time.temporal.ChronoUnit

sealed interface Opening {
    data class Granted(val manifest: Manifest) : Opening
    data class WrongCode(val remainingAttempts: Int) : Opening
    data object NotFound : Opening
}

/** Reglas de SMART Health Links: crear, abrir con o sin código, ver quién abrió y anular. */
class LinkService(
    private val repository: LinkRepository,
    private val publicUrl: String,
    private val clock: Clock = Clock.systemUTC(),
) {
    fun create(request: CreateLinkRequest): CreatedLink {
        request.validate()
        val id = Secrets.newToken()
        val manageToken = Secrets.newToken()
        val expiresAt = clock.instant().truncatedTo(ChronoUnit.SECONDS).plusSeconds(request.expiresInSeconds)
        val passcode = request.passcode?.let {
            val salt = Secrets.newSalt()
            SaltedHash(salt, Secrets.passcodeHash(it, salt))
        }
        repository.insert(
            NewLink(
                Secrets.sha256(id), Secrets.sha256(manageToken), request.contentType, request.ciphertext, passcode, expiresAt,
            ),
        )
        return CreatedLink("$publicUrl/m/$id", "$publicUrl/api/links", manageToken, expiresAt.toString())
    }

    fun open(id: String, request: ManifestRequest): Opening {
        val recipient = request.recipient.trim().filterNot { it.isISOControl() }.take(MAX_RECIPIENT)
        if (recipient.isEmpty()) throw InvalidRequestException("Falta decir quién abre el enlace")
        return repository.withLockedLink(Secrets.sha256(id)) { link, locked ->
            when {
                link == null || link.remainingAttempts == 0 -> Opening.NotFound
                !matches(link, request.passcode) -> {
                    locked.spendAttempt()
                    locked.log(recipient, granted = false)
                    Opening.WrongCode(link.remainingAttempts - 1)
                }
                else -> {
                    locked.log(recipient, granted = true)
                    Opening.Granted(manifest(link, request.embeddedLengthMax))
                }
            }
        }
    }

    fun status(manageToken: String): LinkStatus? = repository.status(Secrets.sha256(manageToken))

    fun revoke(manageToken: String): Boolean = repository.delete(Secrets.sha256(manageToken))

    private fun matches(link: StoredLink, passcode: String?): Boolean {
        val expected = link.passcode ?: return true
        return Secrets.same(expected.hash, Secrets.passcodeHash(passcode.orEmpty(), expected.salt))
    }

    /** Los archivos van siempre incrustados: son pequeños y así no hay una segunda dirección que proteger. */
    private fun manifest(link: StoredLink, embeddedLengthMax: Int?): Manifest {
        if (embeddedLengthMax != null && link.ciphertext.length > embeddedLengthMax) {
            throw InvalidRequestException("El archivo mide ${link.ciphertext.length} caracteres y supera embeddedLengthMax")
        }
        return Manifest("finalized", listOf(ManifestFile(link.contentType, embedded = link.ciphertext)))
    }

    private companion object {
        const val MAX_RECIPIENT = 120
    }
}
