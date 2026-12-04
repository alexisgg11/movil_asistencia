package com.example.movil_final.ui.legacy

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.movil_final.domain.model.Dashboard
import com.example.movil_final.domain.model.DayStats
import com.example.movil_final.domain.model.JornadaSummary
import com.example.movil_final.ui.components.AppIcon
import com.example.movil_final.ui.components.ContentCard
import com.example.movil_final.ui.components.DeepBlue
import com.example.movil_final.ui.components.EmptyCard
import com.example.movil_final.ui.components.MutedBlue
import com.example.movil_final.ui.components.SecondaryAction
import com.example.movil_final.ui.components.SectionHeading
import com.example.movil_final.ui.components.SuccessGreen
import com.example.movil_final.ui.components.Symbol
import com.example.movil_final.ui.components.displayDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(dashboard: Dashboard?, enabled: Boolean, selectDate: (LocalDate) -> Unit,
                    refresh: () -> Unit, download: (Long) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { SectionHeading("Estadísticas", refresh, enabled) }
        if (dashboard == null) {
            if (enabled) item { EmptyCard("Pulsa Actualizar para consultar el panel.") }
        } else {
            item { DayNavigation(dashboard.date, enabled, selectDate) }
            item { DaySummary(dashboard) }
            item { WeeklyChart(dashboard.week) }
            item { Text("Jornadas del día", style = MaterialTheme.typography.titleMedium, color = DeepBlue) }
            if (dashboard.jornadas.isEmpty()) item { EmptyCard("No hay jornadas para esta fecha.") }
            items(dashboard.jornadas, key = { it.jornada.id }) { row ->
                DashboardJornada(row, enabled) { download(row.jornada.id) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayNavigation(date: LocalDate, enabled: Boolean, select: (LocalDate) -> Unit) {
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(10.dp), color = Color.White) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton({ select(date.minusDays(1)) }, enabled = enabled) {
                AppIcon(Symbol.Left, description = "Día anterior")
            }
            TextButton({ pickerOpen = true }, enabled = enabled, modifier = Modifier.weight(1f)) {
                AppIcon(Symbol.Calendar, Modifier.size(17.dp))
                Text(date.displayDate(), Modifier.padding(start = 8.dp))
            }
            IconButton({ select(date.plusDays(1)) }, enabled = enabled) {
                AppIcon(Symbol.Right, description = "Día siguiente")
            }
        }
    }
    if (pickerOpen) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest = { pickerOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { select(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate()) }
                    pickerOpen = false
                }, enabled = picker.selectedDateMillis != null) { Text("Aplicar") }
            }, dismissButton = { TextButton({ pickerOpen = false }) { Text("Cancelar") } }) {
            DatePicker(picker, title = { Text("Fecha de consulta", Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

@Composable
private fun DaySummary(dashboard: Dashboard) {
    val expected = dashboard.jornadas.sumOf { it.expected }
    val marked = dashboard.jornadas.sumOf { it.marked }
    val progress = if (expected == 0) 0f else marked.toFloat() / expected
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), color = DeepBlue, contentColor = Color.White) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Asistencia del día", color = Color(0xFFB7D5F6), style = MaterialTheme.typography.labelLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (expected == 0) "—" else "${(progress * 100).roundToInt()}%", fontSize = 40.sp,
                    lineHeight = 44.sp, fontWeight = FontWeight.SemiBold)
                Text(if (expected == 0) "Sin personas convocadas" else "$marked de $expected marcaciones",
                    style = MaterialTheme.typography.bodyMedium)
            }
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF83C0FF), trackColor = Color(0xFF365675))
            HorizontalDivider(color = Color(0xFF365675), modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SummaryMetric(dashboard.jornadas.size, "Jornadas", Modifier.weight(1f))
                SummaryMetric(dashboard.activePeople, "Personas activas", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SummaryMetric(count: Int, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(count.toString(), style = MaterialTheme.typography.titleLarge)
        Text(label, color = Color(0xFFB7D5F6), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun WeeklyChart(week: List<DayStats>) {
    ContentCard {
        Text("Asistencia en 7 días", style = MaterialTheme.typography.titleMedium, color = DeepBlue)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            week.forEachIndexed { index, day ->
                val fraction = if (day.expected == 0) 0f else day.marked.toFloat() / day.expected
                Column(Modifier.weight(1f).clearAndSetSemantics {
                    contentDescription = "${day.date.displayDate()}, ${day.marked} de ${day.expected} marcaciones"
                }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (day.expected == 0) "—" else "${(fraction * 100).roundToInt()}%",
                        color = MutedBlue, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    Box(Modifier.fillMaxWidth(0.56f).height(58.dp).clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFEEF3F9)), contentAlignment = Alignment.BottomCenter) {
                        if (fraction > 0f) {
                            val bar = if (index == week.lastIndex) MaterialTheme.colorScheme.primary else Color(0xFF8CB9E9)
                            Box(Modifier.fillMaxWidth().fillMaxHeight(fraction).background(bar))
                        }
                    }
                    Text(day.date.dayOfMonth.toString(), color = DeepBlue, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun DashboardJornada(row: JornadaSummary, enabled: Boolean, download: () -> Unit) {
    val jornada = row.jornada
    val closedAt = jornada.closedAt
    ContentCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(jornada.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = DeepBlue)
            Text(if (closedAt == null) "Abierta" else "Cerrada", color = if (closedAt == null) SuccessGreen else MutedBlue,
                style = MaterialTheme.typography.labelLarge)
        }
        val absent = row.expected - row.marked
        Text("${row.marked} de ${row.expected} marcaciones", color = DeepBlue, style = MaterialTheme.typography.bodyMedium)
        if (closedAt != null) {
            Text(if (absent == 1) "1 ausente" else "$absent ausentes", color = MutedBlue,
                style = MaterialTheme.typography.bodySmall)
            SecondaryAction("Guardar Excel", download, enabled = enabled, icon = Symbol.Download)
        }
    }
}
