package com.saile.sxtream.core.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class RedactTest {
    @Test
    fun `oculta credenciais em query string, caminho de stream e basic auth`() {
        val apiUrl = "http://painel.exemplo:8080/player_api.php?username=joao&password=segredo123&action=get_live_streams"
        val streamUrl = "http://painel.exemplo:8080/live/joao/segredo123/42.ts"
        val authUrl = "http://joao:segredo123@painel.exemplo:8080/get.php"

        assertEquals(
            "http://painel.exemplo:8080/player_api.php?username=***&password=***&action=get_live_streams",
            redact(apiUrl),
        )
        assertEquals(
            "http://painel.exemplo:8080/live/***/***/42.ts",
            redact(streamUrl),
        )
        assertEquals(
            "http://***:***@painel.exemplo:8080/get.php",
            redact(authUrl),
        )
        assertFalse(redact("Falha ao abrir com segredo123", "segredo123").contains("segredo123"))
    }
}
