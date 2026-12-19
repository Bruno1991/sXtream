package com.saile.sxtream.core.sync

import com.saile.sxtream.core.model.Account
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Criptografia autenticada (AES-256-GCM) para troca de dados na rede local (LAN), protocolo v2.
 *
 * Limitação conhecida: a chave ainda é derivada da conta Xtream (a especificação pede chave de grupo aleatória com
 * pareamento ECDH/SAS; ver docs/REVISAO-2026-12-19.md). Para reduzir o risco até lá:
 * - PBKDF2-HMAC-SHA256 com 210 mil iterações e sal por conta (servidor + usuário), sem tabela pré-calculada global;
 * - a tag de descoberta é um HMAC sobre a chave derivada, então testar uma senha a partir de um pacote UDP custa
 *   o PBKDF2 inteiro (na 1.0.x era um SHA-256 de uma passada da senha, enviado em broadcast).
 */
object SyncCrypto {
    private const val TAG_LABEL = "sxtream-lan-tag-v2"
    private const val KEY_SALT_PREFIX = "sxtream-lan-key-v2|"
    private const val PBKDF2_ITERATIONS = 210_000
    private const val KEY_BITS = 256
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private val random = SecureRandom()

    // O PBKDF2 custa ~0,5 s numa TV box: calcula uma vez por conta e reaproveita (tag é pedida a cada pacote UDP).
    private var cachedSeed: String? = null
    private var cachedKey: SecretKey? = null

    fun accountTag(account: Account): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(deriveKey(account).encoded, "HmacSHA256"))
        return mac.doFinal(TAG_LABEL.toByteArray(Charsets.UTF_8)).take(8).joinToString("") { "%02x".format(it) }
    }

    @Synchronized
    fun deriveKey(account: Account): SecretKey {
        val seed = canonicalSeed(account)
        if (seed == cachedSeed) cachedKey?.let { return it }
        val salt = "$KEY_SALT_PREFIX${account.server.trim().trimEnd('/').lowercase()}|${account.username.trim()}"
        val spec = PBEKeySpec(seed.toCharArray(), salt.toByteArray(Charsets.UTF_8), PBKDF2_ITERATIONS, KEY_BITS)
        val raw = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return SecretKeySpec(raw, "AES").also {
            cachedSeed = seed
            cachedKey = it
        }
    }

    fun encrypt(plainText: ByteArray, key: SecretKey, aad: String): ByteArray {
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
        val ct = cipher.doFinal(plainText)
        val out = ByteArray(iv.size + ct.size)
        System.arraycopy(iv, 0, out, 0, iv.size)
        System.arraycopy(ct, 0, out, iv.size, ct.size)
        return out
    }

    fun decrypt(payload: ByteArray, key: SecretKey, aad: String): ByteArray? {
        if (payload.size <= IV_BYTES + 16) return null
        return runCatching {
            val iv = payload.copyOfRange(0, IV_BYTES)
            val ct = payload.copyOfRange(IV_BYTES, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
            cipher.doFinal(ct)
        }.getOrNull()
    }

    private fun canonicalSeed(account: Account): String =
        "${account.server.trim().trimEnd('/').lowercase()}|${account.username.trim()}|${account.password}"
}
