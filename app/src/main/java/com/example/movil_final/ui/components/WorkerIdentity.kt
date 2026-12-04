package com.example.movil_final.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.movil_final.domain.*
import com.example.movil_final.domain.model.WorkerRecord
import com.example.movil_final.ui.navigation.LaborViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun WorkerIdentity(worker: WorkerRecord, picture: ByteArray?, photo: (() -> Unit)? = null) {
    Surface(Modifier.fillMaxWidth(), color = Color(0xFFF7FAFE), shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFFE5EDF6))) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 11.dp).heightIn(min = 74.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(if (photo == null) Modifier else Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = photo)) {
                LaborAvatar(picture, worker.name, 68)
                if (photo != null) {
                    Surface(Modifier.align(Alignment.BottomEnd).size(26.dp), shape = RoundedCornerShape(13.dp),
                        color = MaterialTheme.colorScheme.primary) {
                        Box(contentAlignment = Alignment.Center) {
                            AppIcon(Symbol.Camera, Modifier.size(15.dp), Color.White, "Cambiar foto")
                        }
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(worker.name, fontWeight = FontWeight(650), fontSize = 19.sp, lineHeight = 24.sp, color = DeepBlue)
                worker.job?.let { Text(it, color = MutedBlue, style = MaterialTheme.typography.bodySmall) }
                if (worker.form.phone.isNotBlank()) Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(Symbol.Phone, Modifier.size(14.dp), MutedBlue)
                    Text("${worker.form.prefix} ${worker.form.phone}", color = MutedBlue,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
internal fun workerPhoto(worker: WorkerRecord, model: LaborViewModel): ByteArray? {
    val dni = worker.form.dni
    val id = worker.photo ?: worker.officialPhoto
    var bytes by remember(dni, id) { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(dni, id) { bytes = id?.let { model.workerPhoto(dni, it) } }
    return bytes
}

@Composable
internal fun imagePicker(model: LaborViewModel, receive: (ByteArray) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val image = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val output = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        while (output.size() <= 5 * 1024 * 1024) {
                            val count = input.read(chunk)
                            if (count < 0) break
                            output.write(chunk, 0, count)
                        }
                        output.toByteArray().takeIf { it.isNotEmpty() && it.size <= 5 * 1024 * 1024 }
                    }
                }.getOrNull()
            }
            if (image == null) model.notify("Selecciona una imagen de hasta 5 MB.") else receive(image)
        }
    }
    return { launcher.launch("image/*") }
}
