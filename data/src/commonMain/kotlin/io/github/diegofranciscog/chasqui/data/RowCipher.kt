package io.github.diegofranciscog.chasqui.data

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.operations.AuthenticatedCipher

class LockedDataException(cause: Throwable) : Exception("No se pudo abrir la ficha guardada en este teléfono", cause)

/** AES-256-GCM por fila. El contexto (tabla, id y tipo) queda autenticado: una fila copiada sobre otra no abre. */
internal class RowCipher private constructor(private val cipher: AuthenticatedCipher) {
    suspend fun seal(plain: ByteArray, context: String): ByteArray = cipher.encrypt(plain, context.encodeToByteArray())

    suspend fun open(sealed: ByteArray, context: String): ByteArray = try {
        cipher.decrypt(sealed, context.encodeToByteArray())
    } catch (e: Exception) {
        throw LockedDataException(e)
    }

    companion object {
        suspend fun of(key: ByteArray): RowCipher {
            require(key.size == KeyVault.KEY_BYTES) { "La clave debe tener ${KeyVault.KEY_BYTES} bytes" }
            return RowCipher(
                CryptographyProvider.Default.get(AES.GCM).keyDecoder()
                    .decodeFromByteArray(AES.Key.Format.RAW, key).cipher(),
            )
        }
    }
}
