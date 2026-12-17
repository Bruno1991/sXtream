package com.saile.sxtream.feature.player

import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.player.AspectMode
import com.saile.sxtream.core.player.PlayRequest
import com.saile.sxtream.core.player.PlayerController
import com.saile.sxtream.core.player.PlayerState
import com.saile.sxtream.core.player.PlayerStatus
import com.saile.sxtream.core.security.InMemorySecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerViewModelTest {

    private class FakeClock(var now: Long = 1_700_000_000_000L) : AppClock {
        override fun nowEpochMillis(): Long = now
        override fun monotonicMillis(): Long = now
    }

    private class FakePlayerController : PlayerController {
        private val _state = MutableStateFlow(PlayerState())
        override val state: StateFlow<PlayerState> = _state
        val playedRequests = mutableListOf<PlayRequest>()

        override fun load(request: PlayRequest) {
            playedRequests += request
            _state.update { it.copy(status = PlayerStatus.READY, error = null) }
        }

        override fun play() { _state.update { it.copy(status = PlayerStatus.READY) } }
        override fun pause() { _state.update { it.copy(status = PlayerStatus.PAUSED) } }
        override fun seekTo(positionMs: Long) { _state.update { it.copy(positionMs = positionMs) } }
        override fun selectAudio(trackId: String) = Unit
        override fun selectSubtitle(trackId: String?) = Unit
        override fun setAspect(mode: AspectMode) { _state.update { it.copy(aspectMode = mode) } }
        override fun release() { _state.value = PlayerState() }
    }

    @Test
    fun `zapping pula canais bloqueados pelo controle parental`() = runTest {
        val db = createDatabase(DatabaseDriverFactory().createDriver())
        val vault = InMemorySecretVault()
        vault.put("account_json", """{"server":"http://127.0.0.1:9999","username":"teste","password":"teste123"}""")
        val session = SXtreamSession(vault, CatalogStore(db), UserDataStore(db), XtreamClient(), FakeClock())
        session.setPin("2580")

        val channels = listOf(
            LiveChannel(
                key = "live:1", id = "1", num = 1, title = "Globo", rawName = "Globo",
                categoryIds = listOf("10"), iconUrl = "", adult = false, addedMillis = 0L, searchText = "globo",
            ),
            LiveChannel(
                key = "live:2", id = "2", num = 2, title = "Canal Adulto", rawName = "XXX +18",
                categoryIds = listOf("99"), iconUrl = "", adult = true, addedMillis = 0L, searchText = "adulto",
            ),
            LiveChannel(
                key = "live:3", id = "3", num = 3, title = "SporTV", rawName = "SporTV",
                categoryIds = listOf("10"), iconUrl = "", adult = false, addedMillis = 0L, searchText = "sportv",
            ),
        )

        val controller = FakePlayerController()
        val vm = PlayerViewModel(session, controller)

        vm.playLive(channels[0], channels)
        assertEquals("1", vm.ui.value.liveChannel?.id)

        // CH+ deve pular o canal 2 (adulto) e cair no canal 3
        vm.zap(+1)
        assertEquals("3", vm.ui.value.liveChannel?.id)

        // Alternar aspect mode
        vm.cycleAspectMode()
        assertEquals(AspectMode.ZOOM, controller.state.value.aspectMode)
    }
}
