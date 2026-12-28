package com.saile.sxtream.core.sync

import com.saile.sxtream.core.model.Favorite
import com.saile.sxtream.core.model.FavoriteRemoval
import com.saile.sxtream.core.model.PlaybackProgress
import com.saile.sxtream.core.model.Profile
import kotlinx.serialization.Serializable

/** Fotografia sincronizável dos dados do usuário (sem credenciais Xtream nem PIN). */
@Serializable
data class SyncSnapshot(
    val deviceId: String,
    val generatedAtMillis: Long,
    val profiles: List<Profile> = emptyList(),
    val favorites: List<Favorite> = emptyList(),
    val progress: List<PlaybackProgress> = emptyList(),
    /** Ausente nos aparelhos até a 1.2.1, que ignoram o campo. */
    val removedFavorites: List<FavoriteRemoval> = emptyList(),
)

data class SyncPeer(
    val deviceId: String,
    val host: String,
    val port: Int,
    val accountTag: String,
)

data class SyncReport(
    val peersSynced: Int,
    val profilesTotal: Int,
    val favoritesTotal: Int,
    val progressTotal: Int,
    val message: String,
)
