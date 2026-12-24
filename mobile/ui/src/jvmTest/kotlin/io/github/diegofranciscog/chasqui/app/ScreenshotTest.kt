package io.github.diegofranciscog.chasqui.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.model.CodeSystem
import io.github.diegofranciscog.chasqui.model.Concept
import io.github.diegofranciscog.chasqui.model.Medication
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Dibuja las pantallas a archivos PNG. Corre solo con `-Dchasqui.shots=carpeta`; las pruebas normales la saltan. */
class ScreenshotTest {
    private val target = System.getProperty("chasqui.shots").orEmpty()

    @Test
    fun draw() {
        assumeTrue(target.isNotEmpty())
        val photo = System.getProperty("chasqui.photo").orEmpty().takeIf { it.isNotEmpty() }?.let { File(it).readBytes() }
        val withAlert = DemoPatient.copy(
            medications = DemoPatient.medications +
                Medication("m5", Concept("Amoxicilina", CodeSystem.ATC, "J01CA04"), "500 mg", "1 cápsula cada 8 horas"),
        )
        for (dark in listOf(false, true)) {
            val mode = if (dark) "oscuro" else "claro"
            shoot("bienvenida-$mode", services(), dark)
            shoot("ficha-$mode", filled(), dark)
            shoot("ficha-larga-$mode", filled(), dark, height = 1900)
            shoot("aviso-$mode", services(openStore().also { runBlocking { it.fill(withAlert) } }), dark)
            shoot("compartir-$mode", filled(), dark, Screen.Share)
            shoot("medicina-$mode", filled(), dark, Screen.ItemForm(Category.MEDICATIONS, "m1"), height = 1100)
            shoot("receta-$mode", filled(photo), dark, Screen.Prescription)
            shoot("ajustes-$mode", filled(), dark, Screen.Settings, height = 1200)
        }
        val shown = filled()
        val card = runBlocking { shown.card(DemoPatient) }
        shoot("codigo-claro", shown, dark = false) { Surface { CardResult(card, onBack = {}) } }
    }

    private fun filled(photo: ByteArray? = null) =
        services(openStore().also { runBlocking { it.fill(DemoPatient) } }, FakeDevice(photo), officialList())

    /** Tres medicinas y tres reportes verdaderos, copiados de la lista publicada. */
    private fun officialList() =
        HttpClient(MockEngine { respond(File(root, "viewer/tests/fixtures/catalogo.json").readText()) })

    private fun shoot(
        name: String,
        services: Services,
        dark: Boolean,
        screen: Screen = Screen.Sheet,
        height: Int = 844,
        content: (@Composable () -> Unit)? = null,
    ) {
        val scene = ImageComposeScene(390 * 2, height * 2, Density(2f)) {
            ChasquiTheme(TestLook, dark) {
                if (content != null) content() else ChasquiApp(services, TestLook, Navigator().apply { open(screen) }, dark)
            }
        }
        // El código se firma en otro hilo: se dibujan cuadros hasta que termina.
        var image = scene.render()
        for (frame in 1..40) {
            Thread.sleep(25)
            image = scene.render(frame * 50_000_000L)
        }
        File(target, "$name.png").apply { parentFile.mkdirs() }.writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }
}
