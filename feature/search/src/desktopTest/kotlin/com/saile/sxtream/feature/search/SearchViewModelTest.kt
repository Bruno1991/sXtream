package com.saile.sxtream.feature.search

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Profile
import com.saile.sxtream.core.security.InMemorySecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import com.saile.sxtream.feature.onboarding.SXtreamSession
import com.saile.sxtream.mock.MockXtreamConfig
import com.saile.sxtream.mock.mockXtreamModule
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertIs

class SearchViewModelTest {
    @Test
    fun `trocar de perfil apaga os resultados do perfil anterior`() = runBlocking {
        val port = ServerSocket(0).use { it.localPort }
        val server = embeddedServer(CIO, host = "127.0.0.1", port = port) {
            mockXtreamModule(MockXtreamConfig(host = "127.0.0.1", port = port))
        }.start(wait = false)
        try {
            val db = createDatabase(DatabaseDriverFactory().createDriver())
            val session = SXtreamSession(InMemorySecretVault(), CatalogStore(db), UserDataStore(db), XtreamClient(), guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"))
            assertIs<AppResult.Ok<*>>(session.saveAccount(Account("http://127.0.0.1:$port", "teste", "teste123")))
            assertIs<AppResult.Ok<*>>(session.loadCatalog(MediaKind.SERIES))
            val kids = assertIs<AppResult.Ok<Profile>>(session.createProfile("Infantil", AvatarId.CAT, kids = true)).value

            val vm = SearchViewModel(session)
            vm.onQueryChange("horizonte")
            withTimeout(5_000) { vm.state.first { it.visibleResults.isNotEmpty() } }

            session.selectProfile(kids.id)
            withTimeout(5_000) { vm.state.first { it.query.isEmpty() && it.visibleResults.isEmpty() } }
            Unit
        } finally {
            server.stop(100, 500)
        }
    }
}
