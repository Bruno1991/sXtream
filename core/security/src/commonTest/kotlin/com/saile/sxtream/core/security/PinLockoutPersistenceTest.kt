package com.saile.sxtream.core.security

import com.saile.sxtream.core.common.AppClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PinLockoutPersistenceTest {
    private class FakeClock(var wall: Long, var mono: Long) : AppClock {
        override fun nowEpochMillis() = wall
        override fun monotonicMillis() = mono
    }

    @Test
    fun `reabrir o app não zera as tentativas nem a espera`() {
        val vault = InMemorySecretVault()
        val clock = FakeClock(wall = 1_000_000L, mono = 50L)
        val first = PinLockout(clock, vault)
        repeat(PinLockout.FREE_ATTEMPTS) { first.recordFailure() }
        assertEquals(PinLockout.BASE_WAIT_MS, first.remainingWaitMillis())

        // Processo novo: relógio monotônico recomeça (reboot ou processo morto).
        val restartedClock = FakeClock(wall = 1_010_000L, mono = 7L)
        val second = PinLockout(restartedClock, vault)
        assertEquals(PinLockout.BASE_WAIT_MS - 10_000L, second.remainingWaitMillis())

        // A próxima falha continua a progressão (dobra), não volta às 5 tentativas livres.
        restartedClock.mono += PinLockout.BASE_WAIT_MS
        restartedClock.wall += PinLockout.BASE_WAIT_MS
        assertEquals(PinLockout.BASE_WAIT_MS * 2, second.recordFailure())
    }

    @Test
    fun `acerto limpa o registro salvo`() {
        val vault = InMemorySecretVault()
        val clock = FakeClock(wall = 0L, mono = 0L)
        val lockout = PinLockout(clock, vault)
        repeat(3) { lockout.recordFailure() }
        lockout.recordSuccess()
        val reopened = PinLockout(clock, vault)
        repeat(PinLockout.FREE_ATTEMPTS - 1) { assertEquals(0L, reopened.recordFailure()) }
        assertTrue(reopened.remainingWaitMillis() == 0L)
    }
}
