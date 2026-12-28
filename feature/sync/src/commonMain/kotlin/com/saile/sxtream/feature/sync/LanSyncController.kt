package com.saile.sxtream.feature.sync

import com.saile.sxtream.core.sync.SyncReport
import com.saile.sxtream.core.sync.SyncSnapshot
import com.saile.sxtream.core.sync.lan.LanSyncEngine
import com.saile.sxtream.feature.onboarding.SXtreamSession

/**
 * Coordena a sincronização em rede local (LAN) entre o [LanSyncEngine] e o banco SQLDelight
 * gerenciado pela [SXtreamSession].
 */
class LanSyncController(
    private val session: SXtreamSession,
    private val engine: LanSyncEngine = LanSyncEngine(),
) {
    fun startListening() {
        engine.start(
            accountProvider = { session.account.value },
            snapshotProvider = ::exportSnapshot,
            onMerged = ::applySnapshot,
        )
    }

    fun stop() {
        engine.stop()
    }

    suspend fun syncNow(): SyncReport {
        val account = session.account.value
            ?: return SyncReport(0, 0, 0, 0, "Conecte uma conta Xtream antes de sincronizar.")
        startListening()
        return engine.syncWithLan(
            account = account,
            initialSnapshot = exportSnapshot(),
            // Quem troca de conta no meio não recebe os favoritos da anterior.
            onMerged = { if (session.account.value == account) applySnapshot(it) },
        )
    }

    fun exportSnapshot(): SyncSnapshot {
        val profiles = session.userData.getProfiles()
        val favorites = profiles.flatMap { session.userData.getFavorites(it.id) }
        val progress = profiles.flatMap { session.userData.getProgress(it.id, limit = 120L) }
        val now = session.clock.nowEpochMillis()
        return SyncSnapshot(
            deviceId = engine.deviceId,
            generatedAtMillis = now,
            profiles = profiles,
            favorites = favorites,
            progress = progress,
            removedFavorites = session.userData.getFavoriteRemovals(now),
        )
    }

    fun applySnapshot(snapshot: SyncSnapshot) {
        for (p in snapshot.profiles) {
            session.userData.upsertProfile(p)
        }
        for (f in snapshot.favorites) {
            session.userData.upsertFavorite(f)
        }
        for (r in snapshot.removedFavorites) {
            session.userData.applyRemoval(r)
        }
        for (pr in snapshot.progress) {
            session.userData.saveProgress(pr)
        }
        session.reloadProfiles()
    }
}
