package com.saile.sxtream.core.model

import kotlinx.serialization.Serializable

@Serializable
data class EpgEntry(
    val channelId: String = "",
    val title: String,
    val description: String = "",
    val startMillis: Long,
    val endMillis: Long,
)

@Serializable
data class EpgNowNext(
    val current: EpgEntry? = null,
    val next: EpgEntry? = null,
    /** Progresso de 0.0 a 1.0 do programa atual. */
    val progress: Float = 0f,
) {
    val isEmpty: Boolean get() = current == null && next == null
}
