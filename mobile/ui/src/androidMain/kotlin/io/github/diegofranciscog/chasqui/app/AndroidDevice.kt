package io.github.diegofranciscog.chasqui.app

import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Se crea en `onCreate`: Android exige registrar los pedidos de foto y archivo antes de mostrar la pantalla. */
class AndroidDevice(private val activity: ComponentActivity) : Device {
    private val camera = Request(ActivityResultContracts.TakePicture())
    private val gallery = Request(ActivityResultContracts.PickVisualMedia())
    private val document = Request(ActivityResultContracts.CreateDocument("application/fhir+json"))

    override val textReader = MlKitTextReader()

    override val photos = object : PhotoSource {
        override suspend fun take(): ByteArray? {
            val file = File(activity.cacheDir, "photos/receta.jpg").apply { parentFile?.mkdirs() }
            return try {
                val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.photos", file)
                if (camera.ask(uri)) withContext(Dispatchers.IO) { file.readBytes() } else null
            } finally {
                file.delete()
            }
        }

        override suspend fun choose(): ByteArray? {
            val uri = gallery.ask(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) ?: return null
            return withContext(Dispatchers.IO) { activity.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
        }
    }

    override fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        activity.startActivity(Intent.createChooser(send, null))
    }

    override suspend fun saveFile(name: String, content: String): Boolean {
        val uri: Uri = document.ask(name) ?: return false
        return withContext(Dispatchers.IO) {
            activity.contentResolver.openOutputStream(uri, "wt")?.use { it.write(content.encodeToByteArray()) } != null
        }
    }

    override fun decode(image: ByteArray): ImageBitmap? = decodePhoto(image)?.asImageBitmap()

    /** Convierte un pedido con respuesta de Android en una función que espera el resultado. */
    private inner class Request<I, O>(contract: ActivityResultContract<I, O>) {
        private var pending: CompletableDeferred<O>? = null
        private val launcher: ActivityResultLauncher<I> = activity.registerForActivityResult(contract) { pending?.complete(it) }

        suspend fun ask(input: I): O {
            pending?.cancel()
            val answer = CompletableDeferred<O>().also { pending = it }
            launcher.launch(input)
            return answer.await()
        }
    }
}
