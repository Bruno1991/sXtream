package com.saile.sxtream.ui.design

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
actual fun rememberTextFilePicker(
    content: suspend () -> String?,
    onSaved: (Boolean) -> Unit,
    onLoaded: (String?) -> Unit,
): TextFilePicker {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val currentContent by rememberUpdatedState(content)
    val saved by rememberUpdatedState(onSaved)
    val loaded by rememberUpdatedState(onLoaded)
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val text = currentContent()
                saved(text != null && withContext(Dispatchers.IO) { context.write(uri, text) })
            }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { loaded(withContext(Dispatchers.IO) { context.read(uri) }) }
    }
    return remember(create, pick) {
        object : TextFilePicker {
            override fun save(fileName: String) = opens { create.launch(fileName) }

            // Nem todo gerenciador de arquivos reconhece .json: mostra todos.
            override fun open() = opens { pick.launch(arrayOf("*/*")) }
        }
    }
}

private fun opens(launch: () -> Unit): Boolean = try {
    launch()
    true
} catch (_: ActivityNotFoundException) {
    false
}

private fun Context.write(uri: Uri, text: String): Boolean = runCatching {
    contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.encodeToByteArray()) }
}.isSuccess

private fun Context.read(uri: Uri): String? = runCatching {
    contentResolver.openInputStream(uri)!!.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val size = input.read(buffer)
            if (size < 0) break
            out.write(buffer, 0, size)
            if (out.size() > MAX_TEXT_FILE_BYTES) return null
        }
        out.toByteArray().decodeToString()
    }
}.getOrNull()
