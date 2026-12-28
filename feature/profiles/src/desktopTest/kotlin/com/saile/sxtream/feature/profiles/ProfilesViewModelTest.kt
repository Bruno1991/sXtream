package com.saile.sxtream.feature.profiles

import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.core.model.Profile
import com.saile.sxtream.core.security.InMemorySecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ProfilesViewModelTest {

    private class FakeClock(var now: Long = 1_700_000_000_000L) : AppClock {
        override fun nowEpochMillis(): Long = now
        override fun monotonicMillis(): Long = now
    }

    private fun createSession(): SXtreamSession {
        val db = createDatabase(DatabaseDriverFactory().createDriver())
        return SXtreamSession(
            vault = InMemorySecretVault(),
            catalog = CatalogStore(db),
            userData = UserDataStore(db),
            client = XtreamClient(),
            clock = FakeClock(),
            guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"),
        )
    }

    @Test
    fun `criar editar e excluir perfil respeitando limite e protecao de PIN`() = runBlocking {
        val session = createSession()
        val vm = ProfilesViewModel(session)

        assertEquals(1, vm.state.value.profiles.size)
        assertEquals(Profile.MAIN_ID, vm.state.value.activeProfile.id)

        // Sem PIN, entra direto no modo de gerenciamento
        vm.requestManage()
        assertTrue(vm.state.value.managing)

        // Cria perfil infantil
        vm.startCreate()
        vm.onFormNameChange("Kids")
        vm.onFormAvatarChange(AvatarId.DINOSAUR)
        vm.onFormKidsChange(true)
        assertTrue(vm.saveForm())
        assertEquals(2, vm.state.value.profiles.size)

        val kids = vm.state.value.profiles.first { it.name == "Kids" }
        assertTrue(kids.kids)
        assertEquals(AvatarId.DINOSAUR, kids.avatar)

        // Seleciona o perfil infantil
        vm.selectProfile(kids.id)
        assertEquals(kids.id, vm.state.value.activeProfile.id)

        // Configura PIN parental -> sair e tentar gerenciar exige PIN
        vm.exitManage()
        session.setPin("2580")
        vm.refresh()
        assertTrue(vm.state.value.hasPin)

        vm.requestManage()
        assertFalse(vm.state.value.managing)
        assertTrue(vm.state.value.pinPromptVisible)

        // PIN errado mantém bloqueado
        vm.onPinChange("9999")
        vm.submitPin()
        assertFalse(vm.state.value.managing)
        assertNotNull(vm.state.value.error)

        // PIN correto libera gerenciamento
        vm.onPinChange("2580")
        vm.submitPin()
        assertTrue(vm.state.value.managing)
        assertFalse(vm.state.value.pinPromptVisible)

        // Excluir perfil infantil volta ao principal
        vm.deleteProfile(kids.id)
        assertEquals(1, vm.state.value.profiles.size)
        assertEquals(Profile.MAIN_ID, vm.state.value.activeProfile.id)
    }

    @Test
    fun `sair do perfil infantil pede o PIN`() = runBlocking {
        val session = createSession()
        val kids = assertIs<AppResult.Ok<Profile>>(session.createProfile("Kids", AvatarId.CAT, kids = true)).value
        val vm = ProfilesViewModel(session)
        session.setPin("2580")

        assertTrue(vm.selectProfile(kids.id), "entrar no infantil é livre")
        assertFalse(vm.selectProfile(Profile.MAIN_ID))
        assertTrue(vm.state.value.pinPromptVisible)
        assertEquals(kids.id, session.activeProfile.value.id)

        vm.onPinChange("9999")
        assertFalse(vm.submitPin())
        assertEquals(kids.id, session.activeProfile.value.id)

        vm.onPinChange("2580")
        assertTrue(vm.submitPin())
        assertEquals(Profile.MAIN_ID, session.activeProfile.value.id)
        assertFalse(vm.state.value.managing, "o PIN era só para trocar de perfil")
    }
}
