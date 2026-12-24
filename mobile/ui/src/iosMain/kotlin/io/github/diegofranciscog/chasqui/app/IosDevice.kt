@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.diegofranciscog.chasqui.app

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import io.github.diegofranciscog.chasqui.data.TextReaderException
import io.github.diegofranciscog.chasqui.data.VisionTextReader
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CompletableDeferred
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.writeToURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import platform.darwin.NSObject
import platform.posix.memcpy

private const val JPEG_QUALITY = 0.9

class IosDevice(private val screen: () -> UIViewController) : Device {
    // UIKit no retiene a sus delegados: sin esta referencia la respuesta se pierde.
    private var delegate: NSObject? = null

    override val textReader = VisionTextReader()

    override val photos = object : PhotoSource {
        override suspend fun take(): ByteArray? = pick(UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera)
        override suspend fun choose(): ByteArray? = pick(UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary)
    }

    override fun shareText(text: String) {
        val sheet = UIActivityViewController(listOf(text), null)
        sheet.popoverPresentationController?.sourceView = screen().view
        screen().presentViewController(sheet, animated = true, completion = null)
    }

    override suspend fun saveFile(name: String, content: String): Boolean {
        val url = NSURL.fileURLWithPath(NSTemporaryDirectory() + name)
        val data = NSString.create(string = content).dataUsingEncoding(NSUTF8StringEncoding) ?: return false
        if (!data.writeToURL(url, atomically = true)) return false
        val answer = CompletableDeferred<Boolean>()
        val picker = UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
        val listener = DocumentListener(answer)
        delegate = listener
        picker.delegate = listener
        screen().presentViewController(picker, animated = true, completion = null)
        return try {
            answer.await()
        } finally {
            NSFileManager.defaultManager.removeItemAtURL(url, null)
        }
    }

    override fun decode(image: ByteArray): ImageBitmap? =
        runCatching { Image.makeFromEncoded(image).toComposeImageBitmap() }.getOrNull()

    private suspend fun pick(source: UIImagePickerControllerSourceType): ByteArray? {
        if (!UIImagePickerController.isSourceTypeAvailable(source)) throw TextReaderException("Este teléfono no tiene cámara disponible")
        val answer = CompletableDeferred<ByteArray?>()
        val listener = PhotoListener(answer)
        delegate = listener
        val picker = UIImagePickerController().apply {
            sourceType = source
            delegate = listener
        }
        screen().presentViewController(picker, animated = true, completion = null)
        return answer.await()
    }
}

private class PhotoListener(private val answer: CompletableDeferred<ByteArray?>) :
    NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
    override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
        val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
        picker.dismissViewControllerAnimated(true, null)
        answer.complete(image?.let { UIImageJPEGRepresentation(it, JPEG_QUALITY) }?.toByteArray())
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true, null)
        answer.complete(null)
    }
}

private class DocumentListener(private val answer: CompletableDeferred<Boolean>) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        answer.complete(true)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        answer.complete(false)
    }
}

private fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}
