package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.common.AppError
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.epg.GuideKeys
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.epg.epgNowNext
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.EpgEntry
import com.saile.sxtream.core.model.EpgNowNext
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.xtream.XtreamClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Guia completo dos canais, salvo no aparelho. Como no add-on do Kodi: primeiro a grade oficial da Claro TV+ e, se ela
 * falhar, o XMLTV do painel. O guia curto do painel cobre, na hora de assistir, o canal que não está em nenhum dos dois.
 */
class LiveGuide internal constructor(
    private val source: GuideSource,
    private val userData: UserDataStore,
    private val catalog: CatalogStore,
    private val client: XtreamClient,
    private val clock: AppClock,
    private val account: () -> Account?,
) {
    private val mutex = Mutex()
    private val _version = MutableStateFlow(0L)

    /** Sobe quando a programação salva muda; as telas abertas se atualizam por aqui. */
    val version: StateFlow<Long> = _version.asStateFlow()

    fun updatedAtMillis(): Long? = userData.getCacheUpdatedAt(CACHE_KEY)

    /** Baixa o guia e troca o salvo. Se nenhuma fonte responder, o anterior continua valendo. */
    internal suspend fun refresh(isFresh: () -> Boolean = { false }): AppResult<Unit> = mutex.withLock {
        if (isFresh()) return AppResult.Ok(Unit)
        val acc = account() ?: return AppResult.Err(AppError.Auth("Nenhuma conta configurada."))
        val entries = when (val res = download(acc)) {
            is AppResult.Err -> return res
            is AppResult.Ok -> res.value
        }
        // A conta mudou durante o download: o XMLTV era da outra.
        if (account() != acc) return AppResult.Ok(Unit)
        userData.replaceGuide(entries)
        userData.setCacheUpdatedAt(CACHE_KEY, clock.nowEpochMillis())
        _version.update { it + 1 }
        AppResult.Ok(Unit)
    }

    private suspend fun download(acc: Account): AppResult<List<EpgEntry>> {
        val now = clock.nowEpochMillis()
        val claro = source.claro(now)
        if (claro is AppResult.Ok) return claro
        val wanted = GuideKeys.wantedFromXmltv(catalog.getMediaItems(MediaKind.LIVE).filterIsInstance<LiveChannel>())
        if (wanted.isEmpty()) return claro
        var result = claro
        for (server in acc.allServers()) {
            result = source.xmltv(client.xmltvUrl(acc, server), acc.effectiveUserAgent, wanted, now)
            if (result is AppResult.Ok) break
        }
        return result
    }

    internal fun clear() {
        userData.clearGuide()
        userData.clearCacheUpdatedAt(CACHE_KEY)
        _version.update { it + 1 }
    }

    /** Agora e a seguir de cada canal; [keys] leva a chave do cartão às de [GuideKeys.of]. */
    internal fun nowNext(keys: Map<String, List<String>>): Map<String, EpgNowNext> {
        val now = clock.nowEpochMillis()
        val guide = userData.getGuideBetween(now, now + LIST_WINDOW_MS)
        if (guide.isEmpty()) return emptyMap()
        val found = HashMap<String, EpgNowNext>()
        for ((card, candidates) in keys) {
            val nowNext = candidates.firstNotNullOfOrNull { key -> guide[key]?.let { epgNowNext(it, now) }?.takeIf { it.current != null } }
            if (nowNext != null) found[card] = nowNext
        }
        return found
    }

    /** Programação do canal a partir de agora, ou vazia se o guia não tem o que está no ar. */
    internal fun schedule(channel: LiveChannel, limit: Int): List<EpgEntry> {
        val now = clock.nowEpochMillis()
        return GuideKeys.of(channel).firstNotNullOfOrNull { key ->
            userData.getEpgForChannel(key, now + 1, limit.toLong()).takeIf { list -> list.any { it.startMillis <= now } }
        }.orEmpty()
    }

    private companion object {
        const val CACHE_KEY = "guide"
        const val LIST_WINDOW_MS = 6L * 3_600_000L
    }
}
