package com.saile.sxtream.core.security

import java.security.NoSuchAlgorithmException
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** PBKDF2-HMAC-SHA256 com saída de 32 bytes. */
object Pbkdf2 {
    fun sha256(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val factory = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        } catch (_: NoSuchAlgorithmException) {
            // Só existe do Android 8 em diante; Fire Stick e TV box antigos são Android 6 e 7.
            return manual(password, salt, iterations)
        }
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        return try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** RFC 8018 com um bloco só, que é o tamanho da saída do SHA-256. */
    internal fun manual(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(password.encodeToByteArray(), "HmacSHA256")) }
        var block = mac.doFinal(salt + byteArrayOf(0, 0, 0, 1))
        val result = block.copyOf()
        repeat(iterations - 1) {
            block = mac.doFinal(block)
            for (i in result.indices) result[i] = (result[i].toInt() xor block[i].toInt()).toByte()
        }
        return result
    }
}
