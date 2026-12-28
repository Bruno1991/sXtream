package com.saile.sxtream.feature.player

import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.LiveFormat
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
import kotlin.test.assertTrue

class LiveFormatToggleTest {
    private class StubController : PlayerController {
        private val _state = MutableStateFlow(PlayerState())
        override val state: StateFlow<PlayerState> = _state
        val loaded = mutableListOf<PlayRequest>()

        override fun load(request: PlayRequest) {
            loaded += request
            _state.update { it.copy(status = PlayerStatus.READY) }
        }

        override fun play() = Unit
        override fun pause() = Unit
        override fun stop() { _state.value = PlayerState() }
        override fun seekTo(positionMs: Long) = Unit
        override fun selectAudio(trackId: String) = Unit
        override fun selectSubtitle(trackId: String?) = Unit
        override fun setAspect(mode: AspectMode) = Unit
        override fun release() = Unit
    }

    @Test
    fun `toggleLiveFormat alterna entre TS e M3U8 e recarrega o canal`() = runTest {
        val db = createDatabase(DatabaseDriverFactory().createDriver())
        val vault = InMemorySecretVault()
        vault.put("account_json", """{"server":"http://127.0.0.1:9999","username":"u","password":"p"}""")
        val session = SXtreamSession(vault, CatalogStore(db), UserDataStore(db), XtreamClient(), guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"))
        val controller = StubController()
        val vm = PlayerViewModel(session, controller)

        val ch = LiveChannel(
            key = "live:10", id = "10", num = 10, title = "Canal 10", rawName = "Canal 10",
            categoryIds = listOf("1"), iconUrl = "", adult = false, addedMillis = 0L, searchText = "canal 10",
        )
        vm.playLive(ch, listOf(ch))
        val initialFmt = vm.ui.value.liveFormat

        vm.toggleLiveFormat()
        val toggledFmt = vm.ui.value.liveFormat
        assertEquals(if (initialFmt == LiveFormat.TS) LiveFormat.M3U8 else LiveFormat.TS, toggledFmt)
        assertEquals(toggledFmt, session.prefs.value.liveFormat)
        val expectedExt = if (toggledFmt == LiveFormat.M3U8) ".m3u8" else ".ts"
        assertTrue(controller.loaded.last().url.endsWith(expectedExt))
    }
}
