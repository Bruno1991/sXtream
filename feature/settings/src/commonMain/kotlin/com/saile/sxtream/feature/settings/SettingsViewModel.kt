package com.saile.sxtream.feature.settings

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.AccountInfo
import com.saile.sxtream.core.model.DisplayPrefs
import com.saile.sxtream.core.model.LiveFormat
import com.saile.sxtream.core.model.LiveMaxQuality
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Profile
import com.saile.sxtream.core.model.SortOrder
import com.saile.sxtream.core.model.UserAgentPreset
import com.saile.sxtream.core.model.ViewMode
import com.saile.sxtream.core.parental.ParentalConfig
import com.saile.sxtream.core.xtream.normalizeServerUrl
import com.saile.sxtream.core.xtream.parseBackupServers
import com.saile.sxtream.core.xtream.parseServerInput
import com.saile.sxtream.feature.onboarding.SXtreamSession
import com.saile.sxtream.feature.sync.LanSyncController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PinDialogMode { NONE, CREATE, VERIFY }

/** Seletor de arquivos que a tela deve abrir para o backup dos favoritos. */
enum class BackupRequest { SAVE, OPEN }

const val BACKUP_FILE_NAME = "sxtream_favoritos.json"

data class SettingsUiState(
    val profiles: List<Profile> = emptyList(),
    val activeProfile: Profile = Profile.MAIN,
    val server: String = "",
    val backupServers: String = "",
    val username: String = "",
    val password: String = "",
    val userAgent: String = UserAgentPreset.DEFAULT_UA,
    val accountInfo: AccountInfo? = null,
    val prefs: DisplayPrefs = DisplayPrefs(),
    val parental: ParentalConfig = ParentalConfig(),
    val parentalUnlocked: Boolean = false,
    val advancedExpanded: Boolean = false,
    val testing: Boolean = false,
    val syncingLan: Boolean = false,
    val refreshingCatalog: Boolean = false,
    val syncStatus: String? = null,
    val refreshingGuide: Boolean = false,
    val guideStatus: String = "",
    val backupRequest: BackupRequest? = null,
    val backupStatus: String? = null,
    val feedback: String? = null,
    val error: String? = null,
    val pinDialogMode: PinDialogMode = PinDialogMode.NONE,
    val pinInput: String = "",
)

class SettingsViewModel(
    private val session: SXtreamSession,
    private val lanSync: LanSyncController? = null,
) {
    /** Downloads e sincronização seguem até o fim mesmo se a pessoa trocar de aba. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(buildSnapshot())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private fun buildSnapshot(): SettingsUiState {
        val acc = session.account.value
        return SettingsUiState(
            profiles = session.profiles.value,
            activeProfile = session.activeProfile.value,
            server = acc?.server.orEmpty(),
            backupServers = acc?.backupServers.orEmpty().joinToString(", "),
            username = acc?.username.orEmpty(),
            password = acc?.password.orEmpty(),
            userAgent = acc?.effectiveUserAgent ?: UserAgentPreset.DEFAULT_UA,
            accountInfo = session.accountInfo.value,
            prefs = session.prefs.value,
            parental = session.parental.value,
            parentalUnlocked = session.parentalPolicy.isTemporarilyUnlocked(),
            guideStatus = guideStatus(),
        )
    }

    fun refresh() {
        val snap = buildSnapshot()
        _state.update {
            snap.copy(
                advancedExpanded = it.advancedExpanded && !advancedLocked(),
                feedback = it.feedback,
                refreshingCatalog = it.refreshingCatalog,
                syncingLan = it.syncingLan,
                syncStatus = it.syncStatus,
                refreshingGuide = it.refreshingGuide,
                backupRequest = it.backupRequest,
                backupStatus = it.backupStatus,
            )
        }
    }

    fun onServerChange(value: String) {
        val parsed = runCatching { parseServerInput(value) }.getOrNull()
        if (parsed != null && parsed.username.isNotBlank() && parsed.password.isNotBlank()) {
            _state.update {
                it.copy(
                    server = parsed.server,
                    username = parsed.username,
                    password = parsed.password,
                    feedback = "Credenciais preenchidas a partir do link M3U.",
                    error = null,
                )
            }
        } else {
            _state.update { it.copy(server = value, error = null) }
        }
    }

    fun onBackupServersChange(value: String) = _state.update { it.copy(backupServers = value, error = null) }
    fun onUsernameChange(value: String) = _state.update { it.copy(username = value, error = null) }
    fun onPasswordChange(value: String) = _state.update { it.copy(password = value, error = null) }

    fun onUserAgentPresetChange(preset: UserAgentPreset) =
        _state.update { it.copy(userAgent = preset.value, error = null) }

    fun onUserAgentChange(value: String) =
        _state.update { it.copy(userAgent = value, error = null) }

    private fun advancedLocked(): Boolean = session.parental.value.protectSettings && session.needsPin()

    fun toggleAdvanced() {
        if (!_state.value.advancedExpanded && advancedLocked()) {
            openVerifyPinDialog()
            return
        }
        _state.update { it.copy(advancedExpanded = !it.advancedExpanded, error = null) }
    }

    suspend fun testAndSaveAccount(): Boolean {
        val cur = _state.value
        if (cur.server.isBlank() || cur.username.isBlank() || cur.password.isBlank()) {
            _state.update { it.copy(error = "Preencha servidor, usuário e senha.") }
            return false
        }
        _state.update { it.copy(testing = true, error = null, feedback = null) }
        val normalizedServer = normalizeServerUrl(cur.server).ifEmpty { cur.server.trim() }
        val backups = parseBackupServers(cur.backupServers, normalizedServer)
        val account = Account(
            server = normalizedServer,
            username = cur.username.trim(),
            password = cur.password,
            userAgent = cur.userAgent.trim(),
            backupServers = backups,
            panelCode = session.account.value?.panelCode.orEmpty(),
        )
        return when (val res = session.saveAccount(account)) {
            is AppResult.Ok -> {
                _state.update {
                    it.copy(
                        testing = false,
                        accountInfo = res.value,
                        feedback = "Conexão validada e dados salvos.",
                        error = null,
                    )
                }
                true
            }
            is AppResult.Err -> {
                _state.update { it.copy(testing = false, error = res.error.message, feedback = null) }
                false
            }
        }
    }

    suspend fun logout() {
        session.logout()
        _state.value = buildSnapshot().copy(feedback = "Conta desconectada.")
    }

    fun setLiveFormat(format: LiveFormat) {
        val updated = session.updatePrefs { it.copy(liveFormat = format) }
        _state.update { it.copy(prefs = updated) }
    }

    fun setDefaultViewMode(mode: ViewMode) {
        val updated = session.updatePrefs { it.copy(liveViewMode = mode, vodViewMode = mode, seriesViewMode = mode) }
        _state.update { it.copy(prefs = updated) }
    }

    fun setSortOrder(order: SortOrder) {
        val updated = session.updatePrefs { it.copy(sortOrder = order) }
        _state.update { it.copy(prefs = updated) }
    }

    fun setLiveMaxQuality(quality: LiveMaxQuality) {
        val updated = session.updatePrefs { it.copy(liveMaxQuality = quality) }
        _state.update { it.copy(prefs = updated) }
    }

    fun setLiveBandwidth(mbps: Int) {
        val updated = session.updatePrefs { it.copy(liveBandwidthMbps = mbps) }
        _state.update { it.copy(prefs = updated) }
    }

    // ---------- Guia de programação ----------

    private fun guideStatus(): String {
        if (!session.prefs.value.guideEnabled) return "Guia completo desligado: a programação vem do painel, canal por canal."
        val updated = session.guide.updatedAtMillis() ?: return "Guia completo ainda não baixado. Sozinho, ele só baixa no Wi-Fi."
        return "Guia atualizado em ${SimpleDateFormat("dd/MM 'às' HH:mm", Locale.ROOT).format(Date(updated))}."
    }

    fun setGuideEnabled(enabled: Boolean) {
        session.setGuideEnabled(enabled)
        _state.update { it.copy(prefs = session.prefs.value, guideStatus = guideStatus()) }
    }

    fun setGuideHours(hours: Int) {
        val updated = session.updatePrefs { it.copy(guideHours = hours) }
        _state.update { it.copy(prefs = updated) }
    }

    fun refreshGuideNow() {
        _state.update { it.copy(refreshingGuide = true) }
        scope.launch {
            val failure = session.refreshGuide() as? AppResult.Err
            _state.update { it.copy(refreshingGuide = false, guideStatus = failure?.error?.message ?: guideStatus()) }
        }
    }

    // ---------- Backup dos favoritos em arquivo ----------

    fun requestBackup(request: BackupRequest) = withPin {
        _state.update { it.copy(backupRequest = request, backupStatus = null) }
    }

    /** A tela abriu o seletor; [opened] é falso se o aparelho não tem um (comum em Fire Stick). */
    fun onBackupPicker(opened: Boolean) = _state.update {
        it.copy(
            backupRequest = null,
            backupStatus = if (opened) null else "Este aparelho não tem seletor de arquivos. Use Sincronizar na rede local.",
        )
    }

    /** Texto do arquivo, ou `null` se não há o que gravar. */
    suspend fun backupContent(): String? = (session.exportFavorites() as? AppResult.Ok)?.value

    fun onBackupSaved(saved: Boolean) = _state.update {
        it.copy(backupStatus = if (saved) "Backup dos favoritos salvo." else "Não foi possível salvar o backup.")
    }

    suspend fun restoreBackup(content: String?) {
        val message = when (val res = content?.let { session.importFavorites(it) }) {
            null -> "Não foi possível ler o arquivo."
            is AppResult.Err -> res.error.message
            is AppResult.Ok -> if (res.value == 0) "Os favoritos do arquivo já estavam aqui." else "${res.value} favorito(s) restaurado(s)."
        }
        _state.update { it.copy(backupStatus = message, profiles = session.profiles.value) }
    }

    // ---------- Controle Parental ----------

    /** O que fazer depois que o PIN atual for confirmado. */
    private var afterPin: (() -> Unit)? = null

    /** Com PIN definido, trocar o PIN ou afrouxar o bloqueio exige digitá-lo antes. */
    private fun withPin(action: () -> Unit) {
        if (!session.needsPin()) return action()
        openVerifyPinDialog()
        afterPin = action
    }

    fun openCreatePinDialog() = withPin(::showCreatePinDialog)

    private fun showCreatePinDialog() = _state.update { it.copy(pinDialogMode = PinDialogMode.CREATE, pinInput = "", error = null) }

    fun openVerifyPinDialog() {
        afterPin = null
        _state.update { it.copy(pinDialogMode = PinDialogMode.VERIFY, pinInput = "", error = null) }
    }

    fun dismissPinDialog() {
        afterPin = null
        _state.update { it.copy(pinDialogMode = PinDialogMode.NONE, pinInput = "", error = null) }
    }

    fun onPinInputChange(value: String) {
        _state.update { it.copy(pinInput = value.filter { ch -> ch.isDigit() }.take(8), error = null) }
    }

    suspend fun submitPinDialog() {
        val cur = _state.value
        when (cur.pinDialogMode) {
            PinDialogMode.CREATE -> {
                val err = session.setPin(cur.pinInput)
                if (err != null) {
                    _state.update { it.copy(error = err) }
                } else {
                    _state.update {
                        it.copy(
                            parental = session.parental.value,
                            parentalUnlocked = false,
                            pinDialogMode = PinDialogMode.NONE,
                            pinInput = "",
                            feedback = "PIN parental configurado.",
                            error = null,
                        )
                    }
                }
            }
            PinDialogMode.VERIFY -> {
                when (val res = session.verifyPin(cur.pinInput)) {
                    is AppResult.Ok -> {
                        _state.update {
                            it.copy(
                                parentalUnlocked = true,
                                advancedExpanded = true,
                                pinDialogMode = PinDialogMode.NONE,
                                pinInput = "",
                                feedback = "Controle parental desbloqueado temporariamente.",
                                error = null,
                            )
                        }
                        afterPin?.invoke()
                        afterPin = null
                    }
                    is AppResult.Err -> _state.update { it.copy(error = res.error.message, pinInput = "") }
                }
            }
            PinDialogMode.NONE -> Unit
        }
    }

    fun updateParental(transform: (ParentalConfig) -> ParentalConfig) = withPin {
        val next = transform(session.parental.value)
        session.saveParental(next)
        _state.update { it.copy(parental = next, parentalUnlocked = session.parentalPolicy.isTemporarilyUnlocked()) }
    }

    fun lockParentalNow() {
        session.parentalPolicy.lockNow()
        _state.update { it.copy(parentalUnlocked = false, feedback = "Controle parental bloqueado.") }
    }

    // ---------- Sincronização em rede local (LAN) ----------

    fun syncLanNow() {
        val sync = lanSync ?: run {
            _state.update { it.copy(syncStatus = "Sincronização LAN indisponível neste ambiente.") }
            return
        }
        _state.update { it.copy(syncingLan = true, syncStatus = "Procurando aparelhos na rede local...") }
        scope.launch {
            val report = sync.syncNow()
            _state.update {
                it.copy(
                    syncingLan = false,
                    syncStatus = report.message,
                    profiles = session.profiles.value,
                    activeProfile = session.activeProfile.value,
                )
            }
        }
    }

    // ---------- Privacidade ----------

    fun clearHistory() {
        session.userData.clearProgress(session.activeProfile.value.id)
        _state.update { it.copy(feedback = "Histórico do perfil atual limpo.") }
    }

    fun clearFavorites() {
        session.userData.clearFavorites(session.activeProfile.value.id, session.clock.nowEpochMillis())
        _state.update { it.copy(feedback = "Favoritos do perfil atual limpos.") }
    }

    /** Confere os três catálogos agora, em qualquer tipo de rede. */
    fun refreshCatalogNow() {
        _state.update { it.copy(refreshingCatalog = true, feedback = null, error = null) }
        scope.launch {
            val failure = MediaKind.entries.map { session.openCatalog(it, forceRefresh = true) }
                .filterIsInstance<AppResult.Err>().firstOrNull()
            _state.update {
                it.copy(
                    refreshingCatalog = false,
                    feedback = if (failure == null) "Catálogo atualizado." else null,
                    error = failure?.error?.message,
                )
            }
        }
    }

    /** Vencimento e conexões vêm do servidor; a sessão não os guarda entre uma abertura e outra. */
    suspend fun refreshAccountInfo() {
        session.refreshAccountInfo()
        _state.update { it.copy(accountInfo = session.accountInfo.value) }
    }

    suspend fun clearCatalogCache() {
        session.clearCatalog()
        _state.update { it.copy(feedback = "Cache do catálogo limpo.") }
    }
}
