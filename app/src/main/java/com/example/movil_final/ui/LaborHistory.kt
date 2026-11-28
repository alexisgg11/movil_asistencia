package com.example.movil_final.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.movil_final.domain.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@Composable
internal fun LaborHistoryScreen(state: LaborState, model: LaborViewModel, save: SaveDocument, own: Boolean,
                                dashboard: Boolean = false) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(17.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeading(if (dashboard) "Panel" else if (own) "Mis asistencias" else "Asistencias")
        LaborHistoryContent(state, model, save, own, dashboard = dashboard)
    }
}

@Composable
internal fun LaborHistoryContent(state: LaborState, model: LaborViewModel, save: SaveDocument,
                                 own: Boolean, worker: String? = null, dashboard: Boolean = false) {
    var start by rememberSaveable { mutableStateOf(localToday()) }
    var end by rememberSaveable { mutableStateOf(start) }
    var period by rememberSaveable { mutableStateOf("Día") }
    var summary by remember { mutableStateOf<LaborSummary?>(null) }
    var range by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<LaborRow?>(null) }
    var visible by remember { mutableIntStateOf(35) }
    var area by rememberSaveable { mutableStateOf<Long?>(null) }
    var job by rememberSaveable { mutableStateOf<Long?>(null) }
    var areas by remember { mutableStateOf<List<CatalogOption>>(emptyList()) }
    var jobs by remember { mutableStateOf<List<CatalogOption>>(emptyList()) }
    val filter = RangeFilter(start, end, own, worker, area, job)
    LaunchedEffect(filter) {
        visible = 35
        model.withAccount({ history(it, filter) }) { summary = it }
    }
    LaunchedEffect(dashboard) {
        if (dashboard) model.withAccount({ areas(it) }) { areas = it }
    }
    LaunchedEffect(area) {
        jobs = emptyList()
        if (dashboard) area?.let { id -> model.withAccount({ jobs(it, id) }) { jobs = it } }
    }
    DateBar(start, end, { range = true }) { step ->
        val length = ChronoUnit.DAYS.between(start, end) + 1
        start = start.plusDays(step * length)
        end = end.plusDays(step * length)
    }
    if (dashboard) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(Modifier.weight(1f)) {
                CatalogPicker("Área", areas, area, { area = it; job = null })
            }
            Box(Modifier.weight(1f)) { CatalogPicker("Cargo", jobs, job, { job = it }, area != null) }
        }
        summary?.let { DashboardSummary(it) }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val scales = listOf("Día", "Semana", "Mes")
            scales.forEachIndexed { index, choice ->
                SegmentedButton(period == choice, {
                    period = choice
                    end = localToday()
                    start = when (choice) {
                        "Semana" -> end.minusDays(6)
                        "Mes" -> end.withDayOfMonth(1)
                        else -> end
                    }
                }, SegmentedButtonDefaults.itemShape(index, scales.size), label = { Text(choice) })
            }
        }
        summary?.let { AttendanceChart(it, start, end, period) }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (dashboard) Text("Registros del día", Modifier.weight(1f), fontWeight = FontWeight.Bold)
        else Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = {
            model.withAccount({ export(it, filter, false) }) {
                save(DocumentFile("asistencias-$start.xlsx", EXCEL, it))
            }
        }, enabled = !state.busy) {
            AppIcon(Symbol.Download, Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (dashboard) "Excel" else "Descargar Excel")
        }
        if (dashboard) OutlinedButton(onClick = {
            model.withAccount({ export(it, filter, true) }) { save(DocumentFile("asistencias-$start.pdf", PDF, it)) }
        }, enabled = !state.busy) { Text("PDF") }
    }
    val records = summary?.rows.orEmpty()
    if (records.isEmpty() && summary != null) EmptyCard("No hay registros para estas fechas.")
    val table = !own && worker == null
    if (table && records.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(9.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Trabajador", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Text("Entrada", Modifier.width(66.dp), textAlign = TextAlign.Center, fontSize = 12.sp)
            Text("Salida", Modifier.width(66.dp), textAlign = TextAlign.Center, fontSize = 12.sp)
        }
    }
    records.take(visible).forEach { row ->
        AttendanceRow(row, table, showDate = !table || start != end) { selected = row }
    }
    if (records.size > visible) OutlinedButton({ visible += 35 }, Modifier.fillMaxWidth()) { Text("Ver más") }
    if (range) AttendanceDateRange(start, end, { range = false }) { first, last ->
        start = first
        end = last
        range = false
    }
    selected?.let { AttendanceDetail(it, own) { selected = null } }
}

@Composable
internal fun DateBar(start: LocalDate, end: LocalDate, open: () -> Unit, step: (Long) -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ step(-1) }) { AppIcon(Symbol.Left, description = "Fecha anterior") }
            TextButton(open, Modifier.weight(1f)) {
                AppIcon(Symbol.Calendar, Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text(rangeText(start, end), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
            }
            IconButton({ step(1) }) { AppIcon(Symbol.Right, description = "Fecha siguiente") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttendanceDateRange(start: LocalDate, end: LocalDate, dismiss: () -> Unit, select: (LocalDate, LocalDate) -> Unit) {
    val dates = rememberDateRangePickerState(initialSelectedStartDateMillis = millis(start),
        initialSelectedEndDateMillis = millis(end))
    val first = dates.selectedStartDateMillis?.let(::utcDate)
    val last = dates.selectedEndDateMillis?.let(::utcDate) ?: first
    DatePickerDialog(onDismissRequest = dismiss, confirmButton = {
        TextButton({ if (first != null && last != null) select(first, last) }, enabled = first != null) {
            Text("Aplicar")
        }
    }, dismissButton = { TextButton(dismiss) { Text("Cancelar") } }) {
        Column(Modifier.heightIn(max = 510.dp)) {
            Text("Selecciona el período", Modifier.fillMaxWidth().padding(top = 12.dp),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            if (first != null && last != null) Text(rangeText(first, last), Modifier.fillMaxWidth().padding(8.dp),
                textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
            DateRangePicker(dates, Modifier.weight(1f), title = null, headline = null, showModeToggle = false)
        }
    }
}

private fun rangeText(start: LocalDate, end: LocalDate): String =
    if (start == end) start.displayDate() else "${start.displayDate()} – ${end.displayDate()}"

private fun millis(date: LocalDate): Long = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun utcDate(value: Long): LocalDate = Instant.ofEpochMilli(value).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
private fun DashboardSummary(data: LaborSummary) {
    val present = data.onTime + data.late
    val percent = if (data.scheduled == 0) 0 else present * 100 / data.scheduled
    Surface(color = DeepBlue, contentColor = Color.White, shape = RoundedCornerShape(15.dp)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()) {
                Text("$percent%", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text("$present de ${data.scheduled} trabajadores", style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.End)
            }
            HorizontalDivider(color = Color.White.copy(alpha = .22f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("A tiempo" to data.onTime, "Tardanzas" to data.late, "Inasistencias" to data.absent).forEach { (label, count) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(count.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceChart(data: LaborSummary, start: LocalDate, end: LocalDate, scale: String) {
    val buckets = when {
        start == end -> listOf("A tiempo" to data.onTime, "Tardanza" to data.late, "Ausencia" to data.absent)
        scale == "Semana" || ChronoUnit.DAYS.between(start, end) < 7 -> {
            val count = (ChronoUnit.DAYS.between(start, end) + 1).toInt()
            (0 until count).map { day -> start.plusDays(day.toLong()).let { date ->
                date.dayOfMonth.toString() to data.rows.count { it.date == date && it.entry != null }
            } }
        }
        else -> {
            val weeks = ((ChronoUnit.DAYS.between(start, end) + 7) / 7).toInt()
            if (weeks <= 6) (0 until weeks).map { week ->
                val from = start.plusDays(week * 7L)
                "Sem. ${week + 1}" to data.rows.count { it.date in from..from.plusDays(6) && it.entry != null }
            } else listOf("Asistencias" to data.onTime + data.late, "Ausencias" to data.absent)
        }
    }
    val max = (buckets.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    ContentCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(if (start == end) "Asistencias del día" else "Asistencias del período", fontWeight = FontWeight.Bold)
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                Text((data.onTime + data.late).toString(), Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    fontWeight = FontWeight.Bold, color = DeepBlue)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            buckets.forEach { (label, value) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.height(76.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth(.54f).height((4 + 65f * value / max).dp)
                            .background(Color(0xFF64A8E5), RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)))
                    }
                    Text(label, color = MutedBlue, fontSize = 10.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun AttendanceRow(row: LaborRow, table: Boolean, showDate: Boolean, detail: () -> Unit) {
    Surface(Modifier.fillMaxWidth().clickable(onClick = detail), color = Color.White,
        shape = RoundedCornerShape(if (table) 4.dp else 9.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = if (table) 82.dp else 100.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (table) Text(row.name, fontWeight = FontWeight.Bold)
                if (showDate) Text(row.date.displayDate(), color = if (table) MutedBlue else DeepBlue,
                    fontWeight = if (table) FontWeight.Normal else FontWeight.Bold)
                Status(row.status)
            }
            if (row.status != "INASISTENCIA") {
                if (table) {
                    listOf(row.entry, row.exit).forEach { value ->
                        Text(value?.timestamp?.punchTime()?.take(5) ?: "—",
                            Modifier.width(66.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                } else Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    TimeLabel("Entrada", row.entry, Symbol.Entry)
                    TimeLabel("Salida", row.exit, Symbol.Exit)
                }
            }
        }
    }
}

@Composable
private fun Status(status: String) {
    val (label, symbol, color) = when (status) {
        "ASISTENCIA" -> Triple("Asistencia", Symbol.Check, SuccessGreen)
        "TARDANZA" -> Triple("Tardanza", Symbol.Clock, Color(0xFF8B550F))
        "INASISTENCIA" -> Triple("Inasistencia", Symbol.Close, Color(0xFFB13D3D))
        else -> Triple("Por marcar", Symbol.Clock, MutedBlue)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        AppIcon(symbol, Modifier.size(23.dp), color)
        Text(label, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TimeLabel(label: String, value: LaborMark?, icon: Symbol) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(icon, Modifier.size(16.dp), MutedBlue)
        Text(label, fontWeight = FontWeight.Medium, color = MutedBlue, fontSize = 15.sp)
        Text(value?.timestamp?.punchTime()?.take(5) ?: "—", fontWeight = FontWeight.Bold,
            fontSize = 18.sp, color = DeepBlue)
    }
}

@Composable
private fun AttendanceDetail(row: LaborRow, own: Boolean, close: () -> Unit) {
    LaborDialog("Detalle de asistencia", close, actions = { TextButton(close) { Text("Cerrar") } }) {
        Text(row.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text(row.date.displayDate(), color = MutedBlue)
        Status(row.status)
        if (row.status != "INASISTENCIA") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { TimeLabel("Entrada", row.entry, Symbol.Entry) }
                Column(Modifier.weight(1f)) { TimeLabel("Salida", row.exit, Symbol.Exit) }
            }
        }
        row.entry?.takeIf { it.lateMinutes > 0 }?.let { DetailValue("Tiempo de tardanza", "${it.lateMinutes} min") }
        if (!own) {
            row.entry?.let {
                DetailValue("Origen", if (it.source == "CARNE") "Carné QR" else "Celular")
                it.stationIp?.let { ip -> DetailValue("IP del lector", ip) }
                it.workerIp?.let { ip -> DetailValue("IP del celular", ip) }
            }
        }
    }
}
