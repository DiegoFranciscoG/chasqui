package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

@Composable
fun ChasquiApp(
    services: Services,
    look: Look,
    navigator: Navigator = remember { Navigator() },
    dark: Boolean = isSystemInDarkTheme(),
) {
    LaunchedEffect(services) { services.catalogs.start() }
    ChasquiTheme(look, dark) {
        Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) {
            val summary by services.store.summary.collectAsState()
            val known = summary
            val back = navigator::back
            // La portada y la ficha pintan el amarillo hasta el borde y respetan solas la barra de estado.
            val fullBleed = navigator.current == Screen.Sheet
            Box(if (fullBleed) Modifier.fillMaxSize() else Modifier.fillMaxSize().safeDrawingPadding()) {
                when (val screen = navigator.current) {
                    Screen.Sheet -> if (known == null) Welcome(navigator) else Sheet(known, services, navigator)
                    Screen.PersonForm -> PersonForm(known?.person, services, back)
                    Screen.Settings -> SettingsPage(services, back, navigator::home)
                    Screen.Shares -> SharesPage(services, back)
                    is Screen.ItemForm -> if (known != null) key(screen) { ItemForm(screen, known, services, back) }
                    Screen.Share -> if (known != null) SharePage(known, services, navigator)
                    Screen.Prescription -> if (known != null) PrescriptionPage(services, back)
                }
            }
        }
    }
}
