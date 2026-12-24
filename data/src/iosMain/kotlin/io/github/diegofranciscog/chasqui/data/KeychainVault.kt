@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.diegofranciscog.chasqui.data

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleWhenUnlockedThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecRandomDefault
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.darwin.OSStatus
import platform.posix.memcpy

class KeychainException(status: OSStatus) : Exception("El Llavero respondió con el error $status")

/** Clave en el Llavero: solo se lee con el teléfono desbloqueado y no viaja en las copias de seguridad de iCloud. */
class KeychainVault : KeyVault {
    override suspend fun databaseKey(): ByteArray = read() ?: create()

    override suspend fun destroy() {
        val status = query { SecItemDelete(it) }
        if (status != errSecSuccess && status != errSecItemNotFound) throw KeychainException(status)
    }

    private fun read(): ByteArray? = memScoped {
        val result = alloc<CFTypeRefVar>()
        val status = query(kSecReturnData to kCFBooleanTrue) { SecItemCopyMatching(it, result.ptr) }
        when (status) {
            errSecSuccess -> (CFBridgingRelease(result.value) as NSData).toByteArray()
            errSecItemNotFound -> null
            else -> throw KeychainException(status)
        }
    }

    private fun create(): ByteArray {
        val key = ByteArray(KeyVault.KEY_BYTES)
        val filled = key.usePinned { SecRandomCopyBytes(kSecRandomDefault, key.size.convert(), it.addressOf(0)) }
        if (filled != errSecSuccess) throw KeychainException(filled)
        val data = CFBridgingRetain(key.toNSData())
        val status = query(
            kSecValueData to data,
            kSecAttrAccessible to kSecAttrAccessibleWhenUnlockedThisDeviceOnly,
        ) { SecItemAdd(it, null) }
        CFRelease(data)
        if (status != errSecSuccess) throw KeychainException(status)
        return key
    }

    /** Arma el diccionario que pide la API del Llavero. El diccionario retiene lo que recibe, así que aquí se libera. */
    private fun query(vararg extra: Pair<CFTypeRef?, CFTypeRef?>, run: (CFDictionaryRef?) -> OSStatus): OSStatus {
        val dictionary = CFDictionaryCreateMutable(
            null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr,
        )
        val service = CFBridgingRetain(SERVICE)
        val account = CFBridgingRetain(ACCOUNT)
        try {
            CFDictionaryAddValue(dictionary, kSecClass, kSecClassGenericPassword)
            CFDictionaryAddValue(dictionary, kSecAttrService, service)
            CFDictionaryAddValue(dictionary, kSecAttrAccount, account)
            for ((name, value) in extra) CFDictionaryAddValue(dictionary, name, value)
            return run(dictionary)
        } finally {
            CFRelease(dictionary)
            CFRelease(service)
            CFRelease(account)
        }
    }

    private companion object {
        const val SERVICE = "io.github.diegofranciscog.chasqui"
        const val ACCOUNT = "database-key"
    }
}

internal fun ByteArray.toNSData(): NSData = usePinned {
    NSData.create(bytes = if (isEmpty()) null else it.addressOf(0), length = size.convert())
}

internal fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}
