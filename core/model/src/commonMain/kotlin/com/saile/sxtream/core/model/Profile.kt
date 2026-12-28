package com.saile.sxtream.core.model

import kotlinx.serialization.Serializable

/** Os 9 avatares ilustrados oficiais (correspondentes aos PNGs em ui/design/composeResources/drawable). */
@Serializable
enum class AvatarId(val resourceKey: String) {
    ASTRONAUT("avatar_astronaut"),
    CACTUS("avatar_cactus"),
    CAPYBARA("avatar_capybara"),
    CAT("avatar_cat"),
    CHEETAH("avatar_cheetah"),
    DINOSAUR("avatar_dinosaur"),
    GORILLA("avatar_gorilla"),
    HANNYA("avatar_hannya"),
    ZOMBIE("avatar_zombie"),
    ;

    companion object {
        val DEFAULT: AvatarId = ASTRONAUT

        fun fromKey(raw: String?): AvatarId {
            val normalized = raw?.trim()?.lowercase()?.removePrefix("avatar_").orEmpty()
            return entries.firstOrNull { it.name.lowercase() == normalized || it.resourceKey == raw } ?: DEFAULT
        }
    }
}

@Serializable
data class Profile(
    val id: String,
    val name: String,
    val avatar: AvatarId = AvatarId.DEFAULT,
    val kids: Boolean = false,
    val sortOrder: Int = 0,
) {
    companion object {
        const val MAIN_ID = "main"
        const val MAX_PROFILES = 6
        val MAIN = Profile(id = MAIN_ID, name = "Principal", avatar = AvatarId.DEFAULT, kids = false, sortOrder = 0)
    }
}

@Serializable
data class Favorite(
    val profileId: String,
    val itemKey: String,
    val kind: MediaKind,
    val itemId: String,
    val title: String,
    val iconUrl: String,
    val addedAtMillis: Long,
)

/** Favorito removido: sem este registro, a sincronização o traria de volta do outro aparelho. */
@Serializable
data class FavoriteRemoval(
    val profileId: String,
    val itemKey: String,
    val removedAtMillis: Long,
)

@Serializable
data class PlaybackProgress(
    val profileId: String,
    val itemKey: String,
    val kind: MediaKind,
    val itemId: String,
    val title: String,
    val iconUrl: String,
    val episode: EpisodeRef? = null,
    val positionMs: Long,
    val durationMs: Long,
    val completed: Boolean,
    val updatedAtMillis: Long,
) {
    /** Parte já assistida, de 0 a 1. */
    val fraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    /** De onde retomar; o que já terminou recomeça do início. */
    val resumeMs: Long
        get() = if (completed) 0L else positionMs
}

@Serializable
enum class LiveFormat { TS, M3U8 }

@Serializable
enum class SortOrder { PANEL, NAME, RECENT }

@Serializable
enum class ViewMode { GRID, LIST }

/** Limite de qualidade ao vivo. Automática fica em Full HD: 4K trava em boa parte dos Fire Stick e TV box. */
@Serializable
enum class LiveMaxQuality(val label: String, val quality: Quality) {
    AUTO("Automática", Quality.FHD),
    UHD_4K("4K", Quality.UHD_4K),
    FHD("Full HD", Quality.FHD),
    HD("HD", Quality.HD),
    SD("SD", Quality.SD),
}

@Serializable
data class DisplayPrefs(
    val liveFormat: LiveFormat = LiveFormat.TS,
    val sortOrder: SortOrder = SortOrder.PANEL,
    val liveViewMode: ViewMode = ViewMode.LIST,
    val vodViewMode: ViewMode = ViewMode.GRID,
    val seriesViewMode: ViewMode = ViewMode.GRID,
    /** Última categoria aberta por tipo (`MediaKind.name`); vazio significa "Todos". */
    val lastCategories: Map<String, String> = emptyMap(),
    val liveMaxQuality: LiveMaxQuality = LiveMaxQuality.AUTO,
    /** Velocidade da internet em Mb/s, para escolher a qualidade; 0 é sem limite. */
    val liveBandwidthMbps: Int = 0,
    val guideEnabled: Boolean = true,
    val guideHours: Int = 6,
) {
    companion object {
        val BANDWIDTH_OPTIONS = listOf(0, 5, 10, 20, 30, 50)
        val GUIDE_HOURS_OPTIONS = listOf(4, 6, 12, 24)
    }
}
