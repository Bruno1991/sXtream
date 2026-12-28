package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.security.SecretVault
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/**
 * Contas já usadas neste aparelho e o nome curto que separa os favoritos de cada uma (`UserDataStore.accountScope`).
 * Fica no cofre criptografado, sem a senha em texto. Mesma regra do add-on do Kodi (`persistence/database.py`).
 */
internal class AccountScopes(private val vault: SecretVault) {
    @Serializable
    private data class Known(val scope: String, val username: String, val passwordHash: String, val servers: List<String>)

    private val json = Json { ignoreUnknownKeys = true }

    /** Mesma conta: o mesmo usuário e, além dele, a mesma senha ou um endereço em comum. */
    @Synchronized
    fun scopeFor(account: Account): String {
        val known = load()
        val username = account.username.trim()
        val hash = sha256("sxtream|$username|${account.password}")
        val servers = account.allServers().map { it.lowercase() }
        val sameUser = known.filter { it.username == username }
        val match = sameUser.firstOrNull { it.passwordHash == hash } ?: sameUser.firstOrNull { it.servers.any(servers::contains) }
        val scope = match?.scope ?: if (known.isEmpty()) "" else "c${known.size + 1}"
        val current = Known(scope, username, hash, servers)
        if (match != current) vault.put(KEY, json.encodeToString(known.filter { it.scope != scope } + current))
        return scope
    }

    private fun load(): List<Known> =
        vault.get(KEY)?.let { runCatching { json.decodeFromString<List<Known>>(it) }.getOrNull() }.orEmpty()

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val KEY = "known_accounts_json"
    }
}
