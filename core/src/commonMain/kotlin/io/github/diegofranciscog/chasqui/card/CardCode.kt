package io.github.diegofranciscog.chasqui.card

import io.github.diegofranciscog.chasqui.qr.QrSegment

/** Texto `shc:/` de una tarjeta: cada letra del JWS se escribe con dos dígitos para que el QR sea más pequeño. */
object CardCode {
    const val PREFIX = "shc:/"

    /** Límite que recomienda el estándar: QR versión 22, que se lee impreso a 4 cm. */
    const val PRINTED_JWS = 1195

    /**
     * Límite para la pantalla del teléfono: QR versión 30, de 137 cuadros por lado. Se aparta de los 1195 del
     * estándar porque la firma del paciente y su clave ocupan unos 430 caracteres, y en pantalla el código mide
     * más de 6 cm.
     */
    const val SCREEN_JWS = 2070
    private const val FIRST_CHAR = 45
    private const val LAST_CHAR = 122

    fun encode(jws: String): String = PREFIX + digits(jws)

    /** Dos segmentos: el prefijo en bytes y el resto en modo numérico, que ocupa 3,3 bits por dígito. */
    fun segments(jws: String): List<QrSegment> = listOf(QrSegment.bytes(PREFIX), QrSegment.numeric(digits(jws)))

    fun decode(code: String): String {
        val body = code.trim().removePrefix(PREFIX)
        if (body.length == code.trim().length) throw HealthCardException("El código no es una tarjeta de salud")
        if ('/' in body) throw HealthCardException("Es una tarjeta en varias partes; pide un enlace de salud")
        if (body.length % 2 != 0 || body.any { it !in '0'..'9' }) throw HealthCardException("El código está incompleto")
        return body.chunked(2).joinToString("") {
            val char = it.toInt() + FIRST_CHAR
            if (char > LAST_CHAR) throw HealthCardException("El código está dañado")
            char.toChar().toString()
        }
    }

    private fun digits(jws: String): String = buildString(jws.length * 2) {
        for (c in jws) {
            require(c.code in FIRST_CHAR..LAST_CHAR) { "Carácter fuera de base64url" }
            append((c.code - FIRST_CHAR).toString().padStart(2, '0'))
        }
    }
}
