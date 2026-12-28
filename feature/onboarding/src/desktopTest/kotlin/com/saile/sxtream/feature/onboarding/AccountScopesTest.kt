package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.security.InMemorySecretVault
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class AccountScopesTest {
    private val vault = InMemorySecretVault()

    private fun scope(user: String, password: String = "segredo", server: String = "http://um", vararg backups: String) =
        AccountScopes(vault).scopeFor(Account(server, user, password, backupServers = backups.toList()))

    @Test
    fun `cada conta tem o seu nome e a primeira fica com o que já existia`() {
        assertEquals("", scope("ana"))
        assertEquals("c2", scope("bia"))
        assertEquals("c3", scope("ana", "outra", "http://outro-provedor"))
        assertEquals("", scope("ana"))
        assertEquals("c2", scope("bia"))
        assertFalse(vault.get("known_accounts_json").orEmpty().contains("segredo"))
    }

    @Test
    fun `trocar a senha ou o endereço continua sendo a mesma conta`() {
        assertEquals("", scope("ana"))
        assertEquals("c2", scope("bia"))
        assertEquals("c2", scope("bia", password = "nova"))
        assertEquals("c2", scope("bia", password = "nova", server = "http://dois/"))
        assertEquals("c2", scope("bia", "mais nova", "http://tres", "HTTP://dois"))
        assertEquals("", scope("ana"))
    }
}
