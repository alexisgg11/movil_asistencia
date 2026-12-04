package com.example.movil_final.ui.export

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val PDF = "application/pdf"
internal const val EXCEL = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
internal data class DocumentFile(val name: String, val type: String, val bytes: ByteArray)
internal typealias SaveDocument = (DocumentFile) -> Unit

@Composable
internal fun documentSaver(message: (String) -> Unit): SaveDocument {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<DocumentFile?>(null) }
    val write: (Uri?) -> Unit = { uri ->
        val item = file
        file = null
        if (uri != null && item != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(item.bytes) }
                    }.isSuccess
                }
                message(if (saved) "Archivo guardado." else "No se pudo guardar el archivo.")
            }
        }
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PDF), write)
    val excel = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(EXCEL), write)
    return { item ->
        if (file == null) {
            file = item
            runCatching { if (item.type == PDF) pdf.launch(item.name) else excel.launch(item.name) }
                .onFailure { file = null; message("No se pudo abrir el selector de archivos.") }
        }
    }
}
