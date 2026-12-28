@file:OptIn(ExperimentalFoundationApi::class)

package com.saile.sxtream.ui.tv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor as LocalTvContentColor
import androidx.tv.material3.Surface
import coil3.compose.AsyncImage
import com.saile.sxtream.ui.design.SlatePalette

/**
 * Mantém o item focado centralizado no viewport durante navegação D-pad (subindo ou descendo)
 * até alcançar o início ou o fim da lista — evitando saltos bruscos em TV Box e Fire Stick.
 */
object CenterLockedBringIntoViewSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        if (containerSize <= 0f) return 0f
        val targetStart = (containerSize - size) / 2f
        return offset - targetStart
    }
}

/** Toques distintos sempre passam; só a repetição de tecla segurada é limitada. */
internal fun shouldDropDpadEvent(repeatCount: Int, eventTimeMs: Long, lastHandledMs: Long, minIntervalMs: Long): Boolean =
    repeatCount > 0 && eventTimeMs - lastHandledMs < minIntervalMs

/**
 * Limita a repetição de D-pad com a tecla segurada (~10 por segundo) para evitar pulos de foco em TV Box
 * de hardware modesto. Usa o horário do próprio evento (não muda com o relógio do aparelho).
 */
fun Modifier.dpadRepeatThrottle(minIntervalMs: Long = 100L): Modifier = composed {
    var lastHandledMs by remember { mutableLongStateOf(0L) }
    onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown &&
            (event.key == Key.DirectionUp ||
                event.key == Key.DirectionDown ||
                event.key == Key.DirectionLeft ||
                event.key == Key.DirectionRight)
        ) {
            val native = event.nativeKeyEvent
            if (shouldDropDpadEvent(native.repeatCount, native.eventTime, lastHandledMs, minIntervalMs)) {
                return@onPreviewKeyEvent true
            }
            lastHandledMs = native.eventTime
        }
        false
    }
}

@Composable
fun TvCardSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    cornerRadius: Dp = 12.dp,
    containerColor: Color = SlatePalette.Slate800,
    focusedContainerColor: Color = SlatePalette.Slate700,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(cornerRadius)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) SlatePalette.Slate700 else containerColor,
            contentColor = SlatePalette.Slate50,
            focusedContainerColor = focusedContainerColor,
            focusedContentColor = SlatePalette.Slate50,
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (selected) Border(BorderStroke(2.dp, SlatePalette.Slate500), shape = RoundedCornerShape(cornerRadius)) else Border.None,
            focusedBorder = Border(BorderStroke(3.dp, SlatePalette.Slate50), shape = RoundedCornerShape(cornerRadius)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
    ) {
        MaterialContentColor(content)
    }
}

/**
 * A Surface do Material de TV publica a cor do conteúdo só para o Text do próprio Material de TV.
 * As telas usam o Text do Material comum, que sem isto cai no preto padrão sobre o fundo escuro.
 */
@Composable
private fun MaterialContentColor(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalContentColor provides LocalTvContentColor.current, content = content)
}

/**
 * Foco ao entrar na tela: sem ele, o primeiro toque do controle só acende um item e parece ignorado.
 * Pede uma vez, quando o item aparece ou passa a ser o escolhido.
 */
fun Modifier.initialFocus(enabled: Boolean = true): Modifier = composed {
    val requester = remember { FocusRequester() }
    LaunchedEffect(enabled) {
        if (enabled) {
            withFrameNanos { }
            runCatching { requester.requestFocus() }
        }
    }
    focusRequester(requester)
}

/**
 * Em campo de uma linha, Cima e Baixo trocam de item. Controle de TV box que se apresenta como teclado
 * mandaria essas teclas para o cursor e o foco ficaria preso no campo.
 */
fun Modifier.verticalKeysLeaveField(): Modifier = composed {
    val focus = LocalFocusManager.current
    onPreviewKeyEvent { event ->
        val direction = when (event.key) {
            Key.DirectionUp -> FocusDirection.Up
            Key.DirectionDown -> FocusDirection.Down
            else -> return@onPreviewKeyEvent false
        }
        if (event.type == KeyEventType.KeyDown) focus.moveFocus(direction)
        true
    }
}

/** Janela própria: o controle não alcança o que está atrás e Voltar fecha só o diálogo. */
@Composable
internal fun TvDialog(
    onDismiss: () -> Unit,
    maxWidth: Dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Aberto segurando OK, o diálogo recebe o resto daquela tecla: soltar não pode acionar o botão em foco.
    var okReleased by remember { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Column(
            modifier = Modifier
                .onPreviewKeyEvent { event ->
                    if (event.key != Key.DirectionCenter && event.key != Key.Enter && event.key != Key.NumPadEnter) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) okReleased = true
                    !okReleased
                }
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .background(SlatePalette.Slate800, RoundedCornerShape(16.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
fun TvButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    danger: Boolean = false,
    selected: Boolean = false,
    enabled: Boolean = true,
    padding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
) {
    val bg = when {
        danger -> SlatePalette.Danger
        primary -> SlatePalette.Slate50
        selected -> SlatePalette.Slate700
        else -> SlatePalette.Slate800
    }
    val fg = when {
        primary && !danger -> SlatePalette.Slate900
        else -> SlatePalette.Slate50
    }
    Surface(
        onClick = { if (enabled) onClick() },
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = bg,
            contentColor = fg,
            focusedContainerColor = if (danger) SlatePalette.Danger else SlatePalette.Slate50,
            focusedContentColor = if (danger) SlatePalette.Slate50 else SlatePalette.Slate900,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, SlatePalette.Slate700), shape = RoundedCornerShape(10.dp)),
            focusedBorder = Border(BorderStroke(3.dp, SlatePalette.Slate50), shape = RoundedCornerShape(10.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        MaterialContentColor {
            Box(modifier = Modifier.padding(padding), contentAlignment = Alignment.Center) {
                Text(
                    text = label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Carregador resiliente de capas/logos via Coil 3 com fallback visual Slate.
 */
@Composable
fun MediaPosterImage(
    url: String,
    title: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(SlatePalette.Slate700),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title.take(2).uppercase(),
            color = SlatePalette.Slate100,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
        )
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}
