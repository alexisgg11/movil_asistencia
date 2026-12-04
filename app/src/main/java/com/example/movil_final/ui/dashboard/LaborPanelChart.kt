package com.example.movil_final.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.movil_final.domain.model.LaborRow
import com.example.movil_final.domain.model.LaborSummary
import com.example.movil_final.ui.components.ContentCard
import com.example.movil_final.ui.components.DeepBlue
import com.example.movil_final.ui.components.LaborSegments
import com.example.movil_final.ui.components.MutedBlue
import com.example.movil_final.ui.components.periodText
import com.example.movil_final.ui.people.schedule.days
import com.example.movil_final.ui.people.schedule.localToday
import com.example.movil_final.ui.theme.ActionBlue
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.sign

internal enum class PanelPeriod(val label: String) { DAY("Día"), WEEK("Semana"), MONTH("Mes") }

private data class ChartBar(val label: String, val count: Int, val color: Color)
private data class ChartSeries(val status: String, val label: String, val color: Color)
private data class ChartPoint(val label: String, val period: String, val counts: List<Int>?)

private val chartLocale = Locale.forLanguageTag("es-PE")
private val chartWeekday = DateTimeFormatter.ofPattern("EEE", chartLocale)
private val chartMonth = DateTimeFormatter.ofPattern("MMMM", chartLocale)
private val attendanceSeries = listOf(
    ChartSeries("ASISTENCIA", "A tiempo", ActionBlue),
    ChartSeries("TARDANZA", "Tardanza", Color(0xFFB67720)),
    ChartSeries("INASISTENCIA", "Inasistencia", Color(0xFFBF514E))
)

@Composable
internal fun PanelChart(
    summary: LaborSummary?, start: LocalDate, end: LocalDate, scale: PanelPeriod, change: (PanelPeriod) -> Unit
) {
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
                Surface(color = Color(0xFFE8F2FF), shape = CircleShape) {
                    Box(Modifier.sizeIn(minWidth = 28.dp, minHeight = 28.dp).padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center) {
                        Text((it.onTime + it.late).toString(), color = Color(0xFF165D9B),
                            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(start.format(chartMonth).replaceFirstChar { it.titlecase(chartLocale) },
                color = MutedBlue, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LaborSegments(PanelPeriod.entries.map { it.label }, scale.ordinal) { change(PanelPeriod.entries[it]) }
        if (scale == PanelPeriod.DAY) {
            PanelDayBars(summary)
        } else if (summary != null) {
            val today = localToday()
            val points = remember(summary.rows, start, scale, today) { trendPoints(summary.rows, start, scale, today) }
            AttendanceTrend(points)
        }
    }
}

@Composable
private fun PanelDayBars(summary: LaborSummary?) {
    val bars = listOf(
        ChartBar("A tiempo", summary?.onTime ?: 0, Color(0xFF8EBBEA)),
        ChartBar("Tardanza", summary?.late ?: 0, Color(0xFFE4A24E)),
        ChartBar("Inasistencia", summary?.absent ?: 0, Color(0xFFDA7A78))
    )
    val maximum = bars.maxOf { it.count }.coerceAtLeast(1)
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

private fun trendPoints(rows: List<LaborRow>, start: LocalDate, scale: PanelPeriod, today: LocalDate): List<ChartPoint> {
    val monthly = scale == PanelPeriod.MONTH
    val days = if (monthly) YearMonth.from(start).lengthOfMonth() else 7
    val interval = if (monthly) 7 else 1
    val byDate = rows.groupBy(LaborRow::date)
    return (0 until days step interval).map { offset ->
        val first = start.plusDays(offset.toLong())
        val length = minOf(interval, days - offset)
        val last = first.plusDays(length.toLong() - 1)
        val label = if (monthly) "Sem. ${offset / interval + 1}" else
            first.format(chartWeekday).replace(".", "").replaceFirstChar { it.titlecase(chartLocale) }
        val counts = if (first.isAfter(today)) null else {
            val states = (0 until length).asSequence()
                .flatMap { byDate[first.plusDays(it.toLong())].orEmpty().asSequence() }
                .groupingBy(LaborRow::status).eachCount()
            attendanceSeries.map { states[it.status] ?: 0 }
        }
        ChartPoint(label, periodText(first, last), counts)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttendanceTrend(points: List<ChartPoint>) {
    var selection by remember(points) { mutableIntStateOf(-1) }
    val plotted = remember(points) { points.mapIndexedNotNull { index, point -> point.counts?.let { index to it } } }
    val maximum = plotted.maxOfOrNull { (_, counts) -> counts.max() } ?: 0
    val step = ((maximum + 3) / 4).coerceAtLeast(1)
    val levels = ((maximum + step - 1) / step).coerceAtLeast(2)
    val seriesDescription = remember(points) {
        points.joinToString(". ") { point ->
            val counts = point.counts
            if (counts == null) point.label else point.label + ", " +
                attendanceSeries.mapIndexed { index, series -> "${series.label} ${counts[index]}" }
                    .joinToString(", ")
        }
    }
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val axisWidth = (30 * fontScale).dp
    val plotHeight = (136 * fontScale).dp
    val grid = MaterialTheme.colorScheme.outlineVariant
    val select: (Int) -> Unit = { index ->
        if (points[index].counts != null) selection = if (selection == index) -1 else index
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Column(Modifier.width(axisWidth).height(plotHeight), horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.SpaceBetween) {
            for (level in levels downTo 0) Text((level * step).toString(), color = MutedBlue,
                style = MaterialTheme.typography.labelSmall)
        }
        BoxWithConstraints(Modifier.weight(1f).height(plotHeight)) {
            Canvas(Modifier.matchParentSize().semantics { contentDescription = seriesDescription }
                .pointerInput(points) {
                    detectTapGestures { position ->
                        select((position.x * points.size / size.width).toInt().coerceIn(points.indices))
                    }
                }) {
                val inset = 8.dp.toPx() * fontScale
                val baseline = size.height - inset
                val dashed = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
                fun x(index: Int) = size.width * (index + .5f) / points.size
                fun y(value: Int) = baseline - (baseline - inset) * value / (step * levels)

                for (level in 0..levels) {
                    val line = y(level * step)
                    drawLine(grid, Offset(0f, line), Offset(size.width, line),
                        strokeWidth = 1.dp.toPx(), pathEffect = dashed)
                }
                if (selection >= 0) {
                    val marker = x(selection)
                    drawLine(ActionBlue.copy(alpha = .37f), Offset(marker, inset), Offset(marker, baseline),
                        strokeWidth = 1.dp.toPx(), pathEffect = dashed)
                }

                val samples = attendanceSeries.indices.map { series ->
                    plotted.map { (index, counts) -> Offset(x(index), y(counts[series])) }
                }
                val curves = samples.map(::smoothCurve)
                samples.forEachIndexed { series, positions ->
                    if (positions.size < 2) return@forEachIndexed
                    val field = Path().apply {
                        addPath(curves[series])
                        lineTo(positions.last().x, baseline)
                        lineTo(positions.first().x, baseline)
                        close()
                    }
                    val color = attendanceSeries[series].color
                    drawPath(field, Brush.verticalGradient(listOf(color.copy(alpha = .22f), color.copy(alpha = .025f)),
                        startY = inset, endY = baseline))
                }
                attendanceSeries.forEachIndexed { series, item ->
                    drawPath(curves[series], item.color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                    samples[series].forEachIndexed { index, dot ->
                        val overlaps = (series + 1 until samples.size).count { samples[it][index] == dot }
                        val active = plotted[index].first == selection
                        val radius = ((if (active) 4.1f else 2.65f) + overlaps * 1.35f).dp.toPx()
                        drawCircle(Color.White, radius, dot)
                        drawCircle(item.color, radius, dot, style = Stroke(1.25.dp.toPx()))
                    }
                }
            }
            val activePoint = points.getOrNull(selection)
            val counts = activePoint?.counts
            if (activePoint != null && counts != null) {
                val tooltipWidth = (144 * fontScale).dp.coerceAtMost(maxWidth)
                val marker = maxWidth * (selection + .5f) / points.size
                val left = (marker - tooltipWidth / 2).coerceIn(0.dp, maxWidth - tooltipWidth)
                TrendTooltip(activePoint.period, counts, Modifier.offset(x = left, y = 5.dp).width(tooltipWidth))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = axisWidth + 5.dp)) {
        points.forEachIndexed { index, point ->
            Text(point.label, Modifier.weight(1f).clip(RoundedCornerShape(6.dp))
                .clickable(enabled = point.counts != null, role = Role.Button) { select(index) }
                .padding(vertical = 3.dp), textAlign = TextAlign.Center,
                fontWeight = if (index == selection) FontWeight.SemiBold else FontWeight.Normal,
                color = if (index == selection) ActionBlue else MutedBlue,
                style = MaterialTheme.typography.labelSmall)
        }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        attendanceSeries.forEach { series ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(6.dp).background(series.color, CircleShape))
                Text(series.label, color = MutedBlue, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun TrendTooltip(period: String, counts: List<Int>, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(8.dp), color = Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shadowElevation = 4.dp) {
        Column(Modifier.padding(horizontal = 9.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(period, color = DeepBlue, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
            attendanceSeries.forEachIndexed { index, series ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(6.dp).background(series.color, RoundedCornerShape(2.dp)))
                    Text(series.label, Modifier.weight(1f), color = MutedBlue, style = MaterialTheme.typography.labelSmall)
                    Text(counts[index].toString(), color = DeepBlue, fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

private fun smoothCurve(points: List<Offset>): Path = Path().apply {
    val first = points.firstOrNull() ?: return@apply
    moveTo(first.x, first.y)
    if (points.size == 1) return@apply
    val slopes = points.zipWithNext { a, b -> (b.y - a.y) / (b.x - a.x) }
    val tangents = List(points.size) { index ->
        when (index) {
            0 -> slopes.first()
            points.lastIndex -> slopes.last()
            else -> {
                val before = slopes[index - 1]
                val after = slopes[index]
                if (before == 0f || after == 0f || before.sign != after.sign) 0f else 2f * before * after / (before + after)
            }
        }
    }
    for (index in slopes.indices) {
        val from = points[index]
        val to = points[index + 1]
        val dx = (to.x - from.x) / 3f
        cubicTo(from.x + dx, from.y + tangents[index] * dx, to.x - dx, to.y - tangents[index + 1] * dx, to.x, to.y)
    }
}
