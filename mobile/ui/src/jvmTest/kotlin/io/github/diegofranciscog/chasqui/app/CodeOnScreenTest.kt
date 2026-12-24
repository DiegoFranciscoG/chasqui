package io.github.diegofranciscog.chasqui.app

import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import io.github.diegofranciscog.chasqui.card.CardCode
import io.github.diegofranciscog.chasqui.card.HealthCard
import io.github.diegofranciscog.chasqui.card.Origin
import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.fhir.SummaryReader
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.Test
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.assertEquals

/** El recorrido completo: de la ficha a los píxeles de la pantalla y de vuelta, con un lector de códigos ajeno. */
class CodeOnScreenTest {
    @Test
    fun anotherReaderRecoversTheWholeSummaryFromThePixels() = runBlocking {
        val card = services().card(DemoPatient)
        for (dark in listOf(false, true)) {
            val scene = ImageComposeScene(360 * 3, 720 * 3, Density(3f)) {
                ChasquiTheme(TestLook, dark) { Surface { CardResult(card, onBack = {}) } }
            }
            val text = scan(scene.render())
            scene.close()
            val opened = HealthCard.open(CardCode.decode(text), NOW)
            assertEquals(Origin.PATIENT, opened.origin)
            assertEquals(DemoPatient.medications.map { it.medicine }, SummaryReader.read(opened.bundleJson).summary.medications.map { it.medicine })
        }
    }

    private fun scan(image: Image): String {
        val picture = ImageIO.read(ByteArrayInputStream(image.encodeToData(EncodedImageFormat.PNG)!!.bytes))
        val pixels = picture.getRGB(0, 0, picture.width, picture.height, null, 0, picture.width)
        val source = RGBLuminanceSource(picture.width, picture.height, pixels)
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), mapOf(DecodeHintType.TRY_HARDER to true)).text
    }
}
