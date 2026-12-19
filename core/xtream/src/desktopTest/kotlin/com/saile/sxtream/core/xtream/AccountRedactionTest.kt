package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.model.Account
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountRedactionTest {
    @Test
    fun `toString da conta não expõe a senha`() {
        val text = Account("http://painel:8080", "bruno", "segredo123").toString()
        assertFalse(text.contains("segredo123"))
        assertTrue(text.contains("painel"))
    }
}
