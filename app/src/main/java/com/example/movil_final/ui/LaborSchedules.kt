package com.example.movil_final.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.movil_final.data.StationLocation
import com.example.movil_final.domain.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.ceil
import kotlinx.coroutines.launch

private val days = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
private val shortDays = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")

internal fun localToday(): LocalDate = LocalDate.now(laborZone)

@Composable
internal fun LaborSchedulePane(worker: WorkerRecord, state: LaborState, model: LaborViewModel,
                               save: SaveDocument, editable: Boolean) {
    var schedule by remember(worker.form.dni) { mutableStateOf<WorkSchedule?>(null) }
    var editing by rememberSaveable(worker.form.dni) { mutableStateOf(false) }
    var expanded by rememberSaveable(worker.form.dni) { mutableStateOf(false) }
    val today = localToday()
    LaunchedEffect(worker.form.dni) {
        model.withAccount({ schedule(it, worker.form.dni, today) }) { schedule = it }
    }
    val download = {
        val date = schedule?.since ?: today
        model.withAccount({ schedulePdf(it, worker.form.dni, date) }) {
            save(DocumentFile("horario-${worker.form.dni}.pdf", PDF, it))
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Horario semanal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            schedule?.let { Text("Vigente desde ${it.since.displayDate()}", color = MutedBlue, style = MaterialTheme.typography.bodySmall) }
        }
        if (editable) IconButton({ editing = true }, enabled = !state.busy) {
            AppIcon(Symbol.Edit, description = "Editar horario")
        }
        IconButton(download, enabled = !state.busy && schedule != null) {
            AppIcon(Symbol.Download, description = "Descargar PDF")
        }
    }
    schedule?.let { WeeklyGrid(it, false) { expanded = true } }
        ?: Text("Aún no hay un horario vigente.", color = MutedBlue)
    if (editing) {
        ScheduleEditor(schedule, state, { editing = false }) { updated ->
            model.withAccount({ saveSchedule(it, worker.form.dni, updated) }) {
                schedule = it
                editing = false
            }
        }
    }
    if (expanded) schedule?.let { value ->
        FullSchedule(worker.name, value, { expanded = false },
            if (editable) { { expanded = false; editing = true } } else null, download)
    }
}

@Composable
internal fun TodaySchedule(worker: WorkerRecord, state: LaborState, model: LaborViewModel, save: SaveDocument) {
    val today = localToday()
    var schedule by remember { mutableStateOf<WorkSchedule?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(worker.form.dni) { model.withAccount({ schedule(it, worker.form.dni, today) }) { schedule = it } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Horario de hoy", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        IconButton({ expanded = true }, enabled = schedule != null && !state.busy) {
            AppIcon(Symbol.Calendar, description = "Horario semanal")
        }
    }
    val times = schedule?.days?.firstOrNull { it.day == today.dayOfWeek.value }
    if (times == null) Text("Sin turno programado.", color = MutedBlue)
    else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DetailValue("Entrada", times.entry.toString())
        DetailValue("Salida", times.exit.toString())
    }
    if (expanded) schedule?.let { value ->
        FullSchedule(worker.name, value, { expanded = false }, null) {
            model.withAccount({ schedulePdf(it, worker.form.dni, value.since) }) {
                save(DocumentFile("horario-${worker.form.dni}.pdf", PDF, it))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WeeklyGrid(schedule: WorkSchedule, wide: Boolean, expand: (() -> Unit)? = null) {
    val height = if (wide) 176.dp else 292.dp
    val firstHour = schedule.days.minOfOrNull { it.entry.hour } ?: 7
    val lastMinute = schedule.days.maxOfOrNull { minute(it.exit, it.entry) } ?: (20 * 60)
    val limitHour = ceil(lastMinute / 60.0).toInt().coerceAtLeast(firstHour + 2)
    val hours = limitHour - firstHour
    val color = Color(0xFFB9DBF5)
    val border = MaterialTheme.colorScheme.outlineVariant
    val shape = RoundedCornerShape(8.dp)
    val interaction = if (expand == null) Modifier else Modifier.combinedClickable(onClick = {},
        onLongClickLabel = "Ampliar horario", onLongClick = expand)
    Row(Modifier.fillMaxWidth().clip(shape).border(1.dp, border, shape).then(interaction)) {
        Column(Modifier.width(if (wide) 52.dp else 34.dp)) {
            Spacer(Modifier.height(29.dp))
            Box(Modifier.fillMaxWidth().height(height)) {
                val step = if (hours > 8) 2 else 1
                (firstHour until limitHour step step).forEach { hour ->
                    Text("${hour % 24}:00", Modifier.offset(y = height * ((hour - firstHour).toFloat() / hours))
                        .padding(start = 3.dp), fontSize = if (wide) 11.sp else 8.sp, color = MutedBlue)
                }
            }
        }
        for (index in 1..7) {
            val day = schedule.days.firstOrNull { it.day == index }
            Column(Modifier.weight(1f)) {
                Text(if (wide) days[index - 1] else shortDays[index - 1],
                    Modifier.fillMaxWidth().height(29.dp).background(Color(0xFFEAF1FA)).padding(top = 5.dp),
                    color = DeepBlue, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold,
                    fontSize = if (wide) 12.sp else 9.sp, maxLines = 1)
                Box(Modifier.fillMaxWidth().height(height).border(.5.dp, border)) {
                    if (day == null) {
                        Text(if (wide) "Descanso" else "—", Modifier.align(Alignment.Center), fontSize = 9.sp, color = MutedBlue)
                    } else if (day.breakStart == null || day.breakEnd == null) {
                        ShiftBlock(day.entry, day.exit, day.entry, firstHour, hours, height, color, wide)
                    } else {
                        ShiftBlock(day.entry, day.breakStart, day.entry, firstHour, hours, height, color, wide)
                        ShiftBlock(day.breakEnd, day.exit, day.entry, firstHour, hours, height, color, wide)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShiftBlock(start: LocalTime, end: LocalTime, reference: LocalTime, first: Int, hours: Int,
                       axis: Dp, color: Color, wide: Boolean) {
    val base = minute(start, reference)
    val amount = minute(end, reference) - base
    val offset = axis * ((base - first * 60).toFloat() / (hours * 60))
    val size = axis * (amount.toFloat() / (hours * 60))
    Box(Modifier.fillMaxWidth().offset(y = offset).height(size).padding(1.dp)
        .clip(RoundedCornerShape(4.dp)).background(color), contentAlignment = Alignment.Center) {
        Text(if (wide) "$start – $end" else "$start\n$end", textAlign = TextAlign.Center, color = DeepBlue,
            fontSize = if (wide) 10.sp else 8.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold)
    }
}

private fun minute(at: LocalTime, reference: LocalTime): Int =
    at.toSecondOfDay() / 60 + if (at.isBefore(reference)) 1440 else 0

@Composable
private fun FullSchedule(name: String, schedule: WorkSchedule, close: () -> Unit,
                         edit: (() -> Unit)?, download: () -> Unit) {
    val activity = LocalContext.current.activityOrNull()
    DisposableEffect(activity) {
        val original = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        onDispose { if (original != null) activity.requestedOrientation = original }
    }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Horario semanal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Vigente desde ${schedule.since.displayDate()}", color = MutedBlue, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(name, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        Row {
                            edit?.let { IconButton(it) { AppIcon(Symbol.Edit, description = "Editar horario") } }
                            IconButton(download) { AppIcon(Symbol.Download, description = "Descargar PDF") }
                            IconButton(close) { AppIcon(Symbol.Close, description = "Cerrar horario") }
                        }
                    }
                }
                WeeklyGrid(schedule, true)
            }
        }
    }
}

private tailrec fun Context.activityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activityOrNull()
    else -> null
}

private data class EditableDay(val active: Boolean, val start: String, val end: String, val pause: Boolean,
                               val pauseStart: String, val pauseEnd: String) {
    fun workDay(day: Int): WorkDay? {
        if (!active) return null
        val entry = start.hourOrNull() ?: return null
        val exit = end.hourOrNull() ?: return null
        val from = if (pause) pauseStart.hourOrNull() ?: return null else null
        val until = if (pause) pauseEnd.hourOrNull() ?: return null else null
        return WorkDay(day, entry, exit, from, until)
    }
}

@Composable
private fun ScheduleEditor(schedule: WorkSchedule?, state: LaborState, close: () -> Unit, submit: (WorkSchedule) -> Unit) {
    var date by remember { mutableStateOf(schedule?.since ?: localToday()) }
    var calendar by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(schedule != null && schedule.days.map { it.copy(day = 1) }.distinct().size > 1) }
    val blank = EditableDay(false, "08:00", "17:00", false, "13:00", "14:00")
    var draft by remember {
        mutableStateOf((1..7).associateWith { index ->
            schedule?.days?.firstOrNull { it.day == index }?.let { day ->
                EditableDay(true, day.entry.toString(), day.exit.toString(), day.breakStart != null,
                    day.breakStart?.toString() ?: "13:00", day.breakEnd?.toString() ?: "14:00")
            } ?: blank.copy(active = schedule == null && index <= 5)
        })
    }
    var common by remember { mutableStateOf(draft.values.firstOrNull { it.active } ?: blank.copy(active = true)) }
    var selected by remember { mutableStateOf(draft.filterValues { it.active }.keys.toSet()) }
    var open by remember { mutableIntStateOf(0) }
    val entries = if (custom) draft.filterValues { it.active } else selected.associateWith { common.copy(active = true) }
    val converted = entries.mapNotNull { (key, value) -> value.workDay(key) }
    val kept = if (custom) emptyList() else schedule?.days.orEmpty().filterNot { it.day in selected }
    LaborDialog("Editar horario", close, actions = {
        TextButton(close) { Text("Cancelar") }
        Button({ submit(WorkSchedule(date, (converted + kept).sortedBy { it.day })) },
            enabled = !state.busy && converted.size == entries.size) {
            Text("Guardar horario")
        }
    }) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(!custom, { custom = false }, SegmentedButtonDefaults.itemShape(0, 2), label = { Text("Horario fijo") })
            SegmentedButton(custom, { custom = true }, SegmentedButtonDefaults.itemShape(1, 2), label = { Text("Personalizado") })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Vigente desde", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            OutlinedButton({ calendar = true }) {
                AppIcon(Symbol.Calendar, Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text(date.displayDate())
            }
        }
        if (!custom) {
            Text("Días a los que aplica", fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                shortDays.forEachIndexed { i, name ->
                    FilterChip(i + 1 in selected, { selected = if (i + 1 in selected) selected - (i + 1) else selected + (i + 1) },
                        label = { Text(name, fontSize = 9.sp, maxLines = 1) }, modifier = Modifier.weight(1f))
                }
            }
            DayFields(common, { common = it }, false)
        } else {
            days.forEachIndexed { i, label ->
                val key = i + 1
                val detail = draft.getValue(key)
                OutlinedButton({ open = if (open == key) 0 else key }, modifier = Modifier.fillMaxWidth()) {
                    Text(label, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    Text(if (detail.active) "${detail.start}   ${detail.end}" else "Descanso", color = MaterialTheme.colorScheme.primary)
                }
                if (open == key) DayFields(detail, { draft = draft + (key to it) }, true)
            }
        }
    }
    if (calendar) SingleDayDatePicker(date, { calendar = false }) { date = it; calendar = false }
}

@Composable
private fun DayFields(value: EditableDay, update: (EditableDay) -> Unit, showActive: Boolean) {
    if (showActive) Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Laborable", Modifier.weight(1f)); Switch(value.active, { update(value.copy(active = it)) })
    }
    if (!value.active) return
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        HourField("Entrada", value.start, { update(value.copy(start = it)) }, Modifier.weight(1f))
        HourField("Salida", value.end, { update(value.copy(end = it)) }, Modifier.weight(1f))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Tiene pausa", Modifier.weight(1f)); Switch(value.pause, { update(value.copy(pause = it)) })
    }
    if (value.pause) Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        HourField("Inicio", value.pauseStart, { update(value.copy(pauseStart = it)) }, Modifier.weight(1f))
        HourField("Fin", value.pauseEnd, { update(value.copy(pauseEnd = it)) }, Modifier.weight(1f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SingleDayDatePicker(date: LocalDate, dismiss: () -> Unit, choose: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(onDismissRequest = dismiss, confirmButton = {
        TextButton({ state.selectedDateMillis?.let { choose(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } }) {
            Text("Aplicar")
        }
    }, dismissButton = { TextButton(dismiss) { Text("Cancelar") } }) {
        DatePicker(state)
    }
}

@Composable
internal fun StationSettings(state: LaborState, model: LaborViewModel, close: () -> Unit) {
    var policy by remember { mutableStateOf(StationPolicy()) }
    var lat by remember { mutableStateOf("") }
    var lng by remember { mutableStateOf("") }
    var radius by remember { mutableStateOf("100") }
    var advance by remember { mutableStateOf("30") }
    var tolerance by remember { mutableStateOf("10") }
    var start by remember { mutableStateOf("07:00") }
    var end by remember { mutableStateOf("20:00") }
    var help by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val location = remember(context) { StationLocation(context) }
    fun currentLocation() {
        scope.launch {
            runCatching { location.current() }.onSuccess { position ->
                lat = position.latitude.toString()
                lng = position.longitude.toString()
            }.onFailure { model.notify(it.message ?: "No se pudo obtener la ubicación.") }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (location.allowed) currentLocation() else model.notify("Permite la ubicación para usar tu posición.")
    }
    LaunchedEffect(Unit) {
        model.withAccount({ policy(it) }) { current ->
            current?.let {
                policy = it
                lat = it.latitude.toString()
                lng = it.longitude.toString()
                radius = it.radius.toString()
                advance = it.advance.toString()
                tolerance = it.tolerance.toString()
                start = it.opens.toString()
                end = it.closes.toString()
            }
        }
    }
    val point = lat.toDoubleOrNull()
    val meridian = lng.toDoubleOrNull()
    val meters = radius.toIntOrNull()
    val opening = start.hourOrNull()
    val closing = end.hourOrNull()
    val anticipated = advance.toIntOrNull()
    val margin = tolerance.toIntOrNull()
    val current = if (point != null && meridian != null && meters != null && opening != null && closing != null &&
        anticipated != null && margin != null && policy.location.isNotBlank()) {
        policy.copy(latitude = point, longitude = meridian, radius = meters, opens = opening,
            closes = closing, advance = anticipated, tolerance = margin)
    } else null
    LaborDialog("Configuración de asistencias", close, actions = {
        TextButton(close) { Text("Cancelar") }
        Button({ current?.let { value -> model.withAccount({ savePolicy(it, value) }) { close() } } },
            enabled = current != null && !state.busy) { Text("Guardar") }
    }) {
        LineField("Sede", policy.location, { policy = policy.copy(location = it) })
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            HourField("Inicio", start, { start = it }, Modifier.weight(1f))
            HourField("Fin", end, { end = it }, Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            LineField("Abrir asistencia (min)", advance, { advance = it.filter(Char::isDigit).take(3) },
                Modifier.weight(1f), KeyboardType.Number)
            TextButton({ help = true }) { Text("ⓘ") }
        }
        LineField("Tolerancia general (min)", tolerance, { tolerance = it.filter(Char::isDigit).take(3) }, keyboard = KeyboardType.Number)
        Text("Ubicación de la sede", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            LineField("Latitud", lat, { lat = it }, Modifier.weight(1f), KeyboardType.Decimal)
            LineField("Longitud", lng, { lng = it }, Modifier.weight(1f), KeyboardType.Decimal)
        }
        TextButton({
            if (location.allowed) currentLocation()
            else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }) { Text("Usar mi ubicación") }
        LineField("Radio (metros)", radius, { radius = it.filter(Char::isDigit).take(5) }, keyboard = KeyboardType.Number)
    }
    if (help) AlertDialog(onDismissRequest = { help = false }, title = { Text("Abrir asistencia") },
        text = { Text("Son los minutos de anticipación permitidos tanto para la entrada como para la salida.") },
        confirmButton = { TextButton({ help = false }) { Text("Entendido") } })
}

@Composable
private fun HourField(label: String, value: String, change: (String) -> Unit, modifier: Modifier) {
    LineField(label, value, { raw ->
        val filtered = raw.filter { it in '0'..'9' || it == ':' }.take(5)
        change(if (filtered.length == 4 && ':' !in filtered) filtered.take(2) + ":" + filtered.takeLast(2) else filtered)
    }, modifier, KeyboardType.Number)
}

private fun String.hourOrNull(): LocalTime? = runCatching { LocalTime.parse(this) }.getOrNull()
