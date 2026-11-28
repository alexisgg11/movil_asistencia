package com.example.movil_final.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.movil_final.domain.*
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.ceil

private val days = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
private val shortDays = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")

internal fun localToday(): LocalDate = LocalDate.now(laborZone)

@Composable
internal fun LaborSchedulePane(worker: WorkerRecord, state: LaborState, model: LaborViewModel,
                               save: SaveDocument, editable: Boolean) {
    var schedule by remember(worker.form.dni) { mutableStateOf<WorkSchedule?>(null) }
    var loaded by remember(worker.form.dni) { mutableStateOf(false) }
    var editing by rememberSaveable(worker.form.dni) { mutableStateOf(false) }
    var expanded by rememberSaveable(worker.form.dni) { mutableStateOf(false) }
    val today = localToday()
    LaunchedEffect(worker.form.dni) {
        model.withAccount({ schedule(it, worker.form.dni, today) }) { schedule = it; loaded = true }
    }
    val download = {
        val date = schedule?.since ?: today
        model.withAccount({ schedulePdf(it, worker.form.dni, date) }) {
            save(DocumentFile("horario-${worker.form.dni}.pdf", PDF, it))
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Horario semanal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            schedule?.let { Text("Vigente desde ${it.since.compactDate()}", color = MutedBlue, style = MaterialTheme.typography.bodySmall) }
        }
        if (editable) OutlinedIconButton({ editing = true }, enabled = loaded && !state.busy, shape = RoundedCornerShape(8.dp)) {
            AppIcon(Symbol.Edit, description = "Editar horario")
        }
        SecondaryAction("PDF", download, enabled = !state.busy && schedule != null, icon = Symbol.Download,
            modifier = Modifier.semantics { contentDescription = "Descargar PDF" })
    }
    schedule?.let { WeeklyGrid(it, false) { expanded = true } }
        ?: if (loaded) Text("Aún no hay un horario vigente.", color = MutedBlue) else Unit
    if (editing) {
        ScheduleEditor(worker.name, schedule, state, { editing = false }) { updated, fixed ->
            model.withAccount({ account ->
                val revised = if (fixed) {
                    val changed = updated.days.map { it.day }.toSet()
                    val retained = schedule(account, worker.form.dni, updated.since)?.days.orEmpty()
                        .filterNot { it.day in changed }
                    updated.copy(days = (updated.days + retained).sortedBy { it.day })
                } else updated
                saveSchedule(account, worker.form.dni, revised)
            }) {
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
internal fun TodaySchedule(worker: WorkerRecord, schedule: WorkSchedule?, state: LaborState, model: LaborViewModel, save: SaveDocument) {
    val today = localToday()
    var weekly by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Horario de hoy", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedIconButton({ weekly = true }, enabled = schedule != null && !state.busy, shape = RoundedCornerShape(8.dp)) {
            AppIcon(Symbol.Calendar, description = "Horario semanal")
        }
    }
    val times = schedule?.days?.firstOrNull { it.day == today.dayOfWeek.value }
    if (times == null) Text("Sin turno programado.", color = MutedBlue)
    else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.weight(1f)) { TodayHour("Entrada", times.entry) }
        Box(Modifier.weight(1f)) { TodayHour("Salida", times.exit) }
    }
    if (weekly && !expanded && schedule != null) {
        val close = { weekly = false }
        LaborDialog("Horario semanal", close, actions = { PrimaryAction("Cerrar", close) }) {
            Text(worker.name, fontWeight = FontWeight.Bold, color = DeepBlue)
            Text("Vigente desde ${schedule.since.compactDate()}", color = MutedBlue)
            WeeklyGrid(schedule, false) { expanded = true }
        }
    }
    if (expanded) schedule?.let { value ->
        FullSchedule(worker.name, value, { expanded = false }, null) {
            model.withAccount({ schedulePdf(it, worker.form.dni, value.since) }) {
                save(DocumentFile("horario-${worker.form.dni}.pdf", PDF, it))
            }
        }
    }
}

@Composable
private fun TodayHour(label: String, time: LocalTime) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = MutedBlue, style = MaterialTheme.typography.bodySmall)
        Text(time.displayHour(), color = DeepBlue, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleLarge)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WeeklyGrid(schedule: WorkSchedule, wide: Boolean, expand: (() -> Unit)? = null) {
    val height = if (wide) 222.dp else 326.dp
    val headerHeight = if (wide) 31.dp else 33.dp
    val firstHour = schedule.days.minOfOrNull { it.entry.hour } ?: 7
    val lastMinute = schedule.days.maxOfOrNull { minute(it.exit, it.entry) } ?: (20 * 60)
    val limitHour = ceil(lastMinute / 60.0).toInt().coerceAtLeast(firstHour + 2)
    val hours = limitHour - firstHour
    val color = Color(0xFF90CAF9)
    val border = MaterialTheme.colorScheme.outlineVariant
    val shape = RoundedCornerShape(8.dp)
    val interaction = if (expand == null) Modifier else Modifier.combinedClickable(onClick = {},
        onLongClickLabel = "Ampliar horario", onLongClick = expand)
    Row(Modifier.fillMaxWidth().clip(shape).border(1.dp, border, shape).then(interaction)) {
        Column(Modifier.width(if (wide) 50.dp else 34.dp)) {
            Spacer(Modifier.fillMaxWidth().height(headerHeight).background(Color(0xFFF4F7FA)))
            Box(Modifier.fillMaxWidth().height(height).background(Color(0xFFFCFDFF))) {
                val step = if (hours > 8) 2 else 1
                (firstHour until limitHour step step).forEach { hour ->
                    Text("${(hour % 24).toString().padStart(2, '0')}:00", Modifier.offset(y = height * ((hour - firstHour).toFloat() / hours))
                        .padding(start = 3.dp), fontSize = if (wide) 11.sp else 9.5.sp, color = Color(0xFF536C83))
                }
            }
        }
        for (index in 1..7) {
            val day = schedule.days.firstOrNull { it.day == index }
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().height(headerHeight).background(Color(0xFFF4F7FA)).border(.5.dp, border),
                    contentAlignment = Alignment.Center) {
                    Text(if (wide) days[index - 1] else shortDays[index - 1],
                        color = Color(0xFF4E6880), textAlign = TextAlign.Center, fontWeight = FontWeight(650),
                        fontSize = if (wide) 12.sp else 11.sp, maxLines = 1)
                }
                Box(Modifier.fillMaxWidth().height(height)
                    .background(if (day == null) Color(0xFFF7F9FC) else Color.White).border(.5.dp, border)) {
                    for (hour in 1 until hours) {
                        HorizontalDivider(Modifier.offset(y = height * (hour.toFloat() / hours)),
                            thickness = .5.dp, color = border)
                    }
                    if (day == null) {
                        Text(if (wide) "Descanso" else "—", Modifier.align(Alignment.Center), fontSize = 9.sp, color = MutedBlue)
                    } else if (day.breakStart == null || day.breakEnd == null) {
                        ShiftBlock(day.entry, day.exit, day.entry, firstHour, hours, height, color, wide)
                    } else {
                        ShiftBlock(day.entry, day.breakStart, day.entry, firstHour, hours, height, color, wide)
                        val pause = minute(day.breakEnd, day.entry) - minute(day.breakStart, day.entry)
                        val top = height * ((minute(day.breakStart, day.entry) - firstHour * 60f) / (hours * 60))
                        val space = height * (pause / (hours * 60f))
                        if (space >= 14.dp) Box(Modifier.fillMaxWidth().offset(y = top).height(space),
                            contentAlignment = Alignment.Center) {
                            Text("Pausa", color = MutedBlue, fontSize = if (wide) 10.sp else 8.sp)
                        }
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
    Box(Modifier.fillMaxWidth().offset(y = offset).height(size)
        .padding(horizontal = if (wide) 4.dp else 2.dp, vertical = 1.dp)
        .clip(RoundedCornerShape(5.dp)).background(color), contentAlignment = Alignment.Center) {
        Text(if (wide) "${start.displayHour()} – ${end.displayHour()}" else "${start.displayHour()}\n${end.displayHour()}",
            textAlign = TextAlign.Center, color = Color(0xFF24435E), fontSize = if (wide) 12.sp else 10.25.sp,
            lineHeight = if (wide) 14.sp else 15.sp, fontWeight = FontWeight(650))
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
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 19.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Horario semanal", fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight(650))
                        Text("Vigente desde ${schedule.since.compactDate()}", color = MutedBlue, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(name, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 19.sp, fontWeight = FontWeight(650))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        Row {
                            edit?.let { IconButton(it) {
                                AppIcon(Symbol.Edit, color = MaterialTheme.colorScheme.secondary, description = "Editar horario")
                            } }
                            IconButton(download) {
                                AppIcon(Symbol.Download, color = MaterialTheme.colorScheme.secondary, description = "Descargar PDF")
                            }
                            IconButton(close) { AppIcon(Symbol.Close, color = MutedBlue, description = "Cerrar horario") }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 6.dp)) {
                    WeeklyGrid(schedule, true)
                }
            }
        }
    }
}

private tailrec fun Context.activityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activityOrNull()
    else -> null
}

private data class EditableDay(
    val active: Boolean,
    val start: LocalTime,
    val end: LocalTime,
    val pause: Boolean,
    val pauseStart: LocalTime,
    val pauseEnd: LocalTime
) {
    fun workDay(day: Int) = WorkDay(day, start, end, pauseStart.takeIf { pause }, pauseEnd.takeIf { pause })

    fun hasValidHours(): Boolean {
        if (start == end) return false
        if (!pause) return true
        return start != pauseStart && minute(pauseStart, start) < minute(pauseEnd, start) &&
            minute(pauseEnd, start) < minute(end, start)
    }
}

@Composable
private fun ScheduleEditor(
    name: String, schedule: WorkSchedule?, state: LaborState, close: () -> Unit, submit: (WorkSchedule, Boolean) -> Unit
) {
    var date by remember { mutableStateOf(schedule?.since ?: localToday()) }
    var calendar by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(schedule != null && schedule.days.map { it.copy(day = 1) }.distinct().size > 1) }
    val blank = EditableDay(false, LocalTime.of(8, 0), LocalTime.of(17, 0),
        false, LocalTime.of(13, 0), LocalTime.of(14, 0))
    var draft by remember {
        mutableStateOf((1..7).associateWith { index ->
            schedule?.days?.firstOrNull { it.day == index }?.let { day ->
                EditableDay(true, day.entry, day.exit, day.breakStart != null,
                    day.breakStart ?: blank.pauseStart, day.breakEnd ?: blank.pauseEnd)
            } ?: blank.copy(active = schedule == null && index <= 5)
        })
    }
    var common by remember { mutableStateOf(draft.values.firstOrNull { it.active } ?: blank.copy(active = true)) }
    var selected by remember { mutableStateOf(draft.filterValues { it.active }.keys.toSet()) }
    var open by remember { mutableIntStateOf(0) }
    val entries = if (custom) draft.filterValues { it.active } else selected.associateWith { common }
    val validHours = entries.values.all(EditableDay::hasValidHours)
    LaborDialog("Editar horario", close, busy = state.busy, message = state.message, actions = {
        SecondaryAction("Cancelar", close, enabled = !state.busy)
        PrimaryAction("Guardar horario", {
            val days = entries.map { (day, value) -> value.workDay(day) }
            submit(WorkSchedule(date, days), !custom)
        }, enabled = !state.busy && validHours && (custom || selected.isNotEmpty()))
    }) {
        Text(name, color = MutedBlue, style = MaterialTheme.typography.bodyMedium)
        LaborSegments(listOf("Horario fijo", "Personalizado"), if (custom) 1 else 0) { custom = it == 1 }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Vigente desde", Modifier.weight(1f), color = DeepBlue, fontWeight = FontWeight.SemiBold)
            SecondaryAction(date.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                { calendar = true }, icon = Symbol.Calendar)
        }
        if (!custom) {
            Text("Días a los que aplica", fontWeight = FontWeight.Bold, color = DeepBlue)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                shortDays.forEachIndexed { index, label ->
                    val day = index + 1
                    val checked = day in selected
                    val shape = RoundedCornerShape(6.dp)
                    Surface(Modifier.weight(1f).clip(shape).clickable {
                        selected = if (checked) selected - day else selected + day
                    }, shape = shape, color = if (checked) MaterialTheme.colorScheme.primaryContainer else Color.White,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Box(Modifier.heightIn(min = 36.dp).padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                            Text(label, color = if (checked) MaterialTheme.colorScheme.primary else DeepBlue,
                                style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                    }
                }
            }
            ContentCard { DayFields(common, { common = it }, false) }
        } else {
            days.forEachIndexed { index, label ->
                val day = index + 1
                val value = draft.getValue(day)
                DaySummary(label, value, open == day) { open = if (open == day) 0 else day }
                if (open == day) {
                    ContentCard { DayFields(value, { draft = draft + (day to it) }, true) }
                }
            }
        }
        if (!validHours) Text("Revisa las horas de entrada, salida y pausa.", color = MaterialTheme.colorScheme.error)
    }
    if (calendar) SingleDayDatePicker(date, { calendar = false }) { date = it; calendar = false }
}

@Composable
private fun DaySummary(label: String, value: EditableDay, expanded: Boolean, open: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Surface(Modifier.fillMaxWidth().clip(shape).clickable(onClick = open), shape = shape,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp).heightIn(min = 32.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(label, Modifier.weight(1f), color = DeepBlue, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium)
            if (value.active) {
                CompactHour("Entrada", value.start)
                CompactHour("Salida", value.end)
            } else Text("Descanso", color = MutedBlue, style = MaterialTheme.typography.bodySmall)
            AppIcon(Symbol.Down, Modifier.size(15.dp).rotate(if (expanded) 180f else 0f), color = MutedBlue)
        }
    }
}

@Composable
private fun CompactHour(label: String, value: LocalTime) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = MutedBlue, style = MaterialTheme.typography.bodySmall)
        Text(value.displayHour(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DayFields(value: EditableDay, update: (EditableDay) -> Unit, showActive: Boolean) {
    if (showActive) DaySwitch("Laborable", value.active) { update(value.copy(active = it)) }
    if (!value.active) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LaborTimeField("Entrada", value.start, { update(value.copy(start = it)) }, Modifier.weight(1f))
        LaborTimeField("Salida", value.end, { update(value.copy(end = it)) }, Modifier.weight(1f))
    }
    DaySwitch("Tiene pausa", value.pause) { update(value.copy(pause = it)) }
    if (value.pause) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LaborTimeField("Inicio de pausa", value.pauseStart, { update(value.copy(pauseStart = it)) }, Modifier.weight(1f))
            LaborTimeField("Fin de pausa", value.pauseEnd, { update(value.copy(pauseEnd = it)) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun DaySwitch(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = DeepBlue, fontWeight = FontWeight.SemiBold)
        Switch(checked, change, modifier = Modifier.semantics { contentDescription = label })
    }
}
