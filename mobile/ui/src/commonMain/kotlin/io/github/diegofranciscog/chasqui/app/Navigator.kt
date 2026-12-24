package io.github.diegofranciscog.chasqui.app

import androidx.compose.runtime.mutableStateListOf

sealed interface Screen {
    data object Sheet : Screen
    data object PersonForm : Screen
    data class ItemForm(val category: Category, val id: String? = null) : Screen
    data object Share : Screen
    data object Shares : Screen
    data object Prescription : Screen
    data object Settings : Screen
}

/** Pila de pantallas. La usan el botón "Volver" de la app y el gesto de atrás de Android. */
class Navigator {
    private val stack = mutableStateListOf<Screen>(Screen.Sheet)

    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun open(screen: Screen) {
        if (current != screen) stack.add(screen)
    }

    fun back() {
        if (canGoBack) stack.removeAt(stack.lastIndex)
    }

    fun home() {
        while (canGoBack) back()
    }
}
