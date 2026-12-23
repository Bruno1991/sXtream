package com.saile.sxtream.core.model

import kotlinx.serialization.Serializable

/** Presets de User-Agent amplamente aceitos por painéis Xtream UI / XUI.ONE. */
enum class UserAgentPreset(val label: String, val value: String) {
    EXOPLAYER("ExoPlayer (padrão)", "ExoPlayerLib/2.19.1 (Linux;Android 9)"),
    IPTV_SMARTERS("IPTVSmartersPro", "IPTVSmartersPro"),
    VLC("VLC", "VLC/3.0.20 LibVLC/3.0.20"),
    TIVIMATE("TiviMate", "TiviMate/4.7.0 (Linux; Android 11)"),
    ;

    companion object {
        val DEFAULT_UA: String = EXOPLAYER.value
    }
}

/** Credenciais da conta Xtream (sempre persistidas exclusivamente no cofre criptografado). */
@Serializable
data class Account(
    val server: String,
    val username: String,
    val password: String,
    val userAgent: String = "",
    /** DNS reservas usados automaticamente em caso de falha de rede/timeout no servidor principal. */
    val backupServers: List<String> = emptyList(),
    /** Código do painel remoto (ex.: DezPila/CRD Hub), quando autenticado via painel/CPF. */
    val panelCode: String = "",
) {
    val effectiveUserAgent: String
        get() = userAgent.trim().ifEmpty { UserAgentPreset.DEFAULT_UA }

    /** Lista ordenada e sem duplicatas: servidor principal seguido dos DNS reservas válidos. */
    fun allServers(): List<String> = buildList {
        val primary = server.trim().trimEnd('/')
        if (primary.isNotEmpty()) add(primary)
        backupServers.forEach { raw ->
            val clean = raw.trim().trimEnd('/')
            if (clean.isNotEmpty() && clean !in this) add(clean)
        }
    }

    /** Nunca expõe a senha (logs, mensagens de erro, interpolação acidental). */
    override fun toString(): String = "Account(server=$server, username=$username, password=***, backups=${backupServers.size})"
}

@Serializable
enum class AccountStatus {
    ACTIVE,
    EXPIRED,
    BANNED,
    DISABLED,
    UNKNOWN,
}

@Serializable
data class AccountInfo(
    val status: AccountStatus,
    val statusLabel: String,
    val expiresAtMillis: Long?,
    val isTrial: Boolean,
    val activeConnections: Int,
    val maxConnections: Int,
    val createdAtMillis: Long?,
    val outputFormats: List<String>,
    val serverTimezone: String,
    val serverClockSkewMillis: Long,
    /** URL base devolvida em server_info (url/port/https_port/server_protocol), validada contra loopback. */
    val streamBase: String? = null,
)
