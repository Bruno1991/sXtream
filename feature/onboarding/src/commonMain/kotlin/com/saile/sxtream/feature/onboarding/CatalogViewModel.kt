package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.model.MediaKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Base das telas de catálogo: decide quando recarregar, para voltar a uma aba ser instantâneo.
 *
 * A tela chama [load] ao abrir e em seguida [keepUpdated]. Nada é relido se o catálogo, o perfil, o bloqueio e a
 * ordem são os mesmos do que está na tela; se o perfil ou a conta mudou, o conteúdo anterior some antes da carga.
 */
abstract class CatalogViewModel(
    protected val session: SXtreamSession,
    private vararg val kinds: MediaKind,
) {
    protected val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var shown: CatalogViewKey? = null

    /** Volta ao estado vazio: nada do perfil anterior pode continuar na tela. */
    protected abstract fun reset()

    /** A tela vai carregar; mostra o esqueleto se ainda não há o que exibir. */
    protected abstract fun onLoading(forceRefresh: Boolean)

    /** Carrega e publica. Devolve a chave do que foi exibido, ou `null` se falhou. [opening]: primeira carga. */
    protected abstract suspend fun show(forceRefresh: Boolean, opening: Boolean): CatalogViewKey?

    /** Reabriu sem mudança no catálogo: atualiza só o que é local (favoritos, modo de exibição). */
    protected abstract fun onUnchanged()

    protected fun currentKey(): CatalogViewKey = session.viewKey(*kinds)

    suspend fun load(forceRefresh: Boolean = false) = withContext(Dispatchers.Default) {
        mutex.withLock {
            if (shown?.sameViewer(currentKey()) == false) {
                shown = null
                reset()
            }
            if (forceRefresh || shown != currentKey()) {
                onLoading(forceRefresh)
                showLocked(forceRefresh)
            } else {
                onUnchanged()
            }
        }
    }

    /** Enquanto a tela estiver aberta, troca o conteúdo sem aviso quando o catálogo salvo mudar. */
    suspend fun keepUpdated(): Nothing = withContext(Dispatchers.Default) {
        session.catalogVersions.collect {
            mutex.withLock { if (shown != null && shown != currentKey()) showLocked(forceRefresh = false) }
        }
    }

    private suspend fun showLocked(forceRefresh: Boolean) {
        show(forceRefresh, opening = shown == null)?.let { shown = it }
    }
}
