package com.saile.sxtream.ui.tv

import kotlin.test.Test
import kotlin.test.assertEquals

class TvFocusTest {

    @Test
    fun `CenterLockedBringIntoViewSpec centraliza item subindo e descendo`() {
        val containerSize = 600f
        val itemSize = 100f
        // Centro esperado: targetStart = (600 - 100) / 2 = 250

        // Item abaixo do centro (descendo): offset 450 -> desloca +200
        assertEquals(200f, CenterLockedBringIntoViewSpec.calculateScrollDistance(450f, itemSize, containerSize))

        // Item acima do centro (subindo): offset 50 -> desloca -200
        assertEquals(-200f, CenterLockedBringIntoViewSpec.calculateScrollDistance(50f, itemSize, containerSize))

        // Item já centralizado: offset 250 -> desloca 0
        assertEquals(0f, CenterLockedBringIntoViewSpec.calculateScrollDistance(250f, itemSize, containerSize))
    }
}
