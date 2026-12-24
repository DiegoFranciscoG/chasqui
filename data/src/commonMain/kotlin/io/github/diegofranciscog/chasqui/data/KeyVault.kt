package io.github.diegofranciscog.chasqui.data

/** Guarda la clave de la base de datos fuera de la base: Android Keystore o el Llavero de iOS. */
interface KeyVault {
    /** Devuelve la clave de 32 bytes y la crea la primera vez. */
    suspend fun databaseKey(): ByteArray

    /** Borra la clave. Lo que quede cifrado con ella ya no se puede leer, ni desde una copia de seguridad. */
    suspend fun destroy()

    companion object {
        const val KEY_BYTES = 32
    }
}
