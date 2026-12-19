package com.saile.sxtream.core.common

/** Relógio injetável para testes determinísticos de EPG, PIN, cache e HLC. */
interface AppClock {
    fun nowEpochMillis(): Long
    fun monotonicMillis(): Long
}

class SystemAppClock : AppClock {
    override fun nowEpochMillis(): Long = System.currentTimeMillis()
    override fun monotonicMillis(): Long = System.nanoTime() / 1_000_000L
}
