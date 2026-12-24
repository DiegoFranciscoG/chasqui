package io.github.diegofranciscog.chasqui.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.diegofranciscog.chasqui.data.KeyVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * La clave de la base se guarda cifrada con otra que vive en Android Keystore y no sale del chip de seguridad.
 * El archivo está en `noBackupFilesDir`: no entra en las copias de Google ni en las transferencias a otro teléfono.
 */
class KeystoreVault(context: Context) : KeyVault {
    private val file = File(context.noBackupFilesDir, "chasqui.key")
    private val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    override suspend fun databaseKey(): ByteArray = withContext(Dispatchers.IO) {
        if (file.exists()) open(file.readBytes()) else create()
    }

    override suspend fun destroy(): Unit = withContext(Dispatchers.IO) {
        file.delete()
        if (keyStore.containsAlias(ALIAS)) keyStore.deleteEntry(ALIAS)
    }

    private fun create(): ByteArray {
        val key = ByteArray(KeyVault.KEY_BYTES).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, wrappingKey()) }
        file.writeBytes(cipher.iv + cipher.doFinal(key))
        return key
    }

    private fun open(sealed: ByteArray): ByteArray {
        val iv = GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, wrappingKey(), iv) }
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    private fun wrappingKey(): SecretKey = keyStore.getKey(ALIAS, null) as? SecretKey
        ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            init(
                KeyGenParameterSpec.Builder(ALIAS, purposes)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KeyVault.KEY_BYTES * 8)
                    .build(),
            )
            generateKey()
        }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "chasqui.database"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
