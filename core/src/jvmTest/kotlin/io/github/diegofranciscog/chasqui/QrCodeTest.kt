package io.github.diegofranciscog.chasqui

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import io.github.diegofranciscog.chasqui.card.CardCode
import io.github.diegofranciscog.chasqui.card.DeviceKey
import io.github.diegofranciscog.chasqui.card.EmergencyCardBuilder
import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.qr.QrCode
import io.github.diegofranciscog.chasqui.qr.QrLevel
import io.github.diegofranciscog.chasqui.qr.QrSegment
import io.github.diegofranciscog.chasqui.qr.QrTooLongException
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Lee con ZXing, una biblioteca ajena al proyecto, lo que dibuja el codificador propio. */
class QrCodeTest {
    @Test
    fun everyVersionAndLevelIsReadableByAnotherLibrary() {
        val random = Random(1)
        val seen = mutableSetOf<Int>()
        for (level in QrLevel.entries) {
            var digits = 1
            while (true) {
                val text = CharArray(digits) { random.nextInt(10).digitToChar() }.concatToString()
                val qr = try {
                    QrCode.encode(listOf(QrSegment.numeric(text)), level)
                } catch (_: QrTooLongException) {
                    break
                }
                assertEquals(text, read(qr), "versión ${qr.version} $level")
                seen += qr.version
                digits += 1 + digits / 25
            }
        }
        assertEquals((1..40).toSet(), seen)
    }

    @Test
    fun mixesBytesAndDigits() {
        val qr = QrCode.encode(listOf(QrSegment.bytes("shc:/ñandú "), QrSegment.numeric("0123456789")), QrLevel.MEDIUM)
        assertEquals("shc:/ñandú 0123456789", read(qr))
        assertFailsWith<IllegalArgumentException> { QrSegment.numeric("12a") }
    }

    @Test
    fun demoCardProducesACodeThatFitsOnAPhoneScreen() = runTest {
        val card = EmergencyCardBuilder.build(DemoPatient, DeviceKey.generate(), 1_798_131_600)
        val qr = QrCode.encode(CardCode.segments(card.jws), QrLevel.LOW)
        assertTrue(qr.version <= 30, "versión ${qr.version}")
        assertEquals(card.jws, CardCode.decode(read(qr)))
    }

    @Test
    fun aLongUrlUsesFewerModulesThanTheLimit() {
        val qr = QrCode.encode(listOf(QrSegment.bytes("x".repeat(260))), QrLevel.MEDIUM)
        assertTrue(qr.version <= 14)
        assertFailsWith<QrTooLongException> { QrCode.encode(listOf(QrSegment.bytes("x".repeat(3000))), QrLevel.LOW) }
    }

    private fun read(qr: QrCode): String {
        val source = Modules(qr, scale = 3, quiet = 4)
        val hints = mapOf(DecodeHintType.PURE_BARCODE to true, DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), hints).text
    }

    private class Modules(private val qr: QrCode, private val scale: Int, private val quiet: Int) :
        LuminanceSource((qr.size + 2 * quiet) * scale, (qr.size + 2 * quiet) * scale) {
        private fun pixel(x: Int, y: Int): Byte {
            val mx = x / scale - quiet
            val my = y / scale - quiet
            return if (mx in 0 until qr.size && my in 0 until qr.size && qr[mx, my]) 0 else -1
        }

        override fun getRow(y: Int, row: ByteArray?): ByteArray {
            val out = row?.takeIf { it.size >= width } ?: ByteArray(width)
            for (x in 0 until width) out[x] = pixel(x, y)
            return out
        }

        override fun getMatrix(): ByteArray = ByteArray(width * height) { pixel(it % width, it / width) }
    }
}
