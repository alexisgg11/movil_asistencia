package com.example.movil_final.ui.legacy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.movil_final.ui.attendance.QrScanner
import com.example.movil_final.ui.components.AppIcon
import com.example.movil_final.ui.components.ContentCard
import com.example.movil_final.ui.components.DeepBlue
import com.example.movil_final.ui.components.EmptyCard
import com.example.movil_final.ui.components.MutedBlue
import com.example.movil_final.ui.components.PrimaryAction
import com.example.movil_final.ui.components.SecondaryAction
import com.example.movil_final.ui.components.SectionHeading
import com.example.movil_final.ui.components.SuccessGreen
import com.example.movil_final.ui.components.Symbol
import com.example.movil_final.ui.components.displayTime
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay

@Composable
fun JornadaScreen(state: AppState, model: AppViewModel) {
    val active = state.active
    var closeDialog by rememberSaveable(active?.jornada?.id) { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    var duration by rememberSaveable { mutableStateOf("60") }
    LaunchedEffect(active?.jornada?.id) {
        val endsAt = active?.jornada?.endsAt ?: return@LaunchedEffect
        delay(Duration.between(Instant.now(), endsAt).toMillis().coerceAtLeast(0) + 500)
        model.refresh()
    }

    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { SectionHeading("Marcar asistencia", model::refresh, !state.busy) }
        when {
            active != null -> {
                item {
                    ContentCard {
                        Text(active.jornada.name, style = MaterialTheme.typography.titleLarge, color = DeepBlue)
                        Text("${active.marked} de ${active.expected} marcaciones", color = MutedBlue)
                        Text("Cierra a las ${active.jornada.endsAt.displayTime()} (Lima)",
                            style = MaterialTheme.typography.bodyMedium, color = MutedBlue)
                    }
                }
                item {
                    key(active.jornada.id) {
                        QrScanner(enabled = !state.busy && !closeDialog && state.receipt == null) { code ->
                            model.mark(active.jornada.id, code)
                        }
                    }
                }
                item {
                    SecondaryAction("Cerrar jornada", { closeDialog = true }, Modifier.fillMaxWidth(), !state.busy)
                }
            }
            state.activeLoaded -> item {
                val minutes = duration.toIntOrNull() ?: 0
                ContentCard {
                    Text("Abrir jornada", style = MaterialTheme.typography.titleLarge, color = DeepBlue)
                    Text("Al abrir la jornada podrás escanear los QR de las personas convocadas.", color = MutedBlue)
                    OutlinedTextField(title, { title = it.take(100) }, Modifier.fillMaxWidth(), singleLine = true,
                        enabled = !state.busy, label = { Text("Nombre de la jornada") })
                    OutlinedTextField(duration, { duration = it.filter { digit -> digit in '0'..'9' }.take(3) },
                        Modifier.fillMaxWidth(), enabled = !state.busy, singleLine = true,
                        label = { Text("Duración en minutos") }, supportingText = { Text("De 1 a 720 minutos") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    PrimaryAction("Abrir jornada", {
                        model.openJornada(title.trim(), minutes) { title = "" }
                    }, Modifier.fillMaxWidth(), !state.busy && title.isNotBlank() && minutes in 1..720, Symbol.Qr)
                }
            }
            !state.busy -> item { EmptyCard("Pulsa Actualizar para consultar la jornada activa.") }
        }
    }

    if (closeDialog && active != null) {
        AlertDialog(onDismissRequest = { if (!state.busy) closeDialog = false }, title = { Text("Cerrar jornada") },
            text = { Text("Se generará el Excel de ${active.jornada.name}.") },
            confirmButton = {
                TextButton({ model.closeJornada(active.jornada.id) { closeDialog = false } }, enabled = !state.busy) {
                    Text("Cerrar jornada")
                }
            }, dismissButton = { TextButton({ closeDialog = false }, enabled = !state.busy) { Text("Cancelar") } })
    }
    state.receipt?.let { receipt ->
        AlertDialog(onDismissRequest = model::dismissReceipt, icon = { AppIcon(Symbol.Check, color = SuccessGreen) },
            title = { Text(if (receipt.alreadyMarked) "Asistencia ya registrada" else "Asistencia registrada") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(receipt.name, fontWeight = FontWeight.SemiBold)
                    Text("DNI ${receipt.dni}")
                    Text(receipt.entry.jornada)
                    Text("${receipt.entry.markedAt.displayTime()} (Lima)")
                }
            }, confirmButton = { TextButton(model::dismissReceipt) { Text("Listo") } })
    }
}
