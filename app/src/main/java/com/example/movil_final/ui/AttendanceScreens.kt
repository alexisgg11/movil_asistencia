package com.example.movil_final.ui

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.movil_final.data.QrCodec
import com.example.movil_final.domain.Entry
import com.example.movil_final.domain.LimaZone
import kotlinx.coroutines.delay

@Composable
fun PersonalQrScreen(state: AppState, model: AppViewModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, model, state.session?.token) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { model.maintainPersonalQr() }
    }

    val qr = state.personalQr
    var now by remember(qr) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(qr) {
        while (qr != null && now < qr.deadline) {
            delay((qr.deadline - now).coerceAtMost(250))
            now = SystemClock.elapsedRealtime()
        }
    }
    val remaining = (qr?.deadline ?: 0) - now
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { SectionHeading("Mi QR") }
        item {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = DeepBlue, contentColor = Color.White) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Surface(Modifier.widthIn(max = 270.dp).fillMaxWidth().aspectRatio(1f),
                        shape = RoundedCornerShape(11.dp), color = Color.White) {
                        Box(contentAlignment = Alignment.Center) {
                            when {
                                qr != null && remaining > 0 -> {
                                    val bitmap = remember(qr.content) { qrImage(qr.content) }
                                    Image(bitmap, "Código QR personal", Modifier.fillMaxSize())
                                }
                                state.qrError != null -> Text(state.qrError, Modifier.padding(16.dp),
                                    color = DeepBlue, textAlign = TextAlign.Center)
                                else -> CircularProgressIndicator()
                            }
                        }
                    }
                    Text(if (remaining > 0) "Vence en ${(remaining + 999) / 1000} s" else "Renovando QR…",
                        style = MaterialTheme.typography.titleMedium)
                    Text("Muestra tu QR al administrador para registrar tu asistencia.",
                        style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

internal fun qrImage(content: String): ImageBitmap {
    val matrix = QrCodec.encode(content, 504)
    val pixels = IntArray(matrix.width * matrix.height) { position ->
        if (matrix[position % matrix.width, position / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

@Composable
fun HistoryScreen(history: List<Entry>?, enabled: Boolean, refresh: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionHeading("Mis asistencias", refresh, enabled) }
        when {
            history == null -> item { if (enabled) EmptyCard("Pulsa Actualizar para consultar tus asistencias.") }
            history.isEmpty() -> item { EmptyCard("Tus marcaciones aparecerán aquí cuando el administrador registre tu asistencia.") }
            else -> items(history, key = { it.jornadaId }) { entry -> HistoryRow(entry) }
        }
    }
}

@Composable
private fun HistoryRow(entry: Entry) {
    ContentCard {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(Modifier.size(40.dp), shape = RoundedCornerShape(10.dp), color = Color(0xFFE5F5EC)) {
                Box(contentAlignment = Alignment.Center) { AppIcon(Symbol.Check, color = SuccessGreen) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(entry.jornada, style = MaterialTheme.typography.titleMedium, color = DeepBlue)
                Text(entry.markedAt.atZone(LimaZone).toLocalDate().displayDate(), color = MutedBlue,
                    style = MaterialTheme.typography.bodySmall)
            }
            Text(entry.markedAt.displayTime(), style = MaterialTheme.typography.labelLarge, color = DeepBlue)
        }
    }
}
