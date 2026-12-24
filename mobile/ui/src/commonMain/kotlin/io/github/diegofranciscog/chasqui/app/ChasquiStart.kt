package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.diegofranciscog.chasqui.data.LockedDataException

private sealed interface Opening {
    data object Working : Opening
    data class Ready(val services: Services) : Opening
    data object Locked : Opening
}

/** Abre la ficha guardada. Si la clave ya no está en el teléfono lo explica, en vez de cerrarse. */
@Composable
fun ChasquiStart(look: Look, open: suspend () -> Services, navigator: Navigator = remember { Navigator() }) {
    var state by remember { mutableStateOf<Opening>(Opening.Working) }
    LaunchedEffect(Unit) {
        state = try {
            Opening.Ready(open())
        } catch (_: LockedDataException) {
            Opening.Locked
        }
    }
    when (val now = state) {
        is Opening.Ready -> ChasquiApp(now.services, look, navigator)
        Opening.Working -> ChasquiTheme(look, isSystemInDarkTheme()) { Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) {} }
        Opening.Locked -> ChasquiTheme(look, isSystemInDarkTheme()) {
            Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) {
                Column(Modifier.safeDrawingPadding().padding(20.dp)) {
                    Notice(
                        "La ficha guardada está cifrada con una clave que ya no existe en este teléfono, así que no se puede " +
                            "leer. Borra los datos de chasqui en los ajustes del teléfono para empezar de nuevo.",
                        alert = true,
                        title = "No se puede abrir tu ficha",
                    )
                }
            }
        }
    }
}
