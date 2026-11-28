package com.example.movil_final.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.movil_final.data.StationLocation
import com.example.movil_final.domain.StationPolicy
import java.time.LocalTime
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class AttendanceHelp(val label: String, val explanation: String) {
    ADVANCE("Abrir asistencia", "Minutos de anticipación para registrar la entrada y la salida según el horario de cada trabajador."),
    TOLERANCE("Tolerancia general", "Minutos después de la hora de entrada que todavía cuentan como asistencia a tiempo.")
}

@Composable
internal fun StationSettings(state: LaborState, model: LaborViewModel, close: () -> Unit) {
    var policy by remember { mutableStateOf(StationPolicy()) }
    var point by remember { mutableStateOf<StationPoint?>(null) }
    var name by remember { mutableStateOf("") }
    var radius by remember { mutableStateOf("100") }
    var advance by remember { mutableStateOf("30") }
    var tolerance by remember { mutableStateOf("10") }
    var ready by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf<AttendanceHelp?>(null) }
    var chooseLocation by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        model.withAccount({ policy(it) }) { current ->
            if (current != null) {
                policy = current
                point = StationPoint(current.latitude, current.longitude)
                name = current.location
                radius = current.radius.toString()
                advance = current.advance.toString()
                tolerance = current.tolerance.toString()
            }
            ready = true
        }
    }

    val meters = radius.toIntOrNull()?.takeIf { it in 1..10_000 }
    val minutes = advance.toIntOrNull()?.takeIf { it in 0..240 }
    val margin = tolerance.toIntOrNull()?.takeIf { it in 0..240 }
    val current = point?.let { position ->
        if (name.isBlank() || meters == null || minutes == null || margin == null) null
        else policy.copy(location = name.trim(), latitude = position.latitude, longitude = position.longitude,
            radius = meters, advance = minutes, tolerance = margin)
    }

    LaborDialog("Configuración de asistencias", close, busy = state.busy, message = state.message, actions = {
        SecondaryAction("Cancelar", close, enabled = !state.busy)
        PrimaryAction("Guardar", {
            current?.let { chosen -> model.withAccount({ savePolicy(it, chosen) }) { close() } }
        }, enabled = ready && current != null && !state.busy)
    }) {
        Text("Horario de marcación", style = MaterialTheme.typography.titleSmall, color = DeepBlue)
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            LaborTimeField("Inicio", policy.opens, { policy = policy.copy(opens = it) }, Modifier.weight(1f), ready)
            LaborTimeField("Fin", policy.closes, { policy = policy.copy(closes = it) }, Modifier.weight(1f), ready)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.Bottom) {
            LaborField("Abrir asistencia", advance, { advance = it.digits(3) }, Modifier.weight(1f),
                enabled = ready, keyboard = KeyboardType.Number, suffix = "min", help = { help = AttendanceHelp.ADVANCE },
                error = "Entre 0 y 240 min.".takeIf { minutes == null })
            LaborField("Tolerancia general", tolerance, { tolerance = it.digits(3) }, Modifier.weight(1f),
                enabled = ready, keyboard = KeyboardType.Number, suffix = "min", help = { help = AttendanceHelp.TOLERANCE },
                error = "Entre 0 y 240 min.".takeIf { margin == null })
        }
        Text("Ubicación de la sede", style = MaterialTheme.typography.titleSmall, color = DeepBlue)
        if (ready) {
            Box(Modifier.fillMaxWidth().height(129.dp).clip(RoundedCornerShape(9.dp))) {
                StationMap(point, meters ?: 100, Modifier.matchParentSize())
                if (name.isNotBlank()) {
                    Surface(Modifier.align(Alignment.TopStart).padding(7.dp).widthIn(max = 160.dp),
                        color = Color.White, shape = RoundedCornerShape(5.dp)) {
                        Text(name, Modifier.padding(horizontal = 7.dp, vertical = 3.dp), color = DeepBlue,
                            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            LaborField("Sede", name, { name = it.take(120) }, Modifier.weight(2f), enabled = ready)
            LaborField("Radio", radius, { radius = it.digits(5) }, Modifier.weight(1f), enabled = ready,
                keyboard = KeyboardType.Number, suffix = "m", error = "De 1 a 10 000 m.".takeIf { meters == null })
        }
        SecondaryAction("Cambiar ubicación", { chooseLocation = true }, Modifier.fillMaxWidth(),
            enabled = ready && !state.busy, icon = Symbol.Pin)
    }

    help?.let { item ->
        val dismiss = { help = null }
        LaborDialog(item.label, dismiss, actions = { PrimaryAction("Entendido", dismiss) }) {
            Text(item.explanation, color = MutedBlue)
            if (item == AttendanceHelp.ADVANCE) {
                Text("Con 30 min, una entrada a las 08:00 abre a las 07:30 y una salida a las 17:00 abre a las 16:30.",
                    color = MutedBlue)
            }
        }
    }
    if (chooseLocation) {
        StationLocationDialog(name, point, radius, { chooseLocation = false }) { updatedName, updatedPoint, updatedRadius ->
            name = updatedName
            point = updatedPoint
            radius = updatedRadius.toString()
            chooseLocation = false
        }
    }
}

@Composable
private fun StationLocationDialog(
    initialName: String, initialPoint: StationPoint?, initialRadius: String, close: () -> Unit,
    select: (String, StationPoint, Int) -> Unit
) {
    val context = LocalContext.current
    val location = remember(context) { StationLocation(context) }
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initialName) }
    var point by remember { mutableStateOf(initialPoint) }
    var radius by remember { mutableStateOf(initialRadius) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val meters = radius.toIntOrNull()?.takeIf { it in 1..10_000 }

    fun locate() {
        scope.launch {
            busy = true
            message = null
            try {
                val position = location.current()
                point = StationPoint(position.latitude, position.longitude)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = error.message ?: "Elige la ubicación en el mapa."
            } finally {
                busy = false
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (location.allowed) locate() else message = "Permite el acceso a la ubicación o elige un punto en el mapa."
    }

    LaborDialog("Ubicación de la sede", close, message = message, actions = {
        SecondaryAction("Cancelar", close)
        PrimaryAction("Confirmar ubicación", {
            val chosen = point
            if (chosen != null && meters != null) select(name.trim(), chosen, meters)
        }, enabled = !busy && name.isNotBlank() && point != null && meters != null)
    }) {
        LaborField("Nombre de la sede", name, { name = it.take(120) })
        StationMap(point, meters ?: 100, Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(9.dp))) {
            point = it
            message = null
        }
        SecondaryAction("Usar mi ubicación", {
            if (location.allowed) locate()
            else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }, Modifier.fillMaxWidth(), enabled = !busy, icon = Symbol.Pin)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LaborField("Radio permitido", radius, { radius = it.digits(5) },
            keyboard = KeyboardType.Number, suffix = "m", error = "De 1 a 10 000 m.".takeIf { meters == null })
    }
}

@Composable
internal fun LaborTimeField(
    label: String, value: LocalTime, change: (LocalTime) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(), enabled: Boolean = true
) {
    var picker by remember { mutableStateOf(false) }
    LaborSelect(label, value.displayHour(), { picker = true }, modifier, enabled, symbol = Symbol.Clock)
    if (picker) PickLaborTime(label, value, { picker = false }) { change(it); picker = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickLaborTime(label: String, value: LocalTime, close: () -> Unit, choose: (LocalTime) -> Unit) {
    val time = rememberTimePickerState(initialHour = value.hour, initialMinute = value.minute, is24Hour = true)
    LaborDialog("Hora de ${label.lowercase()}", close, actions = {
        SecondaryAction("Cancelar", close)
        PrimaryAction("Aplicar", { choose(LocalTime.of(time.hour, time.minute)) })
    }) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimeInput(time) }
    }
}

internal fun LocalTime.displayHour(): String = String.format(Locale.ROOT, "%02d:%02d", hour, minute)
private fun String.digits(maximum: Int) = filter { it in '0'..'9' }.take(maximum)
