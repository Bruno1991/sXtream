package com.saile.sxtream.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.AccountInfo
import com.saile.sxtream.core.xtream.parseServerInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OnboardingUiState(
    val server: String = "",
    val username: String = "",
    val password: String = "",
    val userAgent: String = "",
    val loading: Boolean = false,
    val errorMessage: String? = null,
    val connectedInfo: AccountInfo? = null,
)

class OnboardingViewModel(
    private val session: SXtreamSession,
) : ViewModel() {
    private val _state = MutableStateFlow(
        session.account.value?.let {
            OnboardingUiState(server = it.server, username = it.username, password = it.password, userAgent = it.userAgent)
        } ?: OnboardingUiState(),
    )
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    fun onServerChanged(value: String) {
        // Se o usuário colar um link M3U completo, extrai servidor, usuário e senha automaticamente.
        val parsed = runCatching { parseServerInput(value) }.getOrNull()
        if (parsed != null && (parsed.username.isNotBlank() || parsed.password.isNotBlank())) {
            _state.update {
                it.copy(
                    server = parsed.server,
                    username = parsed.username.ifBlank { it.username },
                    password = parsed.password.ifBlank { it.password },
                    errorMessage = null,
                )
            }
        } else {
            _state.update { it.copy(server = value, errorMessage = null) }
        }
    }

    fun onUsernameChanged(value: String) = _state.update { it.copy(username = value, errorMessage = null) }
    fun onPasswordChanged(value: String) = _state.update { it.copy(password = value, errorMessage = null) }
    fun onUserAgentChanged(value: String) = _state.update { it.copy(userAgent = value, errorMessage = null) }

    fun submit(onSuccess: () -> Unit = {}) {
        val current = _state.value
        val parsed = runCatching { parseServerInput(current.server) }.getOrElse { err ->
            _state.update { it.copy(errorMessage = err.message ?: "URL inválida.") }
            return
        }
        val user = current.username.ifBlank { parsed.username }.trim()
        val pass = current.password.ifBlank { parsed.password }
        if (user.isEmpty() || pass.isEmpty()) {
            _state.update { it.copy(errorMessage = "Preencha usuário e senha.") }
            return
        }
        val account = Account(
            server = parsed.server,
            username = user,
            password = pass,
            userAgent = current.userAgent.trim(),
        )
        viewModelScope.launch {
            _state.update { it.copy(loading = true, errorMessage = null) }
            when (val res = session.saveAccount(account)) {
                is AppResult.Ok -> {
                    _state.update { it.copy(loading = false, server = account.server, connectedInfo = res.value) }
                    onSuccess()
                }
                is AppResult.Err -> {
                    _state.update { it.copy(loading = false, errorMessage = res.error.message) }
                }
            }
        }
    }
}
