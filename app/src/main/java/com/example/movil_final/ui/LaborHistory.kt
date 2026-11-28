package com.example.movil_final.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.movil_final.domain.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val rowShape = RoundedCornerShape(11.dp)
private val lateColor = Color(0xFF8D5707)
private val absentColor = Color(0xFFAE3834)
private val historyLocale = Locale.forLanguageTag("es-PE")
private val dateWithWeekday = DateTimeFormatter.ofPattern("EEE d MMM", historyLocale)
private val detailDate = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", historyLocale)
private enum class AttendanceLayout { TABLE, PERSONAL, PANEL }
private enum class PanelPeriod(val label: String) { DAY("Día"), WEEK("Semana"), MONTH("Mes") }

@Composable
internal fun LaborHistoryScreen(
    state: LaborState, model: LaborViewModel, save: SaveDocument, own: Boolean,
    dashboard: Boolean = false
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LaborHistoryContent(state, model, save, own, dashboard = dashboard)
    }
}

@Composable
internal fun LaborHistoryContent(
    state: LaborState, model: LaborViewModel, save: SaveDocument,
    own: Boolean, worker: String? = null, dashboard: Boolean = false
) {
    val fromPanel = state.historyDates.takeIf { worker == null && !own && !dashboard }
    var start by rememberSaveable { mutableStateOf(fromPanel?.first ?: localToday()) }
    var end by rememberSaveable { mutableStateOf(fromPanel?.second ?: start) }
    var scale by rememberSaveable { mutableStateOf(PanelPeriod.DAY) }
    var result by remember { mutableStateOf<Pair<RangeFilter, LaborSummary>?>(null) }
    var datePicker by remember { mutableStateOf(false) }
    var exportPicker by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<LaborRow?>(null) }
    var visible by remember { mutableIntStateOf(if (dashboard) 8 else 35) }
    var area by rememberSaveable { mutableStateOf<Long?>(null) }
    var job by rememberSaveable { mutableStateOf<Long?>(null) }
    var areas by remember { mutableStateOf<List<CatalogOption>>(emptyList()) }
    var jobs by remember { mutableStateOf<List<CatalogOption>>(emptyList()) }
    val filter = RangeFilter(start, end, own, worker, area, job)
    val summary = result?.takeIf { it.first == filter }?.second

    LaunchedEffect(filter) {
        visible = if (dashboard) 8 else 35
        model.withAccount({ history(it, filter) }) { result = filter to it }
    }
    if (dashboard) {
        LaunchedEffect(Unit) { model.withAccount({ areas(it) }) { areas = it } }
        LaunchedEffect(area) {
            jobs = emptyList()
            area?.let { id -> model.withAccount({ jobs(it, id) }) { if (area == id) jobs = it } }
        }
    }

    fun download(pdf: Boolean) {
        model.withAccount({ export(it, filter, pdf) }) {
            save(DocumentFile("asistencias-${filter.start}.${if (pdf) "pdf" else "xlsx"}", if (pdf) PDF else EXCEL, it))
        }
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (worker == null) {
            val title = if (dashboard) "Estadísticas" else if (own) "Mis asistencias" else "Asistencias"
            Text(title, Modifier.weight(1f), color = DeepBlue, style = MaterialTheme.typography.headlineSmall)
        } else Spacer(Modifier.weight(1f))
        if (dashboard) SecondaryAction("Exportar", { exportPicker = true }, enabled = !state.busy, icon = Symbol.Download)
        else SecondaryAction("Descargar Excel", { download(false) }, enabled = !state.busy, icon = Symbol.Download)
    }

    DateBar(start, end, { datePicker = true }) { step ->
        val month = YearMonth.from(start)
        if (dashboard && scale == PanelPeriod.MONTH && start == month.atDay(1) && end == month.atEndOfMonth()) {
            val next = month.plusMonths(step)
            start = next.atDay(1)
            end = next.atEndOfMonth()
        } else {
            val length = ChronoUnit.DAYS.between(start, end) + 1
            start = start.plusDays(step * length)
            end = end.plusDays(step * length)
        }
    }

    if (dashboard) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CatalogPicker("Área", areas, area, { area = it; job = null }, Modifier.weight(1f),
                emptyLabel = "Todas las áreas", stacked = true)
            CatalogPicker("Cargo", jobs, job, { job = it }, Modifier.weight(1f), enabled = area != null,
                emptyLabel = "Todos los cargos", stacked = true)
        }
        summary?.let { PanelSummary(it, start == end) }
        PanelChart(summary, start, end, scale) { selected ->
            scale = selected
            val anchor = minOf(end, localToday())
            val month = YearMonth.from(anchor)
            end = if (selected == PanelPeriod.MONTH) month.atEndOfMonth() else anchor
            start = when (selected) {
                PanelPeriod.DAY -> anchor
                PanelPeriod.WEEK -> anchor.minusDays(6)
                PanelPeriod.MONTH -> month.atDay(1)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (start == end) "Registros del día" else "Registros del período", Modifier.weight(1f),
                color = DeepBlue, style = MaterialTheme.typography.titleSmall)
            TextButton({ model.showHistory(filter.start, filter.end) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp)) {
                AppIcon(Symbol.Right, Modifier.size(14.dp), MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.width(4.dp))
                Text("Ver asistencias", color = MaterialTheme.colorScheme.secondary,
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    val records = summary?.rows.orEmpty()
    if (summary != null && records.isEmpty()) EmptyCard("No hay registros para estas fechas.")
    if (records.isNotEmpty()) {
        val layout = if (dashboard) AttendanceLayout.PANEL else if (!own && worker == null) {
            AttendanceLayout.TABLE
        } else AttendanceLayout.PERSONAL
        val narrowTable = LocalDensity.current.fontScale > 1.2f
        if (layout == AttendanceLayout.TABLE && !narrowTable) {
            Surface(color = Color.White, shape = rowShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column {
                    TableHeader()
                    records.take(visible).forEachIndexed { index, row ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        AttendanceRow(row, layout, start != end) { detail = row }
                    }
                }
            }
        } else {
            val rowLayout = if (narrowTable && layout == AttendanceLayout.TABLE) AttendanceLayout.PANEL else layout
            records.take(visible).forEach { row ->
                Surface(color = Color.White, shape = rowShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    AttendanceRow(row, rowLayout, rowLayout == AttendanceLayout.PERSONAL || start != end) { detail = row }
                }
            }
        }
    }
    if (records.size > visible) SecondaryAction("Ver más", { visible += 35 }, Modifier.fillMaxWidth())
    if (datePicker) AttendancePeriodDialog(start, end, { datePicker = false }) { first, last ->
        start = first
        end = last
        scale = PanelPeriod.DAY
        datePicker = false
    }
    detail?.let { AttendanceDetail(it, own) { detail = null } }

    if (exportPicker) {
        val close = { exportPicker = false }
        LaborDialog("Exportar asistencias", close, actions = { SecondaryAction("Cancelar", close) }) {
            DetailValue("Período", periodText(start, end))
            areas.firstOrNull { it.id == area }?.let { DetailValue("Área", it.name) }
            jobs.firstOrNull { it.id == job }?.let { DetailValue("Cargo", it.name) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryAction("Excel", { close(); download(false) }, Modifier.weight(1f), icon = Symbol.Download)
                PrimaryAction("PDF", { close(); download(true) }, Modifier.weight(1f), icon = Symbol.Download)
            }
        }
    }
}

@Composable
private fun TableHeader() {
    Row(Modifier.fillMaxWidth().background(Color(0xFFEEF4FB)).padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Trabajador", Modifier.weight(1f), color = Color(0xFF325A7F), fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodySmall)
        for (label in listOf("Entrada", "Salida")) {
            Text(label, Modifier.width(63.dp), textAlign = TextAlign.Center, color = Color(0xFF325A7F),
                fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(14.dp))
    }
}

@Composable
private fun AttendanceRow(row: LaborRow, layout: AttendanceLayout, showDate: Boolean, open: () -> Unit) {
    val table = layout == AttendanceLayout.TABLE
    Row(Modifier.fillMaxWidth().clickable(onClick = open)
        .heightIn(min = if (table) 69.dp else 79.dp).padding(horizontal = if (table) 11.dp else 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (layout != AttendanceLayout.PERSONAL) {
                Text(row.name, color = DeepBlue, fontWeight = FontWeight(650), fontSize = if (table) 14.sp else 15.sp)
            }
            if (layout == AttendanceLayout.PANEL) row.area?.let {
                Text(it, color = MutedBlue, style = MaterialTheme.typography.bodySmall)
            }
            if (showDate) {
                val label = row.date.format(dateWithWeekday).replace(".", "").lowercase(historyLocale)
                    .replaceFirstChar { it.titlecase(historyLocale) }
                Text(label, color = DeepBlue, fontWeight = FontWeight(650), fontSize = 15.sp)
            }
            AttendanceStatus(row.status, iconSize = if (table) 16.dp else 23.dp)
        }
        if (row.status != "INASISTENCIA") {
            if (table) {
                listOf(row.entry, row.exit).forEach {
                    Text(it?.timestamp?.displayTime() ?: "—", Modifier.width(63.dp),
                        textAlign = TextAlign.Center, fontWeight = FontWeight(650), fontSize = 19.sp, color = DeepBlue)
                }
            } else Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                RowHour("Entrada", Symbol.Entry, row.entry)
                RowHour("Salida", Symbol.Exit, row.exit)
            }
        }
        AppIcon(Symbol.Right, Modifier.size(14.dp), MutedBlue)
    }
}

@Composable
private fun RowHour(label: String, symbol: Symbol, mark: LaborMark?) {
    Row(Modifier.heightIn(min = 25.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        AppIcon(symbol, Modifier.size(15.dp), Color(0xFF2B75AF))
        Text(label, Modifier.widthIn(min = 49.dp), color = MutedBlue, fontSize = 13.5.sp, lineHeight = 19.sp)
        Text(mark?.timestamp?.displayTime() ?: "—", color = DeepBlue, fontSize = 20.sp, lineHeight = 23.sp,
            fontWeight = FontWeight(660))
    }
}

@Composable
private fun AttendanceStatus(status: String, iconSize: Dp = 16.dp) {
    val (label, symbol, color) = when (status) {
        "ASISTENCIA" -> Triple("Asistencia", Symbol.Present, SuccessGreen)
        "TARDANZA" -> Triple("Tardanza", Symbol.Clock, lateColor)
        "INASISTENCIA" -> Triple("Inasistencia", Symbol.Absent, absentColor)
        else -> Triple("Por marcar", Symbol.Clock, MutedBlue)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        AppIcon(symbol, Modifier.size(iconSize), color)
        Text(label, color = color, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AttendanceDetail(row: LaborRow, own: Boolean, close: () -> Unit) {
    LaborDialog("Detalle de asistencia", close, actions = { PrimaryAction("Cerrar", close) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            LaborAvatar(null, row.name, 48)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(row.name, color = DeepBlue, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                listOfNotNull(row.job, row.area).forEach { Text(it, color = MutedBlue, style = MaterialTheme.typography.bodySmall) }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(row.date.format(detailDate).lowercase(historyLocale).replaceFirstChar { it.titlecase(historyLocale) },
                Modifier.weight(1f), color = DeepBlue, fontWeight = FontWeight.Bold)
            AttendanceStatus(row.status)
        }
        if (row.status != "INASISTENCIA") {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                DetailHour("Entrada", Symbol.Entry, row.entry, Modifier.weight(1f))
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DetailHour("Salida", Symbol.Exit, row.exit, Modifier.weight(1f))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        row.entry?.takeIf { it.lateMinutes > 0 }?.let {
            Text("${it.lateMinutes} min de tardanza", color = lateColor, fontWeight = FontWeight.Bold)
        }
        if (!own) {
            row.entry?.let { ConnectionDetails("Conexión de la entrada", it) }
            row.exit?.let { ConnectionDetails("Conexión de la salida", it) }
        }
    }
}

@Composable
private fun DetailHour(label: String, symbol: Symbol, mark: LaborMark?, modifier: Modifier) {
    Column(modifier.padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            AppIcon(symbol, Modifier.size(17.dp), MaterialTheme.colorScheme.primary)
            Text(label, color = MutedBlue)
        }
        if (mark == null) Text("Pendiente", color = MutedBlue)
        else Text(mark.timestamp.punchTime(), color = DeepBlue, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ConnectionDetails(title: String, mark: LaborMark) {
    if (mark.stationIp == null && mark.workerIp == null) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = DeepBlue, fontWeight = FontWeight.Bold)
        mark.stationIp?.let { InformationRow(Symbol.Qr, "IP del lector", it) }
        mark.workerIp?.let { InformationRow(Symbol.Lock, "IP de acceso del trabajador", it) }
    }
}

@Composable
private fun PanelSummary(data: LaborSummary, singleDay: Boolean) {
    val present = data.onTime + data.late
    val fraction = if (data.scheduled == 0) 0f else (present.toFloat() / data.scheduled).coerceIn(0f, 1f)
    Surface(color = DeepBlue, contentColor = Color.White, shape = RoundedCornerShape(15.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(if (singleDay) "Asistencia del día" else "Asistencia del período",
                color = Color(0xFFBAD8F5), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${(fraction * 100).toInt()}%", Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineLarge)
                Text(if (singleDay) "$present de ${data.scheduled} trabajadores" else "$present de ${data.scheduled} asistencias",
                    Modifier.weight(1f).alignByBaseline(), color = Color(0xFFECF5FF),
                    textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
            }
            LinearProgressIndicator(progress = { fraction }, Modifier.fillMaxWidth().height(4.dp),
                color = Color(0xFF8BCBF7), trackColor = Color(0xFF355776), gapSize = 0.dp, drawStopIndicator = {})
            HorizontalDivider(color = Color(0xFF345471))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((label, count) in listOf("A tiempo" to data.onTime, "Tardanzas" to data.late, "Inasistencias" to data.absent)) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(count.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(label, textAlign = TextAlign.Center, color = Color(0xFFC0D9F2),
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

private data class ChartBar(val label: String, val count: Int, val color: Color)

@Composable
private fun PanelChart(
    summary: LaborSummary?, start: LocalDate, end: LocalDate, scale: PanelPeriod, change: (PanelPeriod) -> Unit
) {
    val blue = Color(0xFF8EBBEA)
    val bars = when (scale) {
        PanelPeriod.DAY -> listOf(
            ChartBar("A tiempo", summary?.onTime ?: 0, blue),
            ChartBar("Tardanza", summary?.late ?: 0, Color(0xFFE4A24E)),
            ChartBar("Inasistencia", summary?.absent ?: 0, Color(0xFFDA7A78))
        )
        PanelPeriod.WEEK -> (0..6).map { position ->
            val day = start.plusDays(position.toLong())
            val label = day.format(DateTimeFormatter.ofPattern("EEE", historyLocale)).replace(".", "")
                .replaceFirstChar { it.titlecase(historyLocale) }
            ChartBar(label, summary?.rows?.count { it.date == day && it.entry != null } ?: 0, blue)
        }
        PanelPeriod.MONTH -> {
            val month = YearMonth.from(start)
            val count = (month.lengthOfMonth() + 6) / 7
            (1..count).map { week ->
                ChartBar("Sem. $week", summary?.rows?.count {
                    YearMonth.from(it.date) == month && (it.date.dayOfMonth - 1) / 7 + 1 == week && it.entry != null
                } ?: 0, blue)
            }
        }
    }
    val maximum = bars.maxOf { it.count }.coerceAtLeast(1)
    ContentCard(padding = PaddingValues(horizontal = 14.dp, vertical = 11.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            val title = when (scale) {
                PanelPeriod.DAY -> if (start == end) "Asistencias del día" else "Asistencias del período"
                PanelPeriod.WEEK -> "Asistencias en 7 días"
                PanelPeriod.MONTH -> "Asistencias del mes"
            }
            Text(title, color = DeepBlue, fontSize = 15.sp, fontWeight = FontWeight(650))
            summary?.let {
                Surface(color = Color(0xFFE8F2FF), shape = RoundedCornerShape(20.dp)) {
                    Box(Modifier.sizeIn(minWidth = 28.dp, minHeight = 28.dp).padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center) {
                        Text((it.onTime + it.late).toString(), color = Color(0xFF165D9B),
                            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(start.format(DateTimeFormatter.ofPattern("MMMM", historyLocale)).replaceFirstChar { it.titlecase(historyLocale) },
                color = MutedBlue, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LaborSegments(PanelPeriod.entries.map { it.label }, scale.ordinal) { change(PanelPeriod.entries[it]) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            bars.forEach { bar ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(bar.count.toString(), color = MutedBlue, style = MaterialTheme.typography.bodySmall)
                    val shape = RoundedCornerShape(5.dp)
                    Box(Modifier.width(29.dp).height(59.dp).clip(shape)
                        .background(Color(0xFFEDF3FA)), contentAlignment = Alignment.BottomCenter) {
                        if (bar.count > 0) Box(Modifier.fillMaxWidth().height((59f * bar.count / maximum).dp)
                            .background(bar.color, shape))
                    }
                    Text(bar.label, textAlign = TextAlign.Center, color = MutedBlue,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
