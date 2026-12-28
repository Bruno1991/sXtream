package com.saile.sxtream.core.database

import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.core.model.EpgEntry
import com.saile.sxtream.core.model.EpisodeRef
import com.saile.sxtream.core.model.Favorite
import com.saile.sxtream.core.model.FavoriteRemoval
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.PlaybackProgress
import com.saile.sxtream.core.model.Profile
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Repositório local de perfis, favoritos, progresso e EPG sobre SQLDelight. */
class UserDataStore(db: SXtreamDatabase) {
    private val q = db.sXtreamQueries
    private val json = Json { ignoreUnknownKeys = true }

    // ---------- Perfis ----------

    fun ensureMainProfile() {
        val existing = q.selectAllProfiles().executeAsList()
        if (existing.none { it.id == Profile.MAIN_ID }) {
            upsertProfile(Profile.MAIN)
        }
    }

    fun getProfiles(): List<Profile> {
        ensureMainProfile()
        return q.selectAllProfiles().executeAsList().map(::toProfile)
    }

    fun upsertProfile(profile: Profile) {
        q.upsertProfile(
            id = profile.id,
            name = profile.name.trim().ifEmpty { "Perfil" },
            avatar = profile.avatar.resourceKey,
            kids = if (profile.kids) 1L else 0L,
            sort_order = profile.sortOrder.toLong(),
        )
    }

    fun deleteProfile(profileId: String) {
        if (profileId == Profile.MAIN_ID) return
        q.transaction {
            q.deleteFavoritesByProfile(profileId)
            q.deleteProgressByProfile(profileId)
            q.deleteProfile(profileId)
        }
    }

    // ---------- Favoritos ----------

    fun getFavorites(profileId: String): List<Favorite> =
        q.selectFavoritesByProfile(profileId).executeAsList().map { r ->
            Favorite(
                profileId = r.profile_id,
                itemKey = r.item_key,
                kind = MediaKind.valueOf(r.kind),
                itemId = r.item_id,
                title = r.title,
                iconUrl = r.icon_url,
                addedAtMillis = r.added_at_millis,
            )
        }

    fun upsertFavorite(favorite: Favorite) = q.transaction {
        q.deleteCacheMeta(removalKey(favorite.profileId, favorite.itemKey))
        q.upsertFavorite(
            profile_id = favorite.profileId,
            item_key = favorite.itemKey,
            kind = favorite.kind.name,
            item_id = favorite.itemId,
            title = favorite.title,
            icon_url = favorite.iconUrl,
            added_at_millis = favorite.addedAtMillis,
        )
    }

    fun toggleFavorite(favorite: Favorite): Boolean {
        val exists = getFavorites(favorite.profileId).any { it.itemKey == favorite.itemKey }
        if (exists) {
            applyRemoval(FavoriteRemoval(favorite.profileId, favorite.itemKey, favorite.addedAtMillis))
            return false
        }
        upsertFavorite(favorite)
        return true
    }

    fun isFavorite(profileId: String, itemKey: String): Boolean =
        getFavorites(profileId).any { it.itemKey == itemKey }

    fun clearFavorites(profileId: String, nowMillis: Long) = q.transaction {
        for (fav in getFavorites(profileId)) applyRemoval(FavoriteRemoval(profileId, fav.itemKey, nowMillis))
    }

    /** Apaga o favorito e registra a remoção, para ela chegar aos outros aparelhos. */
    fun applyRemoval(removal: FavoriteRemoval) = q.transaction {
        q.deleteFavorite(removal.profileId, removal.itemKey)
        q.upsertCacheMeta(removalKey(removal.profileId, removal.itemKey), removal.removedAtMillis)
    }

    /** Remoções recentes; as antigas são descartadas para a lista não crescer sem limite. */
    fun getFavoriteRemovals(nowMillis: Long): List<FavoriteRemoval> =
        q.selectCacheMetaByPrefix(REMOVAL_PREFIX).executeAsList().mapNotNull { r ->
            val parts = r.cache_key.split('|', limit = 3)
            if (parts.size < 3 || r.updated_at_millis < nowMillis - REMOVAL_RETENTION_MS) {
                q.deleteCacheMeta(r.cache_key)
                null
            } else {
                FavoriteRemoval(parts[1], parts[2], r.updated_at_millis)
            }
        }

    // Fica em cache_meta porque o banco ainda não tem migrações; sair da conta apaga junto, como deve ser.
    private fun removalKey(profileId: String, itemKey: String) = "$REMOVAL_PREFIX$profileId|$itemKey"

    // ---------- Progresso / Continuar assistindo ----------

    fun getProgress(profileId: String, limit: Long = 60L): List<PlaybackProgress> =
        q.selectProgressByProfile(profileId, limit).executeAsList().map(::toProgress)

    fun getProgressItem(profileId: String, itemKey: String): PlaybackProgress? =
        getProgress(profileId, limit = 200L).firstOrNull { it.itemKey == itemKey }

    fun clearProgress(profileId: String) {
        q.deleteProgressByProfile(profileId)
    }

    fun saveProgress(progress: PlaybackProgress) {
        val epJson = progress.episode?.let { json.encodeToString(it) }
        q.upsertProgress(
            profile_id = progress.profileId,
            item_key = progress.itemKey,
            kind = progress.kind.name,
            item_id = progress.itemId,
            title = progress.title,
            icon_url = progress.iconUrl,
            episode_json = epJson,
            position_ms = progress.positionMs,
            duration_ms = progress.durationMs,
            completed = if (progress.completed) 1L else 0L,
            updated_at_millis = progress.updatedAtMillis,
        )
    }

    // ---------- EPG ----------

    /** Com [nowMillis], apaga programas que terminaram há mais de um dia (a tabela não cresce sem limite). */
    fun saveEpgEntries(entries: List<EpgEntry>, nowMillis: Long? = null) {
        if (entries.isEmpty()) return
        q.transaction {
            if (nowMillis != null) q.deleteEpgEndedBefore(nowMillis - EPG_RETENTION_MS)
            for (e in entries) {
                q.upsertEpg(
                    channel_id = e.channelId,
                    start_millis = e.startMillis,
                    end_millis = e.endMillis,
                    title = e.title,
                    description = e.description,
                )
            }
        }
    }

    fun getEpgForChannel(channelId: String, fromMillis: Long, limit: Long = 8L): List<EpgEntry> =
        q.selectEpgForChannel(channelId, fromMillis, limit).executeAsList().map { r ->
            EpgEntry(
                channelId = r.channel_id,
                title = r.title,
                description = r.description,
                startMillis = r.start_millis,
                endMillis = r.end_millis,
            )
        }

    // ---------- Cache Meta ----------

    fun setCacheUpdatedAt(key: String, millis: Long) = q.upsertCacheMeta(key, millis)

    fun clearCacheUpdatedAt(key: String) = q.deleteCacheMeta(key)

    fun getCacheUpdatedAt(key: String): Long? = q.selectCacheMeta(key).executeAsOneOrNull()

    private fun toProfile(r: Profile_entity): Profile = Profile(
        id = r.id,
        name = r.name,
        avatar = AvatarId.fromKey(r.avatar),
        kids = r.kids != 0L,
        sortOrder = r.sort_order.toInt(),
    )

    private fun toProgress(r: Progress_entity): PlaybackProgress = PlaybackProgress(
        profileId = r.profile_id,
        itemKey = r.item_key,
        kind = MediaKind.valueOf(r.kind),
        itemId = r.item_id,
        title = r.title,
        iconUrl = r.icon_url,
        episode = r.episode_json?.let { runCatching { json.decodeFromString<EpisodeRef>(it) }.getOrNull() },
        positionMs = r.position_ms,
        durationMs = r.duration_ms,
        completed = r.completed != 0L,
        updatedAtMillis = r.updated_at_millis,
    )

    private companion object {
        const val EPG_RETENTION_MS = 24L * 3_600_000L
        const val REMOVAL_PREFIX = "favorite_removed|"
        const val REMOVAL_RETENTION_MS = 180L * 24L * 3_600_000L
    }
}
