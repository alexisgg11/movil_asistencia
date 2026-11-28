package com.example.movil_final.ui

import android.Manifest
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.movil_final.BuildConfig
import com.example.movil_final.data.QrCodec
import com.example.movil_final.data.StationLocation
import com.example.movil_final.domain.PunchType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val laborZone = ZoneId.of("America/Lima")
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(laborZone)
private val dateFormat = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.forLanguageTag("es-PE")).withZone(laborZone)

internal fun Instant.punchTime(): String = clockFormat.format(this)

@Composable
internal fun LaborReader(state: LaborState, model: LaborViewModel) {
    val context = LocalContext.current
    val position = remember(context) { StationLocation(context) }
    val scope = rememberCoroutineScope()
    var clock by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            clock = Instant.now()
            delay(350)
        }
    }
    var waiting by remember { mutableStateOf<String?>(null) }
    val requestLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val code = waiting
        waiting = null
        if (code != null && position.allowed) model.scan(code, position::current)
        else model.notify("Permite la ubicación del puesto para marcar.")
    }
    fun scan(code: String) {
        if (position.allowed) model.scan(code, position::current)
        else if (waiting == null) {
            waiting = code
            requestLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    val importImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val decoded = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        BitmapFactory.decodeStream(input)?.let { bitmap ->
                            try {
                                val pixels = IntArray(bitmap.width * bitmap.height)
                                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                                QrCodec.decodeImage(pixels, bitmap.width, bitmap.height)
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }.getOrNull()
            }
            if (decoded == null) model.notify("No se encontró un QR legible en la imagen.") else scan(decoded)
        }
    }
    val scanning = !state.busy && state.pending == null && state.mark == null && waiting == null
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Marcar asistencia", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, color = DeepBlue)
        Text(clock.punchTime(), fontSize = 46.sp, lineHeight = 51.sp, fontWeight = FontWeight.Bold, color = DeepBlue)
        Text(dateFormat.format(clock).replaceFirstChar { it.titlecase(Locale.forLanguageTag("es-PE")) },
            style = MaterialTheme.typography.titleMedium, color = MutedBlue, textAlign = TextAlign.Center)
        QrScanner(scanning, ::scan)
        if (scanning) WaitingForQr()
        if (BuildConfig.DEBUG) {
            TextButton(onClick = { importImage.launch("image/*") }, enabled = scanning) { Text("Leer imagen QR") }
        }
    }
    state.pending?.let { pending ->
        AlertDialog(onDismissRequest = { if (!state.busy) model.dismissMark() },
            title = { Text("Verificar carné") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        LaborAvatar(state.photo, pending.name, 85)
                        Column {
                            Text(pending.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            pending.job?.let { Text(it, color = MutedBlue) }
                            pending.area?.let { Text(it, color = MutedBlue) }
                        }
                    }
                    Text("Comprueba que la foto coincida con la persona que presenta el carné.")
                }
            },
            confirmButton = {
                Button(onClick = { model.confirm(position::current) }, enabled = !state.busy && state.photo != null) {
                    Text(if (pending.type == PunchType.ENTRADA) "Confirmar entrada" else "Confirmar salida")
                }
            },
            dismissButton = { TextButton(model::dismissMark, enabled = !state.busy) { Text("Cancelar") } })
    }
    state.mark?.let { mark ->
        val entry = mark.type == PunchType.ENTRADA
        AlertDialog(onDismissRequest = model::dismissMark,
            title = { Text(if (entry) "Entrada registrada" else "Salida registrada") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(mark.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(mark.timestamp.punchTime(), style = MaterialTheme.typography.headlineMedium, color = DeepBlue)
                        if (entry && mark.lateMinutes > 0) {
                            Surface(color = Color(0xFFFFF0D0), shape = RoundedCornerShape(12.dp)) {
                                Text("Tardanza", Modifier.padding(horizontal = 11.dp, vertical = 5.dp), color = Color(0xFF785017))
                            }
                        }
                    }
                    HorizontalDivider()
                    Text(if (mark.source == "CARNE") "Origen: Carné QR" else "Origen: Celular")
                    mark.stationIp?.let { Text("IP del lector: $it", color = MutedBlue) }
                    mark.workerIp?.let { Text("IP del celular: $it", color = MutedBlue) }
                }
            },
            confirmButton = { Button(model::dismissMark) { Text("Listo") } })
    }
}

@Composable
private fun WaitingForQr() {
    val animation = rememberInfiniteTransition(label = "espera")
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics { contentDescription = "Esperando un código" }) {
        Text("Esperando un código", color = MutedBlue, modifier = Modifier.padding(end = 3.dp))
        repeat(3) { index ->
            val shift by animation.animateFloat(0f, -5f,
                infiniteRepeatable(tween(350, delayMillis = 55 * index), RepeatMode.Reverse), label = "punto-$index")
            Box(Modifier.offset(y = shift.dp).size(5.dp).background(DeepBlue, RoundedCornerShape(100)))
        }
    }
}

@Composable
internal fun LaborAvatar(photo: ByteArray?, name: String, size: Int = 56) {
    val bitmap = remember(photo) { photo?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    val shape = RoundedCornerShape(10.dp)
    Box(Modifier.size(size.dp).clip(shape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(bitmap, "Foto de $name", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(name.split(' ').filter(String::isNotBlank).take(2).joinToString("") { it.take(1).uppercase() },
                color = DeepBlue, fontWeight = FontWeight.Bold)
        }
    }
}
