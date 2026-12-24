package io.github.diegofranciscog.chasqui.app

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.diegofranciscog.chasqui.data.Answers
import io.github.diegofranciscog.chasqui.data.KeyVault
import io.github.diegofranciscog.chasqui.data.SummaryStore
import io.github.diegofranciscog.chasqui.data.TextReader
import io.github.diegofranciscog.chasqui.data.db.ChasquiDatabase
import io.github.diegofranciscog.chasqui.model.PatientSummary
import io.github.diegofranciscog.chasqui.rx.PrescriptionReader
import io.github.diegofranciscog.chasqui.rx.RxModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Image
import java.io.File

/** 23 de diciembre de 2026, 15:00 en Ecuador. */
const val NOW = 1_798_056_000L

private class MemoryVault : KeyVault {
    private var key: ByteArray? = null
    override suspend fun databaseKey() = key ?: ByteArray(KeyVault.KEY_BYTES) { it.toByte() }.also { key = it }
    override suspend fun destroy() {
        key = null
    }
}

class FakeDevice(private val photo: ByteArray? = null, private val text: String = "") : Device {
    val sharedTexts = mutableListOf<String>()
    val files = mutableMapOf<String, String>()

    override val photos = object : PhotoSource {
        override suspend fun take() = photo
        override suspend fun choose() = photo
    }
    override val textReader = TextReader { text }

    override fun shareText(text: String) {
        sharedTexts += text
    }

    override suspend fun saveFile(name: String, content: String): Boolean {
        files[name] = content
        return true
    }

    override fun decode(image: ByteArray): ImageBitmap = Image.makeFromEncoded(image).toComposeImageBitmap()
}

fun openStore(): SummaryStore = runBlocking {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ChasquiDatabase.Schema.create(driver)
    SummaryStore.open(driver, MemoryVault()) { NOW }
}

/** Copia una ficha completa al teléfono. */
suspend fun SummaryStore.fill(summary: PatientSummary) {
    save(Answers(summary.noKnownAllergies, summary.noMedications, summary.noConditions))
    summary.allergies.forEach { save(it) }
    summary.medications.forEach { save(it) }
    summary.conditions.forEach { save(it) }
    summary.results.forEach { save(it) }
    summary.immunizations.forEach { save(it) }
    // La persona va al final: la ficha aparece completa y no dato por dato.
    save(summary.person)
}

fun services(
    store: SummaryStore = openStore(),
    device: Device = FakeDevice(),
    http: HttpClient = HttpClient(MockEngine { respondError(HttpStatusCode.ServiceUnavailable) }),
) = Services(store, device, http, { PrescriptionReader(RxModel.load(File(root, "rxmodel/weights/rxmodel.bin").readBytes())) }, { NOW })

val TestLook: Look by lazy {
    fun piece(name: String) = image(File(root, "art/piezas/$name.webp"))
    val names = mapOf(
        Category.ALLERGIES to "alergias", Category.MEDICATIONS to "medicinas", Category.CONDITIONS to "problemas",
        Category.RESULTS to "examenes", Category.IMMUNIZATIONS to "vacunas",
    )
    Look(
        text = FontFamily(
            listOf("regular" to FontWeight.Normal, "semibold" to FontWeight.SemiBold, "bold" to FontWeight.Bold).map { (name, weight) ->
                Font("atkinson_$name", font("atkinson_$name"), weight)
            },
        ),
        display = FontFamily(Font("special_gothic", font("special_gothic_expanded"))),
        cover = image(File(root, "art/portada.webp")),
        mainCord = piece("principal_tramo"),
        wool = names.mapValues { (_, name) -> Wool(piece("${name}_tramo"), piece("${name}_nudo"), piece("${name}_punta")) },
    )
}

/** Raíz del repositorio: las pruebas leen los archivos originales y no el paquete, así sirven en cualquier versión de Compose. */
internal val root = File(System.getProperty("chasqui.root") ?: "../..")

private fun font(name: String) = File(root, "mobile/ui/src/commonMain/composeResources/font/$name.ttf").readBytes()

private fun image(file: File) = Image.makeFromEncoded(file.readBytes()).toComposeImageBitmap()
