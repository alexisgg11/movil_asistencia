package com.example.movil_final.ui.people.schedule

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.movil_final.domain.*
import com.example.movil_final.domain.model.WorkDay
import com.example.movil_final.domain.model.WorkSchedule
import com.example.movil_final.ui.components.AppIcon
import com.example.movil_final.ui.components.ContentCard
import com.example.movil_final.ui.components.DeepBlue
import com.example.movil_final.ui.components.LaborDialog
import com.example.movil_final.ui.components.LaborSegments
import com.example.movil_final.ui.components.LaborTimeField
import com.example.movil_final.ui.components.MutedBlue
import com.example.movil_final.ui.components.PrimaryAction
import com.example.movil_final.ui.components.SecondaryAction
import com.example.movil_final.ui.components.SingleDayDatePicker
import com.example.movil_final.ui.components.Symbol
import com.example.movil_final.ui.components.displayHour
import com.example.movil_final.ui.navigation.LaborState
import java.time.LocalTime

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
internal fun ScheduleEditor(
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
