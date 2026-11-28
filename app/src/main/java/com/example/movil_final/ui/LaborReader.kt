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
import com.example.movil_final.data.StationLocation
import com.example.movil_final.domain.PunchType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

internal val laborZone = ZoneId.of("America/Lima")
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(laborZone)
private val dateFormat = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.forLanguageTag("es-PE")).withZone(laborZone)

internal fun Instant.punchTime(): String = clockFormat.format(this)

@Composable
internal fun LaborReader(state: LaborState, model: LaborViewModel) {
    val context = LocalContext.current
    val position = remember(context) { StationLocation(context) }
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

    val scanning = !state.busy && state.pending == null && state.mark == null && waiting == null
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.padding(top = 3.dp, bottom = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Marcar asistencia", fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight(650),
                textAlign = TextAlign.Center, color = DeepBlue)
            Text(clock.punchTime(), color = DeepBlue, style = MaterialTheme.typography.headlineLarge.copy(
                fontSize = 52.sp, lineHeight = 63.sp, fontWeight = FontWeight(680),
                letterSpacing = (-1.8).sp, fontFeatureSettings = "tnum"
            ))
            Text(dateFormat.format(clock).lowercase(Locale.forLanguageTag("es-PE")).replaceFirstChar { it.titlecase() },
                fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight(550),
                color = MutedBlue, textAlign = TextAlign.Center)
        }
        QrScanner(scanning, ::scan)
        if (scanning) WaitingForQr()
    }
    state.pending?.let { pending ->
        val close = { if (!state.busy) model.dismissMark() }
        LaborDialog("Verificar carné", close, busy = state.busy, message = state.message, actions = {
            SecondaryAction("Cancelar", close, enabled = !state.busy)
            PrimaryAction(if (pending.type == PunchType.ENTRADA) "Confirmar entrada" else "Confirmar salida",
                { model.confirm(position::current) }, enabled = !state.busy && state.photo != null)
        }) {
            MarkIdentity(state.photo, pending.name, pending.job, pending.area)
            Text("Comprueba que la foto coincida con la persona que presenta el carné.", color = MutedBlue)
        }
    }
    state.mark?.let { mark ->
        val entry = mark.type == PunchType.ENTRADA
        val identity = state.confirmedPerson
        LaunchedEffect(mark) {
            delay(10_000)
            model.dismissMark()
        }
        LaborDialog(if (entry) "Entrada registrada" else "Salida registrada", model::dismissMark,
            actions = { PrimaryAction("Listo", model::dismissMark) }) {
            MarkIdentity(state.photo, mark.name, mark.job ?: identity?.job, mark.area ?: identity?.area, size = 48)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(if (entry) "Hora de entrada" else "Hora de salida", color = MutedBlue)
                    Text(mark.timestamp.punchTime(), color = DeepBlue, style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 33.sp, lineHeight = 40.sp, letterSpacing = (-.5).sp, fontFeatureSettings = "tnum"
                    ))
                }
                if (entry && mark.lateMinutes > 0) {
                    Surface(color = Color(0xFFFFF1D4), shape = RoundedCornerShape(24.dp)) {
                        Text("Tardanza", Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                            color = Color(0xFF8D5707), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InformationRow(Symbol.Identity, "Origen de la marcación", if (mark.source == "CARNE") "Carné QR" else "Celular")
            mark.stationIp?.let { InformationRow(Symbol.Qr, "IP del lector", it) }
            mark.workerIp?.let { InformationRow(Symbol.Phone, "IP del celular", it) }
        }
    }
}

@Composable
private fun MarkIdentity(photo: ByteArray?, name: String, job: String?, area: String?, size: Int = 72) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        LaborAvatar(photo, name, size)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, color = DeepBlue, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            job?.let { Text(it, color = MutedBlue, style = MaterialTheme.typography.bodySmall) }
            area?.let { Text(it, color = MutedBlue, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun WaitingForQr() {
    val animation = rememberInfiniteTransition(label = "espera")
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics { contentDescription = "Esperando un código" }) {
        Text("Esperando un código", color = MutedBlue, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(end = 3.dp))
        repeat(3) { index ->
            val shift by animation.animateFloat(0f, -5f,
                infiniteRepeatable(tween(350, delayMillis = 55 * index), RepeatMode.Reverse), label = "punto-$index")
            Box(Modifier.offset(y = shift.dp).size(5.dp).background(DeepBlue, RoundedCornerShape(100)))
        }
    }
}

@Composable
internal fun LaborAvatar(
    photo: ByteArray?,
    name: String,
    size: Int = 56,
    background: Color = Color(0xFFE7F0FB),
    foreground: Color = Color(0xFF235785)
) {
    val bitmap = remember(photo) { photo?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.size(size.dp).clip(shape).background(background),
        contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(bitmap, "Foto de $name", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(name.split(' ').filter(String::isNotBlank).take(2).joinToString("") { it.take(1).uppercase() },
                color = foreground, fontWeight = FontWeight(650))
        }
    }
}
