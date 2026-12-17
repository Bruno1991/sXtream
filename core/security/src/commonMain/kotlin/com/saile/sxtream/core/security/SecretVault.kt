package com.saile.sxtream.core.security

/** Cofre de segredos (usuário, senha Xtream, chaves de sincronismo). */
interface SecretVault {
    fun get(key: String): String?
    fun put(key: String, value: String): Boolean
    fun remove(key: String)
}

/** Implementação em memória para testes determinísticos. */
class InMemorySecretVault : SecretVault {
    private val map = LinkedHashMap<String, String>()
    override fun get(key: String): String? = map[key]
    override fun put(key: String, value: String): Boolean {
        map[key] = value
        return true
    }
    override fun remove(key: String) {
        map.remove(key)
    }
}
