package com.saile.sxtream.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.AccountInfo
import com.saile.sxtream.core.xtream.DezPilaQrSession
import com.saile.sxtream.core.xtream.DezPilaQrStatus
import com.saile.sxtream.core.xtream.formatCpfCnpj
import com.saile.sxtream.core.xtream.parseBackupServers
import com.saile.sxtream.core.xtream.parseServerInput
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class OnboardingLoginMode { CPF, XTREAM, QR }

data class OnboardingUiState(
    val mode: OnboardingLoginMode = OnboardingLoginMode.CPF,
    val cpf: String = "",
    val server: String = "",
    val backupServers: String = "",
    val username: String = "",
    val password: String = "",
    val userAgent: String = "",
    val loading: Boolean = false,
    val errorMessage: String? = null,
    val connectedInfo: AccountInfo? = null,
    val qrSession: DezPilaQrSession? = null,
    val qrLoading: Boolean = false,
    val qrStatusMessage: String? = null,
)

class OnboardingViewModel(
    private val session: SXtreamSession,
) : ViewModel() {
    private val _state = MutableStateFlow(
        session.account.value?.let {
            OnboardingUiState(
                mode = OnboardingLoginMode.XTREAM,
                server = it.server,
                backupServers = it.backupServers.joinToString(", "),
                username = it.username,
                password = it.password,
                userAgent = it.userAgent,
            )
        } ?: OnboardingUiState(),
    )
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    private var qrJob: Job? = null

    fun onModeChange(mode: OnboardingLoginMode) {
        if (mode != OnboardingLoginMode.QR) stopQrSession()
        _state.update { it.copy(mode = mode, errorMessage = null) }
    }

    fun onCpfChange(value: String) {
        _state.update { it.copy(cpf = formatCpfCnpj(value), errorMessage = null) }
    }

    fun onServerChange(value: String) {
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

    fun onBackupServersChange(value: String) = _state.update { it.copy(backupServers = value, errorMessage = null) }
    fun onUsernameChange(value: String) = _state.update { it.copy(username = value, errorMessage = null) }
    fun onPasswordChange(value: String) = _state.update { it.copy(password = value, errorMessage = null) }
    fun onUserAgentChange(value: String) = _state.update { it.copy(userAgent = value, errorMessage = null) }

    fun submitCpf(
        deviceName: String = "sXtream",
        os: String = "android",
        appVersion: String = "1.1.0",
        onSuccess: () -> Unit = {},
    ) {
        val cpf = _state.value.cpf
        viewModelScope.launch {
            _state.update { it.copy(loading = true, errorMessage = null) }
            when (val res = session.loginWithCpf(cpf = cpf, deviceName = deviceName, os = os, appVersion = appVersion)) {
                is AppResult.Ok -> {
                    stopQrSession()
                    val acc = session.account.value
                    _state.update {
                        it.copy(
                            loading = false,
                            server = acc?.server.orEmpty(),
                            backupServers = acc?.backupServers.orEmpty().joinToString(", "),
                            username = acc?.username.orEmpty(),
                            connectedInfo = res.value,
                        )
                    }
                    onSuccess()
                }
                is AppResult.Err -> {
                    _state.update { it.copy(loading = false, errorMessage = res.error.message) }
                }
            }
        }
    }

    fun startQrSession(
        deviceName: String = "sXtream",
        platform: String = "androidtv",
        os: String = "android",
        appVersion: String = "1.1.0",
        onSuccess: () -> Unit = {},
    ) {
        stopQrSession()
        qrJob = viewModelScope.launch {
            _state.update { it.copy(qrLoading = true, qrStatusMessage = "Gerando código QR...", errorMessage = null) }
            val authUrl = session.resolveDezPilaAuthUrl(deviceName = deviceName, os = os, appVersion = appVersion)
            if (authUrl.isBlank()) {
                _state.update {
                    it.copy(
                        qrLoading = false,
                        qrSession = null,
                        qrStatusMessage = "Login por QR indisponível no painel no momento. Use CPF ou Usuário e senha.",
                    )
                }
                return@launch
            }
            when (val started = session.dezPilaClient.startQrLogin(authUrl, deviceName, platform, appVersion)) {
                is AppResult.Err -> {
                    _state.update { it.copy(qrLoading = false, qrSession = null, qrStatusMessage = started.error.message) }
                    return@launch
                }
                is AppResult.Ok -> {
                    val qr = started.value
                    _state.update {
                        it.copy(
                            qrLoading = false,
                            qrSession = qr,
                            qrStatusMessage = "Aguardando aprovação no celular...",
                        )
                    }
                    while (isActive) {
                        delay(qr.intervalSec * 1_000L)
                        when (val st = session.dezPilaClient.pollQrLogin(authUrl, qr.pollToken)) {
                            is AppResult.Ok -> when (val status = st.value) {
                                DezPilaQrStatus.Pending -> Unit
                                DezPilaQrStatus.Expired -> {
                                    _state.update { it.copy(qrStatusMessage = "Código expirado. Gerando novo...") }
                                    startQrSession(deviceName, platform, os, appVersion, onSuccess)
                                    return@launch
                                }
                                is DezPilaQrStatus.Approved -> {
                                    _state.update { it.copy(loading = true, qrStatusMessage = "Acesso aprovado! Conectando...") }
                                    val loginRes = session.loginWithQrCredentials(
                                        username = status.username,
                                        password = status.password,
                                        deviceName = deviceName,
                                        os = os,
                                        appVersion = appVersion,
                                    )
                                    when (loginRes) {
                                        is AppResult.Ok -> {
                                            _state.update { it.copy(loading = false, connectedInfo = loginRes.value) }
                                            onSuccess()
                                        }
                                        is AppResult.Err -> {
                                            _state.update { it.copy(loading = false, errorMessage = loginRes.error.message) }
                                        }
                                    }
                                    return@launch
                                }
                            }
                            is AppResult.Err -> {
                                _state.update { it.copy(qrStatusMessage = st.error.message) }
                            }
                        }
                    }
                }
            }
        }
    }

    fun stopQrSession() {
        qrJob?.cancel()
        qrJob = null
    }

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
        val backups = parseBackupServers(current.backupServers, parsed.server)
        val account = Account(
            server = parsed.server,
            username = user,
            password = pass,
            userAgent = current.userAgent.trim(),
            backupServers = backups,
        )
        viewModelScope.launch {
            _state.update { it.copy(loading = true, errorMessage = null) }
            when (val res = session.saveAccount(account)) {
                is AppResult.Ok -> {
                    stopQrSession()
                    _state.update { it.copy(loading = false, server = account.server, connectedInfo = res.value) }
                    onSuccess()
                }
                is AppResult.Err -> {
                    _state.update { it.copy(loading = false, errorMessage = res.error.message) }
                }
            }
        }
    }

    override fun onCleared() {
        stopQrSession()
        super.onCleared()
    }
}
