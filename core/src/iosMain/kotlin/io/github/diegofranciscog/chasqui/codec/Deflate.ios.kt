@file:OptIn(ExperimentalForeignApi::class)

package io.github.diegofranciscog.chasqui.codec

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_BEST_COMPRESSION
import platform.zlib.Z_DEFAULT_STRATEGY
import platform.zlib.Z_DEFLATED
import platform.zlib.Z_FINISH
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.deflate
import platform.zlib.deflateBound
import platform.zlib.deflateEnd
import platform.zlib.deflateInit2_
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.z_stream

/** Ventana de 32 KB; el signo negativo pide a zlib que no escriba ni espere cabecera. */
private const val RAW_WINDOW = -15
private const val MEMORY_LEVEL = 8
private const val CHUNK = 8 * 1024

internal actual suspend fun deflateRaw(data: ByteArray): ByteArray = memScoped {
    if (data.isEmpty()) return byteArrayOf(3, 0)
    val stream = alloc<z_stream>()
    val ready = deflateInit2_(
        stream.ptr, Z_BEST_COMPRESSION, Z_DEFLATED, RAW_WINDOW, MEMORY_LEVEL, Z_DEFAULT_STRATEGY,
        ZLIB_VERSION, sizeOf<z_stream>().toInt(),
    )
    check(ready == Z_OK) { "zlib no pudo iniciar: $ready" }
    try {
        val out = ByteArray(deflateBound(stream.ptr, data.size.convert()).toInt())
        data.usePinned { source ->
            out.usePinned { target ->
                stream.next_in = source.addressOf(0).reinterpret()
                stream.avail_in = data.size.convert()
                stream.next_out = target.addressOf(0).reinterpret()
                stream.avail_out = out.size.convert()
                check(deflate(stream.ptr, Z_FINISH) == Z_STREAM_END) { "zlib no terminó de comprimir" }
            }
        }
        out.copyOf(stream.total_out.toInt())
    } finally {
        deflateEnd(stream.ptr)
    }
}

internal actual suspend fun inflateRaw(data: ByteArray, maxBytes: Int): ByteArray = memScoped {
    if (data.isEmpty()) throw InflateException("Datos comprimidos incompletos")
    val stream = alloc<z_stream>()
    check(inflateInit2_(stream.ptr, RAW_WINDOW, ZLIB_VERSION, sizeOf<z_stream>().toInt()) == Z_OK)
    try {
        val chunks = mutableListOf<ByteArray>()
        var total = 0
        data.usePinned { source ->
            stream.next_in = source.addressOf(0).reinterpret()
            stream.avail_in = data.size.convert()
            var state = Z_OK
            while (state != Z_STREAM_END) {
                val chunk = ByteArray(CHUNK)
                chunk.usePinned { target ->
                    stream.next_out = target.addressOf(0).reinterpret()
                    stream.avail_out = CHUNK.convert()
                    state = inflate(stream.ptr, Z_NO_FLUSH)
                }
                if (state != Z_OK && state != Z_STREAM_END) throw InflateException("Datos comprimidos dañados")
                val written = CHUNK - stream.avail_out.toInt()
                if (written == 0 && state != Z_STREAM_END) throw InflateException("Datos comprimidos incompletos")
                total += written
                if (total > maxBytes) throw InflateException("El contenido supera el tamaño permitido")
                chunks += chunk.copyOf(written)
            }
        }
        val out = ByteArray(total)
        var at = 0
        for (chunk in chunks) {
            chunk.copyInto(out, at)
            at += chunk.size
        }
        out
    } finally {
        inflateEnd(stream.ptr)
    }
}
