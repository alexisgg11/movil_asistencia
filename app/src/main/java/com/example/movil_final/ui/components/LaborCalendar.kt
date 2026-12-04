package com.example.movil_final.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.movil_final.ui.people.schedule.localToday
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val spanishCalendar = Locale.forLanguageTag("es-PE")
private val shortDate = DateTimeFormatter.ofPattern("d MMM yyyy", spanishCalendar)
private val dayMonth = DateTimeFormatter.ofPattern("d MMM", spanishCalendar)
private val fullMonth = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", spanishCalendar)
private val firstAllowedDate = LocalDate.of(1900, 1, 1)
private val weekLabels = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")

internal fun LocalDate.compactDate(): String = format(shortDate).replace(".", "").lowercase(spanishCalendar)
internal fun LocalDate.compactDay(): String = format(dayMonth).replace(".", "").lowercase(spanishCalendar)

internal fun periodText(start: LocalDate, end: LocalDate): String = when {
    start == end -> start.compactDate()
    YearMonth.from(start) == YearMonth.from(end) -> "${start.dayOfMonth}–${end.compactDate()}"
    start.year == end.year -> "${start.compactDay()} – ${end.compactDate()}"
    else -> "${start.compactDate()} – ${end.compactDate()}"
}

@Composable
internal fun DateBar(start: LocalDate, end: LocalDate, open: () -> Unit, step: (Long) -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = Color(0xFFEAF1FA), shape = RoundedCornerShape(10.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 55.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ step(-1) }, Modifier.size(44.dp), enabled = start > firstAllowedDate) {
                AppIcon(Symbol.Left, Modifier.size(19.dp), Color(0xFF285A83), "Fecha anterior")
            }
            TextButton(open, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                AppIcon(Symbol.Calendar, Modifier.size(17.dp), MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(periodText(start, end), textAlign = TextAlign.Center, color = Color(0xFF164B78),
                    fontSize = 15.sp, fontWeight = FontWeight(660))
            }
            IconButton({ step(1) }, Modifier.size(44.dp)) {
                AppIcon(Symbol.Right, Modifier.size(19.dp), Color(0xFF285A83), "Fecha siguiente")
            }
        }
    }
}

@Composable
internal fun AttendancePeriodDialog(
    start: LocalDate,
    end: LocalDate,
    dismiss: () -> Unit,
    select: (LocalDate, LocalDate) -> Unit
) {
    val today = localToday()
    var range by remember { mutableStateOf(start != end) }
    var first by remember { mutableStateOf(minOf(start, today)) }
    var last by remember { mutableStateOf<LocalDate?>(minOf(end, today)) }
    var month by remember { mutableStateOf(YearMonth.from(first)) }
    val tooLong = last?.let { ChronoUnit.DAYS.between(first, it) > 365L } == true
    LaborDialog("Seleccionar fechas", dismiss, actions = {
        SecondaryAction("Cancelar", dismiss)
        PrimaryAction("Aplicar", { select(first, last ?: first) }, enabled = !tooLong && (!range || last != null))
    }) {
        LaborSegments(listOf("Día", "Rango"), if (range) 1 else 0) {
            val rangeMode = it == 1
            if (range != rangeMode) last = first
            range = rangeMode
        }
        Text(periodText(first, last ?: first), Modifier.fillMaxWidth().padding(vertical = 2.dp),
            textAlign = TextAlign.Center, color = Color(0xFF224D78), fontSize = 21.sp, fontWeight = FontWeight(670))
        CalendarGrid(month, first, if (range) last else first, today, navigate = { month = it }) { day ->
            if (!range || last != null) {
                first = day
                last = if (range) null else day
            } else {
                val anchor = first
                first = minOf(anchor, day)
                last = maxOf(anchor, day)
            }
        }
        if (tooLong) Text("Selecciona un período de hasta 366 días.", color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun SingleDayDatePicker(date: LocalDate, dismiss: () -> Unit, choose: (LocalDate) -> Unit) {
    var selected by remember { mutableStateOf(date) }
    var month by remember { mutableStateOf(YearMonth.from(date)) }
    LaborDialog("Seleccionar fecha", dismiss, actions = {
        SecondaryAction("Cancelar", dismiss)
        PrimaryAction("Aplicar", { choose(selected) })
    }) {
        Text(selected.compactDate(), Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = DeepBlue)
        CalendarGrid(month, selected, selected, navigate = { month = it }) { selected = it }
    }
}

@Composable
private fun CalendarGrid(
    month: YearMonth,
    first: LocalDate,
    last: LocalDate?,
    maximum: LocalDate? = null,
    navigate: (YearMonth) -> Unit,
    choose: (LocalDate) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ navigate(month.minusMonths(1)) }, enabled = month > YearMonth.from(firstAllowedDate)) {
            AppIcon(Symbol.Left, color = MutedBlue, description = "Mes anterior")
        }
        Text(month.format(fullMonth).replaceFirstChar { it.titlecase(spanishCalendar) },
            Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, color = DeepBlue)
        IconButton({ navigate(month.plusMonths(1)) }, enabled = maximum == null || month < YearMonth.from(maximum)) {
            AppIcon(Symbol.Right, color = MutedBlue, description = "Mes siguiente")
        }
    }
    Row(Modifier.fillMaxWidth()) {
        weekLabels.forEach { name ->
            Text(name, Modifier.weight(1f), textAlign = TextAlign.Center, color = MutedBlue,
                style = MaterialTheme.typography.bodySmall)
        }
    }
    val offset = month.atDay(1).dayOfWeek.value - 1
    val weeks = (offset + month.lengthOfMonth() + 6) / 7
    for (week in 0 until weeks) {
        Row(Modifier.fillMaxWidth()) {
            for (column in 0..6) {
                val number = week * 7 + column - offset + 1
                if (number in 1..month.lengthOfMonth()) {
                    val day = month.atDay(number)
                    CalendarDay(day, first, last, maximum == null || day <= maximum,
                        Modifier.weight(1f), choose)
                } else Spacer(Modifier.weight(1f).height(35.dp))
            }
        }
    }
}

@Composable
private fun CalendarDay(
    date: LocalDate, first: LocalDate, last: LocalDate?, enabled: Boolean,
    modifier: Modifier, choose: (LocalDate) -> Unit
) {
    val endpoint = date == first || date == last
    val inside = last != null && date > first && date < last
    val selectionColor = MaterialTheme.colorScheme.primaryContainer
    Box(
        modifier.heightIn(min = 37.dp)
            .selectable(endpoint || inside, enabled = enabled, role = Role.Button) { choose(date) }
            .semantics { contentDescription = date.displayDate() },
        contentAlignment = Alignment.Center
    ) {
        when {
            inside -> Spacer(Modifier.fillMaxWidth().height(29.dp).background(selectionColor))
            endpoint && last != null && first != last -> Spacer(
                Modifier.align(if (date == first) Alignment.CenterEnd else Alignment.CenterStart)
                    .fillMaxWidth(.5f).height(29.dp).background(selectionColor)
            )
        }
        val shape = RoundedCornerShape(18.dp)
        Box(Modifier.size(33.dp).clip(shape)
            .background(if (endpoint) MaterialTheme.colorScheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center) {
            Text(date.dayOfMonth.toString(), color = when {
                endpoint -> Color.White
                !enabled -> MutedBlue.copy(alpha = .48f)
                else -> DeepBlue
            }, style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (endpoint) FontWeight.Bold else FontWeight.Normal)
        }
    }
}
