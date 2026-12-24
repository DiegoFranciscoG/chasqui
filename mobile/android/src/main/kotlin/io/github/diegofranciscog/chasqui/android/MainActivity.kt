package io.github.diegofranciscog.chasqui.android

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import io.github.diegofranciscog.chasqui.app.AndroidDevice
import io.github.diegofranciscog.chasqui.app.ChasquiStart
import io.github.diegofranciscog.chasqui.app.Navigator
import io.github.diegofranciscog.chasqui.app.androidServices
import io.github.diegofranciscog.chasqui.app.chasquiLook
import io.github.diegofranciscog.chasqui.app.openAndroidStore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val device = AndroidDevice(this)
        // La ficha no aparece en la lista de apps recientes ni en capturas o grabaciones de pantalla.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        setContent {
            val navigator = remember { Navigator() }
            BackHandler(enabled = navigator.canGoBack, onBack = navigator::back)
            ChasquiStart(chasquiLook(), { androidServices(openAndroidStore(this), device) }, navigator)
        }
    }
}
