package io.github.diegofranciscog.chasqui.app

import androidx.compose.ui.window.ComposeUIViewController
import io.github.diegofranciscog.chasqui.data.iosHttpClient
import io.github.diegofranciscog.chasqui.data.openIosStore
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIViewController

/** Punto de entrada que usa la app de Xcode (`ios/Chasqui/ChasquiApp.swift`). */
fun MainViewController(): UIViewController {
    lateinit var controller: UIViewController
    val device = IosDevice { controller }
    controller = ComposeUIViewController {
        ChasquiStart(
            chasquiLook(),
            open = {
                Services(openIosStore(), device, iosHttpClient(), ::loadPrescriptionReader) {
                    NSDate().timeIntervalSince1970.toLong()
                }
            },
        )
    }
    return controller
}
