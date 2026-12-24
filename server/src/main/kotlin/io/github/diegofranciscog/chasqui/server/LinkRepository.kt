package io.github.diegofranciscog.chasqui.server

import java.sql.Connection
import java.sql.Timestamp
import java.time.Instant
import javax.sql.DataSource

data class NewLink(
    val idHash: ByteArray,
    val manageHash: ByteArray,
    val contentType: String,
    val ciphertext: String,
    val passcode: SaltedHash?,
    val expiresAt: Instant,
)

data class SaltedHash(val salt: ByteArray, val hash: ByteArray)

data class StoredLink(
    val contentType: String,
    val ciphertext: String,
    val passcode: SaltedHash?,
    val remainingAttempts: Int,
    val expiresAt: Instant,
)

/** Acceso a PostgreSQL. Todas las consultas son parametrizadas. */
class LinkRepository(private val source: DataSource) {
    fun insert(link: NewLink) {
        source.connection.use { connection ->
            connection.prepareStatement(
                """INSERT INTO health_link
                   (id_hash, manage_hash, content_type, ciphertext, passcode_salt, passcode_hash, expires_at)
                   VALUES (?, ?, ?, ?, ?, ?, ?)""",
            ).use {
                it.setBytes(1, link.idHash)
                it.setBytes(2, link.manageHash)
                it.setString(3, link.contentType)
                it.setString(4, link.ciphertext)
                it.setBytes(5, link.passcode?.salt)
                it.setBytes(6, link.passcode?.hash)
                it.setTimestamp(7, Timestamp.from(link.expiresAt))
                it.executeUpdate()
            }
        }
    }

    /**
     * Ejecuta [decide] con la fila bloqueada, para que varios intentos en paralelo no se salten el límite.
     * [decide] recibe null si el enlace no existe o ya venció.
     */
    fun <T> withLockedLink(idHash: ByteArray, decide: (StoredLink?, LockedLink) -> T): T = transaction { connection ->
        val link = connection.prepareStatement(
            """SELECT content_type, ciphertext, passcode_salt, passcode_hash, remaining_attempts, expires_at
               FROM health_link WHERE id_hash = ? AND expires_at > now() FOR UPDATE""",
        ).use { statement ->
            statement.setBytes(1, idHash)
            statement.executeQuery().use { rows ->
                if (!rows.next()) return@use null
                val salt = rows.getBytes(3)
                StoredLink(
                    contentType = rows.getString(1),
                    ciphertext = rows.getString(2),
                    passcode = salt?.let { SaltedHash(it, rows.getBytes(4)) },
                    remainingAttempts = rows.getInt(5),
                    expiresAt = rows.getTimestamp(6).toInstant(),
                )
            }
        }
        decide(link, LockedLink(connection, idHash))
    }

    class LockedLink internal constructor(private val connection: Connection, private val idHash: ByteArray) {
        fun spendAttempt() {
            connection.prepareStatement(
                "UPDATE health_link SET remaining_attempts = remaining_attempts - 1 WHERE id_hash = ?",
            ).use {
                it.setBytes(1, idHash)
                it.executeUpdate()
            }
        }

        fun log(recipient: String, granted: Boolean) {
            connection.prepareStatement("INSERT INTO link_access (id_hash, recipient, granted) VALUES (?, ?, ?)").use {
                it.setBytes(1, idHash)
                it.setString(2, recipient)
                it.setBoolean(3, granted)
                it.executeUpdate()
            }
        }
    }

    fun status(manageHash: ByteArray): LinkStatus? = source.connection.use { connection ->
        val (idHash, status) = connection.prepareStatement(
            "SELECT id_hash, expires_at, remaining_attempts FROM health_link WHERE manage_hash = ?",
        ).use { statement ->
            statement.setBytes(1, manageHash)
            statement.executeQuery().use { rows ->
                if (!rows.next()) return null
                rows.getBytes(1) to LinkStatus(rows.getTimestamp(2).toInstant().toString(), rows.getInt(3), emptyList())
            }
        }
        val accesses = connection.prepareStatement(
            "SELECT recipient, granted, accessed_at FROM link_access WHERE id_hash = ? ORDER BY accessed_at DESC LIMIT 100",
        ).use { statement ->
            statement.setBytes(1, idHash)
            statement.executeQuery().use { rows ->
                buildList {
                    while (rows.next()) add(AccessEntry(rows.getString(1), rows.getBoolean(2), rows.getTimestamp(3).toInstant().toString()))
                }
            }
        }
        status.copy(accesses = accesses)
    }

    fun delete(manageHash: ByteArray): Boolean = source.connection.use { connection ->
        connection.prepareStatement("DELETE FROM health_link WHERE manage_hash = ?").use {
            it.setBytes(1, manageHash)
            it.executeUpdate() > 0
        }
    }

    fun deleteExpired(): Int = source.connection.use { connection ->
        connection.prepareStatement("DELETE FROM health_link WHERE expires_at <= now()").use { it.executeUpdate() }
    }

    fun ping(): Boolean = source.connection.use { it.isValid(2) }

    private fun <T> transaction(block: (Connection) -> T): T = source.connection.use { connection ->
        connection.autoCommit = false
        try {
            block(connection).also { connection.commit() }
        } catch (e: Throwable) {
            connection.rollback()
            throw e
        } finally {
            connection.autoCommit = true
        }
    }
}
