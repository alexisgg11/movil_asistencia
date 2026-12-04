package com.example.movil_final.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import java.time.LocalTime
import java.util.Locale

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
