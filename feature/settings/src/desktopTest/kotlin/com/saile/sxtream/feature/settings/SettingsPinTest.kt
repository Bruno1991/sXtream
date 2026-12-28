package com.saile.sxtream.feature.settings

import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.security.InMemorySecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsPinTest {
    private val session = createDatabase(DatabaseDriverFactory().createDriver()).let { db ->
        SXtreamSession(InMemorySecretVault(), CatalogStore(db), UserDataStore(db), XtreamClient(), guideSource = GuideSource(claroUrl = "http://127.0.0.1:9"))
    }

    @Test
    fun `sem o PIN atual ninguém troca o PIN nem desliga o bloqueio`() = runBlocking {
        val vm = SettingsViewModel(session)
        session.setPin("2580")
        val hash = session.parental.value.pinHash

        vm.openCreatePinDialog()
        assertEquals(PinDialogMode.VERIFY, vm.state.value.pinDialogMode)
        vm.onPinInputChange("7391")
        vm.submitPinDialog()
        assertEquals(hash, session.parental.value.pinHash)
        vm.dismissPinDialog()

        vm.updateParental { it.copy(lockAdult = false) }
        assertTrue(session.parental.value.lockAdult)
        assertEquals(PinDialogMode.VERIFY, vm.state.value.pinDialogMode)

        vm.onPinInputChange("2580")
        vm.submitPinDialog()
        assertFalse(session.parental.value.lockAdult, "a mudança pedida vale depois do PIN")

        vm.openCreatePinDialog()
        assertEquals(PinDialogMode.CREATE, vm.state.value.pinDialogMode)
    }
}
