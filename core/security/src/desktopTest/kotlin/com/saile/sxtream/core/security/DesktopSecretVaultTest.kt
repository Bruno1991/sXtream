package com.saile.sxtream.core.security

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSecretVaultTest {

    @Test
    fun `persiste segredo cifrado com DPAPI ou AES e nunca grava texto puro em disco`() {
        val dir = Files.createTempDirectory("sxtream-vault-test").toFile()
        try {
            val secretValue = "senha-ultra-secreta-xtream-987654"
            val vault1 = DesktopSecretVault(dir)
            assertTrue(vault1.put("account_json", secretValue))
            assertEquals(secretValue, vault1.get("account_json"))

            // Verifica que o arquivo em disco não contém o segredo em texto puro
            val diskContent = dir.resolve("vault.dat").readText(Charsets.UTF_8)
            assertFalse(diskContent.contains(secretValue), "O arquivo do cofre não pode conter o segredo em texto claro!")

            // Nova instância consegue decifrar corretamente
            val vault2 = DesktopSecretVault(dir)
            assertEquals(secretValue, vault2.get("account_json"))

            // Remoção apaga o valor
            vault2.remove("account_json")
            assertNull(vault2.get("account_json"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
