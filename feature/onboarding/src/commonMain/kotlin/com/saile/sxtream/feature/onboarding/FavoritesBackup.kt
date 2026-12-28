package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.common.AppError
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.model.Favorite
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Profile
import com.saile.sxtream.core.model.mediaKey
import com.saile.sxtream.core.security.Pbkdf2
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Favoritos de todos os perfis em um arquivo, no mesmo formato do add-on do Kodi (`app/backup.py`): um abre o do outro.
 * O arquivo não leva servidor, usuário nem senha; [Payload.account] só permite conferir se a conta é a mesma.
 */
internal class FavoritesBackup(
    private val userData: UserDataStore,
    private val catalog: CatalogStore,
    private val clock: AppClock,
) {
    @Serializable
    private data class Payload(
        @SerialName("protocol_version") val version: Int = 0,
        @SerialName("addon_id") val format: String = "",
        val account: String = "",
        @SerialName("exported_at") val exportedAt: String = "",
        val profiles: List<Profile> = emptyList(),
        val entities: List<Entity> = emptyList(),
    )

    /** Título e capa são só do app; o add-on os ignora e, vindo dele, saem do catálogo. */
    @Serializable
    private data class Entity(
        val entity: String = "",
        val profile: String = Profile.MAIN_ID,
        val scope: String = "",
        val key: String = "",
        @SerialName("updated_at") val updatedAt: String = "",
        val title: String = "",
        val icon: String = "",
        val deleted: Boolean = false,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun export(username: String): String {
        val profiles = userData.getProfiles()
        val salt = ByteArray(16).also(SecureRandom()::nextBytes).toHex()
        return json.encodeToString(
            Payload(
                version = VERSION,
                format = FORMAT,
                account = accountMark(username, salt),
                exportedAt = isoTime(clock.nowEpochMillis()),
                profiles = profiles,
                entities = profiles.flatMap { profile ->
                    userData.getFavorites(profile.id).map { fav ->
                        Entity(
                            entity = "favorite",
                            profile = profile.id,
                            scope = fav.kind.name.lowercase(),
                            key = fav.itemId,
                            updatedAt = isoTime(fav.addedAtMillis),
                            title = fav.title,
                            icon = fav.iconUrl,
                        )
                    }
                },
            ),
        )
    }

    /** Soma os favoritos do arquivo aos que já existem e devolve quantos entraram. */
    fun import(text: String, username: String): AppResult<Int> {
        val payload = runCatching { json.decodeFromString<Payload>(text) }.getOrNull()
        if (payload == null || payload.format != FORMAT) return invalid("Este arquivo não é um backup do sXtream.")
        if (payload.version != VERSION) return invalid("Este backup é de uma versão mais nova. Atualize o app.")
        if (payload.account.isNotEmpty() && !sameAccount(payload.account, username)) return invalid("Este backup é de outra conta.")

        val profileIds = resolveProfiles(payload)
        val now = clock.nowEpochMillis()
        var added = 0
        payload.entities.forEachIndexed { index, entity ->
            val kind = MediaKind.entries.firstOrNull { it.name.equals(entity.scope, ignoreCase = true) }
            val profileId = profileIds[entity.profile]
            if (entity.entity != "favorite" || entity.deleted || entity.key.isBlank() || kind == null || profileId == null) return@forEachIndexed
            val item: MediaItem? = catalog.getMediaItem(kind, entity.key)
            val title = entity.title.ifBlank { item?.title.orEmpty() }
            val key = mediaKey(kind, entity.key)
            if (title.isBlank() || userData.isFavorite(profileId, key)) return@forEachIndexed
            // A data é a de agora (na ordem do arquivo), senão a sincronização desfaria com uma remoção mais recente.
            userData.upsertFavorite(
                Favorite(profileId, key, kind, entity.key, title, entity.icon.ifBlank { item?.iconUrl.orEmpty() }, now - index),
            )
            added++
        }
        return AppResult.Ok(added)
    }

    /** Perfil do arquivo → perfil do aparelho; os que faltam são criados, até o limite de perfis. */
    private fun resolveProfiles(payload: Payload): Map<String, String> {
        val saved = userData.getProfiles().toMutableList()
        val fromFile = payload.profiles.associateBy { it.id }
        val resolved = HashMap<String, String>()
        for (id in payload.entities.map { it.profile }.distinct()) {
            val same = saved.firstOrNull { it.id == id }
            val described = fromFile[id]
            val profile = same
                // "kids" é o Perfil Kids do add-on: vale o primeiro perfil infantil daqui.
                ?: saved.firstOrNull { it.kids }.takeIf { id == KODI_KIDS_PROFILE }
                ?: described?.takeIf { saved.size < Profile.MAX_PROFILES }
                    ?.copy(sortOrder = saved.size)
                    ?.also {
                        userData.upsertProfile(it)
                        saved += it
                    }
                ?: continue
            resolved[id] = profile.id
        }
        return resolved
    }

    private fun sameAccount(mark: String, username: String): Boolean =
        MessageDigest.isEqual(accountMark(username, mark.substringBefore('$')).encodeToByteArray(), mark.encodeToByteArray())

    private fun accountMark(username: String, salt: String): String =
        "$salt$${Pbkdf2.sha256(username.trim(), salt.encodeToByteArray(), ITERATIONS).toHex()}"

    // `java.time` só existe do Android 8 em diante.
    private fun isoTime(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(millis))

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

    private fun invalid(message: String) = AppResult.Err(AppError.Validation(message))

    private companion object {
        const val FORMAT = "plugin.video.sxtream"
        const val VERSION = 1
        const val ITERATIONS = 210_000
        const val KODI_KIDS_PROFILE = "kids"
    }
}
