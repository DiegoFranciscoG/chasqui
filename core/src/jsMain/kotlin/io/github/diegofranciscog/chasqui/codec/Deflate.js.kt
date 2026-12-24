package io.github.diegofranciscog.chasqui.codec

import org.khronos.webgl.Int8Array
import org.khronos.webgl.Uint8Array
import org.khronos.webgl.get
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.js.Promise

internal actual suspend fun deflateRaw(data: ByteArray): ByteArray =
    pipe(js("new CompressionStream('deflate-raw')"), data, Int.MAX_VALUE)

internal actual suspend fun inflateRaw(data: ByteArray, maxBytes: Int): ByteArray = try {
    pipe(js("new DecompressionStream('deflate-raw')"), data, maxBytes)
} catch (e: InflateException) {
    throw e
} catch (e: Throwable) {
    throw InflateException("Datos comprimidos dañados o incompletos", e)
}

/** Pasa los bytes por un flujo nativo del navegador y corta en cuanto la salida supera el límite. */
private suspend fun pipe(stream: dynamic, data: ByteArray, maxBytes: Int): ByteArray {
    val writer = stream.writable.getWriter()
    // Si la entrada está dañada fallan la lectura y la escritura; el error útil es el de la lectura.
    ignoreFailure(writer.write(data.unsafeCast<Int8Array>()))
    ignoreFailure(writer.close())

    val reader = stream.readable.getReader()
    val chunks = mutableListOf<Uint8Array>()
    var total = 0
    while (true) {
        val step = (reader.read() as Promise<dynamic>).await()
        if (step.done as Boolean) break
        val chunk = step.value.unsafeCast<Uint8Array>()
        total += chunk.length
        if (total > maxBytes) {
            ignoreFailure(reader.cancel())
            throw InflateException("El contenido supera el tamaño permitido")
        }
        chunks += chunk
    }
    val out = ByteArray(total)
    var at = 0
    for (chunk in chunks) for (i in 0 until chunk.length) out[at++] = chunk[i]
    return out
}

private fun ignoreFailure(promise: dynamic) {
    val settled = { _: Any? -> }
    promise.then(settled, settled)
}

internal suspend fun <T> Promise<T>.await(): T = suspendCoroutine { continuation ->
    then({ continuation.resume(it) }, { continuation.resumeWithException(it) })
}
