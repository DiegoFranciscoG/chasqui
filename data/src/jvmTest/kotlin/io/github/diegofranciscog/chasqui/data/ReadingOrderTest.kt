package io.github.diegofranciscog.chasqui.data

import kotlin.test.Test
import kotlin.test.assertEquals

class ReadingOrderTest {
    @Test
    fun columnsOfTheSameRowAreJoinedFromLeftToRight() {
        val seen = listOf(
            SeenText("1 cada 24 horas", x = 0.6, middle = 0.303, height = 0.02),
            SeenText("Paracetamol 500 mg", x = 0.1, middle = 0.34, height = 0.02),
            SeenText("Losartán 50 mg", x = 0.1, middle = 0.30, height = 0.02),
            SeenText("1 cada 8 horas", x = 0.6, middle = 0.338, height = 0.02),
        )
        assertEquals("Losartán 50 mg  1 cada 24 horas\nParacetamol 500 mg  1 cada 8 horas", inReadingOrder(seen))
    }

    @Test
    fun aBlankPhotoGivesNoText() = assertEquals("", inReadingOrder(emptyList()))
}
