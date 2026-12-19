package com.saile.sxtream.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saile.sxtream.core.update.AppUpdates
import com.saile.sxtream.core.update.UpdateState
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Cartão "Atualização do app": uma frase, um botão e, baixando, a fração concluída. */
data class UpdateCard(
    val available: Boolean,
    val message: String,
    val action: String,
    val busy: Boolean,
    val fraction: Float? = null,
    val error: String? = null,
)

/** Procurar, baixar e instalar a versão nova. O botão é um só e nunca some: na TV, o foco do controle fica nele. */
class UpdateViewModel(private val updates: AppUpdates) : ViewModel() {
    val state: StateFlow<UpdateState> = updates.state

    /** Para o ponto de aviso no menu. */
    val available: Flow<Boolean> = state.map { it.update != null }.distinctUntilChanged()

    private val running = MutableStateFlow(false)

    fun checkOnOpen() {
        if (!state.value.checkedOnce) act { updates.check() }
    }

    fun onAction() = act {
        val current = state.value
        val ready = current.apk
        when {
            ready != null -> updates.install(ready)
            current.update != null -> updates.download()?.let(updates::install)
            else -> updates.check()
        }
    }

    private fun act(block: suspend () -> Unit) {
        if (!running.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                block()
            } finally {
                running.value = false
            }
        }
    }
}

fun UpdateState.toCard(): UpdateCard {
    val found = update
    val bytes = downloaded
    return when {
        checking -> UpdateCard(found != null, "Procurando atualização…", "Procurando…", busy = true)
        found == null -> UpdateCard(
            available = false,
            message = if (checkedOnce && error == null) "O sXtream está em dia." else "A versão nova aparece aqui.",
            action = "Procurar atualização",
            busy = false,
            error = error,
        )
        bytes != null -> UpdateCard(
            available = true,
            message = "Baixando sXtream ${found.manifest.versionName}: ${megabytes(bytes)} de ${megabytes(found.manifest.size)}",
            action = "Baixando…",
            busy = true,
            fraction = (bytes.toFloat() / found.manifest.size).coerceIn(0f, 1f),
        )
        apk != null -> UpdateCard(true, "sXtream ${found.manifest.versionName} pronto para instalar.", "Instalar", busy = false, error = error)
        else -> UpdateCard(
            available = true,
            message = "sXtream ${found.manifest.versionName} disponível (${megabytes(found.manifest.size)}).",
            action = "Baixar e instalar",
            busy = false,
            error = error,
        )
    }
}

private fun megabytes(bytes: Long): String =
    String.format(Locale.forLanguageTag("pt-BR"), "%.1f MB", bytes / (1024.0 * 1024.0))
