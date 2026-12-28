package com.saile.sxtream.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@Composable
actual fun rememberTextFilePicker(
    content: suspend () -> String?,
    onSaved: (Boolean) -> Unit,
    onLoaded: (String?) -> Unit,
): TextFilePicker {
    val scope = rememberCoroutineScope()
    val currentContent by rememberUpdatedState(content)
    val saved by rememberUpdatedState(onSaved)
    val loaded by rememberUpdatedState(onLoaded)
    return remember {
        object : TextFilePicker {
            override fun save(fileName: String): Boolean {
                val file = choose("Salvar backup", FileDialog.SAVE, fileName) ?: return true
                scope.launch {
                    val text = currentContent()
                    saved(text != null && withContext(Dispatchers.IO) { runCatching { file.writeText(text) }.isSuccess })
                }
                return true
            }

            override fun open(): Boolean {
                val file = choose("Abrir backup", FileDialog.LOAD, "*.json") ?: return true
                scope.launch {
                    loaded(
                        withContext(Dispatchers.IO) {
                            runCatching { file.takeIf { it.length() <= MAX_TEXT_FILE_BYTES }?.readText() }.getOrNull()
                        },
                    )
                }
                return true
            }
        }
    }
}

private fun choose(title: String, mode: Int, fileName: String): File? {
    val dialog = FileDialog(null as Frame?, title, mode).apply {
        file = fileName
        isVisible = true
    }
    return dialog.file?.let { File(dialog.directory, it) }
}
