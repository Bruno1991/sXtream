package com.saile.sxtream.core.sync

import com.saile.sxtream.core.model.Favorite
import com.saile.sxtream.core.model.FavoriteRemoval
import com.saile.sxtream.core.model.PlaybackProgress
import com.saile.sxtream.core.model.Profile

/**
 * Mesclagem determinística (last-write-wins) de perfis, favoritos e progresso entre dois dispositivos.
 */
object SyncMerger {

    fun merge(local: SyncSnapshot, remote: SyncSnapshot): SyncSnapshot {
        val mergedProfiles = mergeProfiles(local, remote)
        val validProfileIds = mergedProfiles.map { it.id }.toSet()
        val allFavorites = mergeFavorites(local.favorites, remote.favorites, validProfileIds)
        val allRemovals = mergeRemovals(local.removedFavorites + remote.removedFavorites, validProfileIds)
        // Entre adicionar e remover, vale o que foi feito por último.
        val mergedFavorites = allFavorites.filter { fav ->
            val removal = allRemovals[fav.profileId to fav.itemKey]
            removal == null || fav.addedAtMillis >= removal.removedAtMillis
        }
        val favoriteKeys = mergedFavorites.map { it.profileId to it.itemKey }.toSet()
        val mergedProgress = mergeProgress(local.progress, remote.progress, validProfileIds)
        return SyncSnapshot(
            deviceId = local.deviceId,
            generatedAtMillis = maxOf(local.generatedAtMillis, remote.generatedAtMillis),
            profiles = mergedProfiles,
            favorites = mergedFavorites,
            progress = mergedProgress,
            removedFavorites = allRemovals.filterKeys { it !in favoriteKeys }.values.toList(),
        )
    }

    private fun mergeProfiles(local: SyncSnapshot, remote: SyncSnapshot): List<Profile> {
        val byId = LinkedHashMap<String, Profile>()
        val remoteIsNewer = remote.generatedAtMillis > local.generatedAtMillis
        val first = if (remoteIsNewer) local.profiles else remote.profiles
        val second = if (remoteIsNewer) remote.profiles else local.profiles
        for (p in first) byId[p.id] = p
        for (p in second) byId[p.id] = p

        if (Profile.MAIN_ID !in byId) {
            byId[Profile.MAIN_ID] = Profile.MAIN
        }
        val main = byId.remove(Profile.MAIN_ID)!!
        val others = byId.values
            .sortedWith(compareBy<Profile> { it.sortOrder }.thenBy { it.id })
            .take(Profile.MAX_PROFILES - 1)
        return listOf(main) + others
    }

    private fun mergeFavorites(
        local: List<Favorite>,
        remote: List<Favorite>,
        validProfileIds: Set<String>,
    ): List<Favorite> {
        val map = LinkedHashMap<Pair<String, String>, Favorite>()
        for (fav in local + remote) {
            if (fav.profileId !in validProfileIds) continue
            val k = fav.profileId to fav.itemKey
            val existing = map[k]
            if (existing == null || fav.addedAtMillis > existing.addedAtMillis) {
                map[k] = fav
            }
        }
        return map.values.sortedByDescending { it.addedAtMillis }
    }

    private fun mergeRemovals(
        removals: List<FavoriteRemoval>,
        validProfileIds: Set<String>,
    ): Map<Pair<String, String>, FavoriteRemoval> =
        removals.filter { it.profileId in validProfileIds }
            .groupBy { it.profileId to it.itemKey }
            .mapValues { (_, same) -> same.maxBy { it.removedAtMillis } }

    private fun mergeProgress(
        local: List<PlaybackProgress>,
        remote: List<PlaybackProgress>,
        validProfileIds: Set<String>,
    ): List<PlaybackProgress> {
        val map = LinkedHashMap<Pair<String, String>, PlaybackProgress>()
        for (prog in local + remote) {
            if (prog.profileId !in validProfileIds) continue
            val k = prog.profileId to prog.itemKey
            val existing = map[k]
            if (existing == null ||
                prog.updatedAtMillis > existing.updatedAtMillis ||
                (prog.updatedAtMillis == existing.updatedAtMillis && prog.completed && !existing.completed)
            ) {
                map[k] = prog
            }
        }
        return map.values.sortedByDescending { it.updatedAtMillis }
    }
}
