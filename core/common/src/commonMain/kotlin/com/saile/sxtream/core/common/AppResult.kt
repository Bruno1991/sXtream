package com.saile.sxtream.core.common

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
