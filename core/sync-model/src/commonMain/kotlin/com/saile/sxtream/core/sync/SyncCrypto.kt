package com.saile.sxtream.core.sync

import com.saile.sxtream.core.model.Account
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Criptografia autenticada (AES-256-GCM) para troca de dados na rede local (LAN).
 * - `accountTag`: hash curto derivado de servidor + usuário + senha (identifica mesma conta sem expor credenciais).
 * - `syncKey`: chave simétrica derivada via PBKDF2-HMAC-SHA256; aparelhos com credenciais diferentes
 *   não conseguem decifrar nem autenticar os pacotes.
 */
object SyncCrypto {
    private const val TAG_SALT = "sxtream-lan-tag-v1|"
    private const val KEY_SALT = "sxtream-lan-key-v1"
    private const val PBKDF2_ITERATIONS = 60_000
    private const val KEY_BITS = 256
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private val random = SecureRandom()

    fun accountTag(account: Account): String {
        val material = "$TAG_SALT${canonicalSeed(account)}"
        val digest = MessageDigest.getInstance("SHA-256").digest(material.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    fun deriveKey(account: Account): SecretKey {
        val spec = PBEKeySpec(
            canonicalSeed(account).toCharArray(),
            KEY_SALT.toByteArray(Charsets.UTF_8),
            PBKDF2_ITERATIONS,
            KEY_BITS,
        )
        val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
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
