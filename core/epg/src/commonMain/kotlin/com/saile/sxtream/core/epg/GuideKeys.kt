package com.saile.sxtream.core.epg

import com.saile.sxtream.core.model.LiveChannel

/**
 * Chaves do guia completo na tabela `epg_entity`. Ela também guarda o guia curto do painel, com o id do canal; o
 * prefixo separa os dois sem mudar o banco.
 */
object GuideKeys {
    const val PREFIX = "guia:"

    /** Programação encontrada pelo nome do canal; sem espaços, "ESPN2" e "ESPN 2" são o mesmo. */
    internal fun ofName(normalizedName: String): String = "${PREFIX}nome:${normalizedName.replace(" ", "")}"

    /** Programação encontrada pelo id que o painel dá ao canal no XMLTV. */
    internal fun ofId(epgId: String): String = "${PREFIX}id:${epgId.trim().lowercase()}"

    /** O que vale guardar do XMLTV: o id de cada canal e, para quem não tem id, o nome. */
    fun wantedFromXmltv(channels: List<LiveChannel>): Set<String> = channels.flatMapTo(HashSet()) { channel ->
        if (channel.epgChannelId.isNotBlank()) listOf(ofId(channel.epgChannelId)) else of(channel)
    }

    /** Onde procurar a programação de um canal, da chave mais certa para a menos. */
    fun of(channel: LiveChannel): List<String> = buildList {
        // As qualidades têm o mesmo nome, mas às vezes só uma delas traz o id do guia.
        for (item in listOf(channel) + channel.variants) if (item.epgChannelId.isNotBlank()) add(ofId(item.epgChannelId))
        listOf(canonicalChannelName(channel.title), normalizeChannelName(channel.title))
            .filter { it.isNotEmpty() }
            .forEach { add(ofName(it)) }
    }.distinct()
}
