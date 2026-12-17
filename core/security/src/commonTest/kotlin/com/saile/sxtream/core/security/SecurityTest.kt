package com.saile.sxtream.core.security

import com.saile.sxtream.core.common.AppClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SecurityTest {
    @Test
    fun `validatePin recusa fracos e aceita fortes com PBKDF2 verificado`() {
        assertNotNull(PinHasher.validatePin("123"))
        assertNotNull(PinHasher.validatePin("1111"))
        assertNotNull(PinHasher.validatePin("1234"))
        assertNotNull(PinHasher.validatePin("654321"))
        assertNull(PinHasher.validatePin("2580"))

        val hashed = PinHasher.hash("2580")
        assertTrue(hashed.startsWith("pbkdf2_sha256\$150000\$"))
        assertTrue(PinHasher.verify("2580", hashed))
        assertFalse(PinHasher.verify("2581", hashed))
    }

    @Test
    fun `lockout progressivo usa relogio monotonico e nao encurta ao adiantar hora do aparelho`() {
        var wall = 1_700_000_000_000L
        var mono = 10_000L
        val clock = object : AppClock {
            override fun nowEpochMillis() = wall
            override fun monotonicMillis() = mono
        }
        val lockout = PinLockout(clock)

        repeat(4) { assertEquals(0L, lockout.recordFailure()) }
        assertEquals(30_000L, lockout.recordFailure()) // 5ª falha → 30 s
        wall += 3_600_000L // adiantar relógio de parede em 1h não reduz bloqueio!
        assertEquals(30_000L, lockout.remainingWaitMillis())

        mono += 10_000L
        assertEquals(20_000L, lockout.remainingWaitMillis())

        assertEquals(60_000L, lockout.recordFailure()) // 6ª falha → 60 s
        lockout.recordSuccess()
        assertEquals(0L, lockout.remainingWaitMillis())
    }
}
