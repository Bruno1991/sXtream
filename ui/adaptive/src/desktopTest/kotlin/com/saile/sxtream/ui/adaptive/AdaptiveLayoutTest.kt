package com.saile.sxtream.ui.adaptive

import kotlin.test.Test
import kotlin.test.assertEquals

class AdaptiveLayoutTest {

    @Test
    fun `classifyWindowWidth separa celular tablet medio e tela larga`() {
        assertEquals(AdaptiveWindowSize.COMPACT, classifyWindowWidth(360))
        assertEquals(AdaptiveWindowSize.COMPACT, classifyWindowWidth(599))
        assertEquals(AdaptiveWindowSize.MEDIUM, classifyWindowWidth(600))
        assertEquals(AdaptiveWindowSize.MEDIUM, classifyWindowWidth(839))
        assertEquals(AdaptiveWindowSize.EXPANDED, classifyWindowWidth(840))
        assertEquals(AdaptiveWindowSize.EXPANDED, classifyWindowWidth(1280))
    }
}
