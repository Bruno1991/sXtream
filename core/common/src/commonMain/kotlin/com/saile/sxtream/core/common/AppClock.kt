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

/** Resultado tipado para operações de repositório e rede sem vazar exceções para a UI. */
sealed interface AppResult<out T> {
    data class Ok<T>(val value: T) : AppResult<T>
    data class Err(val error: AppError) : AppResult<Nothing>
}

sealed interface AppError {
    val message: String

    data class Network(override val message: String) : AppError
    data class Auth(override val message: String) : AppError
    data class Parse(override val message: String) : AppError
    data class Validation(override val message: String) : AppError
    data class Unexpected(override val message: String) : AppError
}
