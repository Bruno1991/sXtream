package com.saile.sxtream.feature.home

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.security.InMemorySecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import com.saile.sxtream.feature.onboarding.SXtreamSession
import com.saile.sxtream.mock.MockXtreamConfig
import com.saile.sxtream.mock.mockXtreamModule
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs

class HomeKeepUpdatedTest {
    @Test
    fun `tela aberta troca o catálogo antigo pelo novo sem recarregar`() = runBlocking {
        val port = ServerSocket(0).use { it.localPort }
        val server = embeddedServer(CIO, host = "127.0.0.1", port = port) {
            mockXtreamModule(MockXtreamConfig(host = "127.0.0.1", port = port))
        }.start(wait = false)
        try {
            val db = createDatabase(DatabaseDriverFactory().createDriver())
            val session = SXtreamSession(InMemorySecretVault(), CatalogStore(db), UserDataStore(db), XtreamClient(), guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"))
            assertIs<AppResult.Ok<*>>(session.saveAccount(Account("http://127.0.0.1:$port", "teste", "teste123")))
            val old = LiveChannel("live:old", "old", "Canal antigo", "Canal antigo", listOf("x"), "", false, 0L, 1, "canal antigo")
            session.catalog.syncMediaItems(MediaKind.LIVE, listOf(old))

            val vm = HomeViewModel(session)
            val screen = launch {
                vm.load()
                vm.keepUpdated()
            }
            withTimeout(10_000) {
                vm.state.first { state -> state.shelves.filter { s -> s.kind == com.saile.sxtream.core.model.MediaKind.LIVE }.flatMap { s -> s.items }.isNotEmpty() && state.shelves.filter { s -> s.kind == com.saile.sxtream.core.model.MediaKind.LIVE }.flatMap { s -> s.items }.none { it.key == old.key } }
            }
            assertFalse(vm.state.value.loading)
            screen.cancel()
        } finally {
            server.stop(100, 500)
        }
    }
}
