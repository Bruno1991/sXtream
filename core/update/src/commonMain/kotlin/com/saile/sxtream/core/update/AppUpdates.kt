package com.saile.sxtream.core.update

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** O que a tela mostra da atualização do app. */
data class UpdateState(
    val checking: Boolean = false,
    val update: AppUpdate? = null,
    val apk: File? = null,
    /** Bytes baixados (null = sem download em andamento). */
    val downloaded: Long? = null,
    val error: String? = null,
    val checkedOnce: Boolean = false,
)

enum class InstallResult { STARTED, NEEDS_PERMISSION, UNAVAILABLE }

/**
 * Estado da atualização, um só para a tela e para o trabalho em segundo plano.
 * [updater] recebe `automatic`: a rodada automática só usa rede sem cobrança e não mostra erro de conexão.
 */
class AppUpdates(
    private val updater: (automatic: Boolean) -> ReleaseUpdater,
    private val installer: (File) -> InstallResult,
) {
    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private val lock = Mutex()

    /** Confere a última Release. Falha de rede fica no estado, sem exceção. */
    suspend fun check(automatic: Boolean = false): AppUpdate? = lock.withLock {
        _state.update { it.copy(checking = true, error = null) }
        try {
            val releases = updater(automatic)
            val found = releases.check()
            if (found == null) releases.clean()
            _state.update { it.copy(update = found, apk = found?.let(releases::ready), checkedOnce = true) }
            found
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!automatic) _state.update { it.copy(error = message(e)) }
            null
        } finally {
            _state.update { it.copy(checking = false) }
        }
    }

    /** Baixa a atualização conhecida; devolve o APK conferido, ou null com o erro no estado. */
    suspend fun download(automatic: Boolean = false): File? = lock.withLock {
        val update = _state.value.update ?: return@withLock null
        _state.update { it.copy(downloaded = 0L, error = null) }
        try {
            val apk = updater(automatic).download(update) { n -> _state.update { it.copy(downloaded = n) } }
            _state.update { it.copy(apk = apk) }
            apk
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!automatic) _state.update { it.copy(error = message(e)) }
            null
        } finally {
            _state.update { it.copy(downloaded = null) }
        }
    }

    fun install(apk: File) {
        val problem = when (installer(apk)) {
            InstallResult.STARTED -> null
            InstallResult.NEEDS_PERMISSION -> "Permita que o sXtream instale apps e escolha Instalar de novo."
            InstallResult.UNAVAILABLE -> "Este aparelho não abriu o instalador. Baixe o APK pela página do sXtream."
        }
        _state.update { it.copy(error = problem) }
    }

    private fun message(e: Exception): String = when (e) {
        is NoNetworkException -> "Sem internet. Tente de novo quando a conexão voltar."
        is ManifestRejectedException -> "A publicação não confere com a assinatura do sXtream."
        is CorruptDownloadException -> "O arquivo baixado veio corrompido. Tente de novo."
        is HttpStatusException -> "O GitHub respondeu ${e.status}. Tente mais tarde."
        is IOException -> "Falha na conexão. Tente de novo."
        else -> "Não foi possível procurar atualização."
    }
}
