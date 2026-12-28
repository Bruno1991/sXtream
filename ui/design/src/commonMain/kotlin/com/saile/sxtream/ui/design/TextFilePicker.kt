package com.saile.sxtream.ui.design

import androidx.compose.runtime.Composable

/** Seletor de arquivos do sistema. As funções devolvem falso se o aparelho não tem um (comum em Fire Stick). */
interface TextFilePicker {
    fun save(fileName: String): Boolean

    fun open(): Boolean
}

/**
 * [content] só é pedido depois de escolhido o destino. [onLoaded] recebe `null` se não deu para ler; cancelar não
 * chama nada.
 */
@Composable
expect fun rememberTextFilePicker(
    content: suspend () -> String?,
    onSaved: (Boolean) -> Unit,
    onLoaded: (String?) -> Unit,
): TextFilePicker

/** Backup de favoritos tem poucos KB; um vídeo escolhido por engano não pode ir para a memória. */
internal const val MAX_TEXT_FILE_BYTES = 5 * 1024 * 1024
