package com.saile.sxtream.ui.tv

import com.saile.sxtream.core.model.Movie
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TvNavigationTest {
    private val movie = Movie(
        key = "vod:1", id = "1", rawName = "Filme", title = "Filme", categoryIds = emptyList(),
        iconUrl = "", adult = false, addedMillis = 0L, num = 1, searchText = "filme",
    )

    @Test
    fun `Voltar em Detalhes retorna à seção de origem`() {
        assertEquals(TvRoute.Main(TvSection.MOVIES), tvBackTarget(TvRoute.MovieDetails(movie, TvSection.MOVIES)))
    }

    @Test
    fun `Voltar numa seção leva ao Início e no Início deixa o sistema sair`() {
        assertEquals(TvRoute.Main(TvSection.HOME), tvBackTarget(TvRoute.Main(TvSection.LIVE)))
        assertNull(tvBackTarget(TvRoute.Main(TvSection.HOME)))
        assertNull(tvBackTarget(TvRoute.Profiles))
        assertNull(tvBackTarget(TvRoute.Onboarding))
    }

    @Test
    fun `segurar CH+ não repete o zap, mas o primeiro toque passa`() {
        assertTrue(shouldHandleZap(repeatCount = 0))
        assertFalse(shouldHandleZap(repeatCount = 3))
    }

    @Test
    fun `throttle do D-pad só descarta repetição rápida, nunca o primeiro toque`() {
        // Toques distintos (repeatCount 0) sempre passam, mesmo colados.
        assertFalse(shouldDropDpadEvent(repeatCount = 0, eventTimeMs = 1_010, lastHandledMs = 1_000, minIntervalMs = 100))
        // Repetição de tecla segurada dentro do intervalo é descartada.
        assertTrue(shouldDropDpadEvent(repeatCount = 2, eventTimeMs = 1_050, lastHandledMs = 1_000, minIntervalMs = 100))
        // Repetição fora do intervalo passa.
        assertFalse(shouldDropDpadEvent(repeatCount = 2, eventTimeMs = 1_150, lastHandledMs = 1_000, minIntervalMs = 100))
    }
}
