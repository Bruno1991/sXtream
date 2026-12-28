package com.saile.sxtream.feature.player

import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Profile
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.core.model.SeriesDetails
import com.saile.sxtream.core.model.episodeKey
import com.saile.sxtream.core.player.AspectMode
import com.saile.sxtream.core.player.PlayRequest
import com.saile.sxtream.core.player.PlayerController
import com.saile.sxtream.core.player.PlayerState
import com.saile.sxtream.core.player.PlayerStatus
import com.saile.sxtream.core.security.InMemorySecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import com.saile.sxtream.core.xtream.groupLiveChannels
import com.saile.sxtream.feature.onboarding.SXtreamSession
import com.saile.sxtream.mock.MockXtreamConfig
import com.saile.sxtream.mock.mockXtreamModule
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
        override fun stop() { _state.value = PlayerState() }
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
        val session = SXtreamSession(vault, CatalogStore(db), UserDataStore(db), XtreamClient(), FakeClock(), guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"))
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

    @Test
    fun `canal toca sem esperar a programação do painel`() = runBlocking {
        // Aceita a conexão e nunca responde: painel lento no pior caso.
        ServerSocket(0).use { silent ->
            val db = createDatabase(DatabaseDriverFactory().createDriver())
            val vault = InMemorySecretVault()
            vault.put("account_json", """{"server":"http://127.0.0.1:${silent.localPort}","username":"u","password":"p"}""")
            val session = SXtreamSession(vault, CatalogStore(db), UserDataStore(db), XtreamClient(), FakeClock(), guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"))
            val channel = LiveChannel("live:1", "1", "Globo", "Globo", listOf("10"), "", false, 0L, 1, "globo")
            val controller = FakePlayerController()
            val vm = PlayerViewModel(session, controller)

            val opening = launch(Dispatchers.Default) { vm.playLive(channel, listOf(channel, channel.copy(key = "live:2", id = "2"))) }
            withTimeout(5_000) { vm.ui.first { it.liveChannel != null } }
            withTimeout(5_000) { controller.state.first { it.status == PlayerStatus.READY } }
            assertEquals(1, controller.playedRequests.size)
            assertTrue(opening.isActive, "a programação ainda deveria estar carregando")
            opening.cancel()
        }
    }

    @Test
    fun `próximo episódio aparece em sequência e atravessa a temporada`() = runBlocking {
        val port = ServerSocket(0).use { it.localPort }
        val server = embeddedServer(CIO, host = "127.0.0.1", port = port) {
            mockXtreamModule(MockXtreamConfig(host = "127.0.0.1", port = port))
        }.start(wait = false)
        try {
            val db = createDatabase(DatabaseDriverFactory().createDriver())
            val session = SXtreamSession(InMemorySecretVault(), CatalogStore(db), UserDataStore(db), XtreamClient(), guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"))
            assertIs<AppResult.Ok<*>>(session.saveAccount(Account("http://127.0.0.1:$port", "teste", "teste123")))
            val series = Series("series:301", "301", "Horizonte", "Horizonte", listOf("20"), "", false, 0L, 1, "horizonte")
            val controller = FakePlayerController()
            val vm = PlayerViewModel(session, controller)

            vm.playEpisode(series, assertIs<AppResult.Ok<SeriesDetails>>(session.seriesInfo("301")).value.orderedEpisodes.first())
            assertEquals("30102", vm.ui.value.nextEpisode?.id)

            controller.seekTo(60_000L)
            vm.playNextEpisode()
            assertEquals("30102", vm.ui.value.episode?.id)
            assertEquals("30201", vm.ui.value.nextEpisode?.id)
            assertEquals(60_000L, session.userData.getProgressItem(Profile.MAIN_ID, episodeKey("30101"))?.resumeMs)

            vm.playNextEpisode()
            assertEquals("30201", vm.ui.value.episode?.id)
            assertNull(vm.ui.value.nextEpisode)
        } finally {
            server.stop(100, 500)
        }
    }

    @Test
    fun `título bloqueado só toca depois do PIN, venha de onde vier`() = runBlocking {
        val db = createDatabase(DatabaseDriverFactory().createDriver())
        val vault = InMemorySecretVault()
        vault.put("account_json", """{"server":"http://127.0.0.1:9999","username":"u","password":"p"}""")
        val session = SXtreamSession(vault, CatalogStore(db), UserDataStore(db), XtreamClient(), FakeClock(), guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"))
        session.setPin("2580")
        val movie = Movie("vod:9", "9", "Filme XXX", "Filme", listOf("9"), "", true, 0L, 1, "filme")
        val controller = FakePlayerController()
        val vm = PlayerViewModel(session, controller)

        vm.playMovie(movie, resumeMs = 5_000L)
        assertEquals("Filme", vm.ui.value.locked?.title)
        assertTrue(controller.playedRequests.isEmpty())

        vm.onPinChange("1111")
        vm.submitPin()
        assertTrue(controller.playedRequests.isEmpty())

        vm.onPinChange("2580")
        vm.submitPin()
        assertNull(vm.ui.value.locked)
        assertEquals(5_000L, controller.playedRequests.single().resumeMs)
    }

    @Test
    fun `sair do player encerra a conexão e esquece o canal`() = runBlocking {
        val db = createDatabase(DatabaseDriverFactory().createDriver())
        val vault = InMemorySecretVault()
        vault.put("account_json", """{"server":"http://127.0.0.1:9999","username":"u","password":"p"}""")
        val session = SXtreamSession(vault, CatalogStore(db), UserDataStore(db), XtreamClient(), FakeClock(), guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"))
        val channel = LiveChannel("live:1", "1", "Globo", "Globo", listOf("10"), "", false, 0L, 1, "globo")
        val controller = FakePlayerController()
        val vm = PlayerViewModel(session, controller)
        vm.playLive(channel, listOf(channel, channel.copy(key = "live:2", id = "2")))

        vm.stop()
        assertEquals(PlayerStatus.IDLE, controller.state.value.status)
        vm.zap(+1)
        assertEquals(1, controller.playedRequests.size, "atalho de canal com o player fechado não pode tocar")
    }

    @Test
    fun `trocar a qualidade mantém o canal e o próximo volta ao limite`() = runBlocking {
        val db = createDatabase(DatabaseDriverFactory().createDriver())
        val vault = InMemorySecretVault()
        vault.put("account_json", """{"server":"http://127.0.0.1:9","username":"u","password":"p"}""")
        val session = SXtreamSession(vault, CatalogStore(db), UserDataStore(db), XtreamClient(), FakeClock(), guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"))
        fun channel(id: Int, name: String) = LiveChannel("live:$id", "$id", name, name, listOf("10"), "", false, 0L, id, name.lowercase())
        val cards = groupLiveChannels(listOf(channel(1, "ESPN FHD"), channel(2, "ESPN SD"), channel(3, "Globo FHD"), channel(4, "Globo SD")))
        val controller = FakePlayerController()
        val vm = PlayerViewModel(session, controller)

        vm.playLive(cards.first(), cards)
        assertEquals(listOf("1", "2"), vm.ui.value.qualities.map { it.id })
        vm.openQualityDialog()
        vm.playQuality("2")
        assertEquals("ESPN" to "2", vm.ui.value.liveChannel?.let { it.title to it.id })
        assertEquals(false, vm.ui.value.dialogOpen)
        vm.playQuality("2")
        assertEquals(2, controller.playedRequests.size, "escolher a que já toca não recomeça o vídeo")

        vm.zap(+1)
        assertEquals("3", vm.ui.value.liveChannel?.id)
        vm.playQuality("1")
        assertEquals("3", vm.ui.value.liveChannel?.id, "transmissão de outro canal")
    }
}
