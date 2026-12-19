package com.saile.sxtream.feature.profiles

import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.core.model.Profile
import com.saile.sxtream.feature.onboarding.SXtreamSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ProfilesUiState(
    val profiles: List<Profile> = emptyList(),
    val activeProfile: Profile = Profile.MAIN,
    val managing: Boolean = false,
    val editingProfile: Profile? = null,
    val creatingNew: Boolean = false,
    val formName: String = "",
    val formAvatar: AvatarId = AvatarId.ASTRONAUT,
    val formKids: Boolean = false,
    val pinPromptVisible: Boolean = false,
    val pinInput: String = "",
    val error: String? = null,
    val hasPin: Boolean = false,
) {
    val canAddMore: Boolean get() = profiles.size < Profile.MAX_PROFILES
}

class ProfilesViewModel(
    private val session: SXtreamSession,
) {
    private val _state = MutableStateFlow(
        ProfilesUiState(
            profiles = session.profiles.value,
            activeProfile = session.activeProfile.value,
            hasPin = session.parental.value.pinHash != null,
        ),
    )
    val state: StateFlow<ProfilesUiState> = _state.asStateFlow()

    fun refresh() {
        _state.update {
            it.copy(
                profiles = session.profiles.value,
                activeProfile = session.activeProfile.value,
                hasPin = session.parental.value.pinHash != null,
            )
        }
    }

    /** Perfil que espera o PIN para ser aberto; `null` quando o PIN é para gerenciar perfis. */
    private var waitingForPin: String? = null

    /** Sair de um perfil infantil exige o PIN, quando há um. Devolve se o perfil já pode ser aberto. */
    fun selectProfile(profileId: String): Boolean {
        val target = session.profiles.value.firstOrNull { it.id == profileId } ?: return false
        if (session.activeProfile.value.kids && !target.kids && session.needsPin()) {
            waitingForPin = profileId
            _state.update { it.copy(pinPromptVisible = true, pinInput = "", error = null) }
            return false
        }
        session.selectProfile(profileId)
        refresh()
        return true
    }

    fun requestManage() {
        if (session.needsPin()) {
            waitingForPin = null
            _state.update { it.copy(pinPromptVisible = true, pinInput = "", error = null) }
        } else {
            _state.update { it.copy(managing = !it.managing, creatingNew = false, editingProfile = null, error = null) }
        }
    }

    fun onPinChange(value: String) {
        val filtered = value.filter { it.isDigit() }.take(8)
        _state.update { it.copy(pinInput = filtered, error = null) }
    }

    /** Devolve se o PIN liberou um perfil, que a tela deve abrir. */
    suspend fun submitPin(): Boolean {
        val profileId = waitingForPin
        return when (val res = session.verifyPin(_state.value.pinInput)) {
            is AppResult.Ok -> {
                waitingForPin = null
                _state.update { it.copy(pinPromptVisible = false, pinInput = "", managing = profileId == null, error = null) }
                profileId != null && selectProfile(profileId)
            }
            is AppResult.Err -> {
                _state.update { it.copy(error = res.error.message, pinInput = "") }
                false
            }
        }
    }

    fun dismissPin() {
        _state.update { it.copy(pinPromptVisible = false, pinInput = "", error = null) }
    }

    fun startCreate() {
        if (!_state.value.canAddMore) {
            _state.update { it.copy(error = "Limite de ${Profile.MAX_PROFILES} perfis atingido.") }
            return
        }
        val usedAvatars = _state.value.profiles.map { it.avatar }.toSet()
        val suggested = AvatarId.entries.firstOrNull { it !in usedAvatars } ?: AvatarId.ASTRONAUT
        _state.update {
            it.copy(
                creatingNew = true,
                editingProfile = null,
                formName = "",
                formAvatar = suggested,
                formKids = false,
                error = null,
            )
        }
    }

    fun startEdit(profile: Profile) {
        _state.update {
            it.copy(
                creatingNew = false,
                editingProfile = profile,
                formName = profile.name,
                formAvatar = profile.avatar,
                formKids = profile.kids,
                error = null,
            )
        }
    }

    fun onFormNameChange(value: String) {
        _state.update { it.copy(formName = value.take(24), error = null) }
    }

    fun onFormAvatarChange(avatar: AvatarId) {
        _state.update { it.copy(formAvatar = avatar) }
    }

    fun onFormKidsChange(kids: Boolean) {
        _state.update { it.copy(formKids = kids) }
    }

    fun cancelForm() {
        _state.update { it.copy(creatingNew = false, editingProfile = null, error = null) }
    }

    fun saveForm(): Boolean {
        val current = _state.value
        val cleanName = current.formName.trim()
        if (cleanName.isEmpty()) {
            _state.update { it.copy(error = "Informe um nome para o perfil.") }
            return false
        }
        val editing = current.editingProfile
        if (editing != null) {
            val updated = editing.copy(
                name = cleanName,
                avatar = current.formAvatar,
                kids = if (editing.id == Profile.MAIN_ID) false else current.formKids,
            )
            session.updateProfile(updated)
            _state.update { it.copy(editingProfile = null, creatingNew = false, error = null) }
            refresh()
            return true
        }
        return when (val res = session.createProfile(cleanName, current.formAvatar, current.formKids)) {
            is AppResult.Ok -> {
                _state.update { it.copy(creatingNew = false, editingProfile = null, error = null) }
                refresh()
                true
            }
            is AppResult.Err -> {
                _state.update { it.copy(error = res.error.message) }
                false
            }
        }
    }

    fun deleteProfile(profileId: String) {
        session.deleteProfile(profileId)
        _state.update { it.copy(editingProfile = null, creatingNew = false, error = null) }
        refresh()
    }

    fun exitManage() {
        _state.update { it.copy(managing = false, creatingNew = false, editingProfile = null, error = null) }
    }
}
