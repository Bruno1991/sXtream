package com.saile.sxtream.ui.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.xtream.withVariant
import com.saile.sxtream.feature.live.ChannelDetails
import com.saile.sxtream.feature.live.scheduleLines
import com.saile.sxtream.ui.design.SlatePalette

/** Quantos programas cabem no diálogo em 720p sem rolagem: com o controle, texto não recebe foco para rolar. */
private const val SCHEDULE_LINES = 6

/** Aberto ao segurar OK em um canal: programação, qualidade e favorito. */
@Composable
internal fun TvChannelDialog(
    details: ChannelDetails,
    favorite: Boolean,
    onPlay: (LiveChannel) -> Unit,
    onToggleFavorite: () -> Unit,
    onDismiss: () -> Unit,
) {
    val channel = details.channel
    TvDialog(onDismiss = onDismiss, maxWidth = 640.dp) {
        Text(channel.title, color = SlatePalette.Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        when {
            details.loading -> DialogNote("Carregando a programação…")
            details.schedule.isEmpty() -> DialogNote("Sem programação para este canal.")
            else -> details.scheduleLines().take(SCHEDULE_LINES).forEach { line ->
                Text(
                    text = "${line.time}  ${line.title}",
                    color = if (line.onAir) SlatePalette.Slate50 else SlatePalette.Slate100,
                    fontSize = 14.sp,
                    fontWeight = if (line.onAir) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        DialogNote(if (channel.variants.size > 1) "Escolher qualidade" else "Assistir")
        TvQualityRow(channel.variants.ifEmpty { listOf(channel) }, currentId = channel.id) { id -> channel.withVariant(id)?.let(onPlay) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            TvButton(label = if (favorite) "Tirar da minha lista" else "Pôr na minha lista", onClick = onToggleFavorite)
            TvButton(label = "Fechar", onClick = onDismiss)
        }
    }
}

@Composable
internal fun TvQualityDialog(
    title: String,
    qualities: List<LiveChannel>,
    currentId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    TvDialog(onDismiss = onDismiss, maxWidth = 640.dp) {
        Text(title, color = SlatePalette.Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        DialogNote("Escolher qualidade")
        TvQualityRow(qualities, currentId, onSelect)
        TvButton(label = "Fechar", onClick = onDismiss)
    }
}

/** Rola para o lado com o foco: um canal pode ter meia dúzia de transmissões. */
@Composable
private fun TvQualityRow(qualities: List<LiveChannel>, currentId: String?, onSelect: (String) -> Unit) {
    val focused = qualities.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
    // A folga evita cortar o botão em foco, que cresce um pouco.
    LazyRow(contentPadding = PaddingValues(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(qualities, key = { _, item -> item.id }) { index, item ->
            TvButton(
                label = item.title,
                selected = item.id == currentId,
                modifier = Modifier.initialFocus(index == focused),
                onClick = { onSelect(item.id) },
            )
        }
    }
}

@Composable
private fun DialogNote(text: String) = Text(text, color = SlatePalette.Slate100, fontSize = 13.sp)
