package com.saile.sxtream.core.security

import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.common.SystemAppClock
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Gerenciador de PIN com PBKDF2-SHA256 (150.000 iterações, sal aleatório de 16 bytes)
 * e bloqueio progressivo por relógio monotônico (30 s após 5 falhas, dobrando até 15 min).
 */
object PinHasher {
    private const val ITERATIONS = 150_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private val random = SecureRandom()

    /** Retorna null se o PIN for válido, ou mensagem de erro explicativa se inválido. */
    fun validatePin(pin: String): String? {
        if (pin.length !in 4..6 || !pin.all(Char::isDigit)) {
            return "O PIN deve ter de 4 a 6 números."
        }
        if (pin.toSet().size == 1) {
            return "O PIN não pode ter todos os dígitos iguais."
        }
        val ascending = (1 until pin.length).all { pin[it] - pin[it - 1] == 1 }
        val descending = (1 until pin.length).all { pin[it] - pin[it - 1] == -1 }
        if (ascending || descending) {
            return "O PIN não pode ser uma sequência numérica."
        }
        return null
    }

    fun hash(pin: String): String {
        require(validatePin(pin) == null) { validatePin(pin) ?: "PIN inválido." }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val derived = pbkdf2(pin, salt, ITERATIONS)
        val enc = Base64.getEncoder()
        return "pbkdf2_sha256\$$ITERATIONS\$${enc.encodeToString(salt)}\$${enc.encodeToString(derived)}"
    }

    fun verify(pin: String, storedHash: String): Boolean {
        val parts = storedHash.split('$')
        if (parts.size != 4 || parts[0] != "pbkdf2_sha256") return false
        val iterations = parts[1].toIntOrNull()?.takeIf { it >= 10_000 } ?: return false
        val dec = Base64.getDecoder()
        val salt = runCatching { dec.decode(parts[2]) }.getOrNull() ?: return false
        val expected = runCatching { dec.decode(parts[3]) }.getOrNull() ?: return false
        val actual = pbkdf2(pin, salt, iterations)
        return MessageDigest.isEqual(actual, expected)
    }

    private fun pbkdf2(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}

/** Controle de tentativas de PIN usando relógio monotônico (adiantar o relógio do aparelho não encurta a espera). */
class PinLockout(
    private val clock: AppClock = SystemAppClock(),
) {
    private var failures = 0
    private var lockedUntilMonotonic = 0L

    fun remainingWaitMillis(): Long {
        val diff = lockedUntilMonotonic - clock.monotonicMillis()
        return if (diff > 0L) diff else 0L
    }

    fun recordFailure(): Long {
        failures++
        if (failures < FREE_ATTEMPTS) return 0L
        val exponent = (failures - FREE_ATTEMPTS).coerceAtMost(6)
        val wait = (BASE_WAIT_MS * (1L shl exponent)).coerceAtMost(MAX_WAIT_MS)
        lockedUntilMonotonic = clock.monotonicMillis() + wait
        return wait
    }

    fun recordSuccess() {
        failures = 0
        lockedUntilMonotonic = 0L
    }

    companion object {
        const val FREE_ATTEMPTS = 5
        const val BASE_WAIT_MS = 30_000L
        const val MAX_WAIT_MS = 15 * 60_000L
    }
}
