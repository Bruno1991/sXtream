package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.xtream.withVariant
import com.saile.sxtream.feature.live.ChannelDetails
import com.saile.sxtream.feature.live.scheduleLines

/** Programação do canal e, se houver mais de uma transmissão, a escolha da qualidade. */
@Composable
internal fun AdaptiveChannelDialog(
    details: ChannelDetails,
    onPlay: (LiveChannel) -> Unit,
    onDismiss: () -> Unit,
) {
    val channel = details.channel
    AdaptiveDialog(channel.title, onDismiss) {
        if (channel.variants.size > 1) {
            DialogHeading("Escolher qualidade")
            QualityChips(channel.variants, currentId = null) { id -> channel.withVariant(id)?.let(onPlay) }
        }
        DialogHeading("Programação")
        when {
            details.loading -> DialogNote("Carregando…")
            details.schedule.isEmpty() -> DialogNote("Sem programação para este canal.")
            else -> details.scheduleLines().forEach { line ->
                Column {
                    Text("${line.time}  ${line.title}", fontSize = 14.sp, fontWeight = if (line.onAir) FontWeight.Bold else FontWeight.Normal)
                    if (line.onAir && line.description.isNotEmpty()) DialogNote(line.description)
                }
            }
        }
    }
}

@Composable
internal fun AdaptiveQualityDialog(
    title: String,
    qualities: List<LiveChannel>,
    currentId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AdaptiveDialog(title, onDismiss) {
        DialogHeading("Escolher qualidade")
        QualityChips(qualities, currentId, onSelect)
    }
}

@Composable
private fun AdaptiveDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
        title = { Text(title, fontSize = 18.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QualityChips(qualities: List<LiveChannel>, currentId: String?, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        qualities.forEach { AdaptiveChipButton(it.title, it.id == currentId, { onSelect(it.id) }) }
    }
}

@Composable
private fun DialogHeading(text: String) = Text(text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)

@Composable
private fun DialogNote(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
