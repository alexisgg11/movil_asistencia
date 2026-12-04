package com.example.movil_final.ui.people

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.movil_final.domain.*
import com.example.movil_final.domain.model.WorkerRecord
import com.example.movil_final.ui.components.AppIcon
import com.example.movil_final.ui.components.InformationRow
import com.example.movil_final.ui.components.LaborDialog
import com.example.movil_final.ui.components.LaborTabs
import com.example.movil_final.ui.components.MutedBlue
import com.example.movil_final.ui.components.PrimaryAction
import com.example.movil_final.ui.components.SecondaryAction
import com.example.movil_final.ui.components.SuccessGreen
import com.example.movil_final.ui.components.Symbol
import com.example.movil_final.ui.components.WorkerIdentity
import com.example.movil_final.ui.components.imagePicker
import com.example.movil_final.ui.components.workerPhoto
import com.example.movil_final.ui.export.SaveDocument
import com.example.movil_final.ui.history.LaborHistoryContent
import com.example.movil_final.ui.navigation.LaborState
import com.example.movil_final.ui.navigation.LaborViewModel
import com.example.movil_final.ui.people.schedule.LaborSchedulePane

@Composable
internal fun WorkerDossier(worker: WorkerRecord, state: LaborState, model: LaborViewModel, save: SaveDocument,
                          close: () -> Unit, edit: () -> Unit, update: (WorkerRecord) -> Unit) {
    var tab by rememberSaveable(worker.form.dni) { mutableIntStateOf(0) }
    var card by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(false) }
    val picture = workerPhoto(worker, model)
    val picker = imagePicker(model) { bytes ->
        model.withAccount({ uploadPhoto(it, worker.form.dni, bytes) }, update)
    }
    if (card) {
        CardManager(worker, state, model, save, { card = false }, update)
        return
    }
    LaborDialog("Ficha del trabajador", close, busy = state.busy, scrollKey = tab, actions = {
        SecondaryAction("Cerrar", close)
        if (tab == 0) PrimaryAction("Editar", edit, enabled = !state.busy, icon = Symbol.Edit)
    }) {
        WorkerIdentity(worker, picture) { picker() }
        LaborTabs(listOf("Datos", "Horario", "Historial"), tab) { tab = it }
        when (tab) {
            0 -> {
                InformationRow(Symbol.Identity, "DNI", worker.form.dni)
                worker.area?.let { InformationRow(Symbol.Building, "Área", it) }
                InformationRow(Symbol.Mail, "Correo electrónico", worker.form.email)
                InformationRow(Symbol.Pin, "Distrito", worker.form.district)
                InformationRow(Symbol.Home, "Dirección", worker.form.address)
                Surface(Modifier.fillMaxWidth().clickable(enabled = !state.busy) { card = true },
                    color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AppIcon(Symbol.Identity, color = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Acceso y carné", fontWeight = FontWeight.SemiBold)
                            Text("Invitación y QR fijo", color = MutedBlue, style = MaterialTheme.typography.bodyMedium)
                        }
                        AppIcon(Symbol.Right, Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (worker.active) "Activa" else "Inactiva",
                        color = if (worker.active) SuccessGreen else MutedBlue, fontWeight = FontWeight.SemiBold)
                    SecondaryAction(if (worker.active) "Desactivar" else "Activar", { status = true },
                        enabled = !state.busy)
                }
            }
            1 -> LaborSchedulePane(worker, state, model, save, editable = true)
            else -> LaborHistoryContent(state, model, save, own = false, worker = worker.form.dni)
        }
    }
    if (status) {
        val dismiss = { if (!state.busy) status = false }
        val label = if (worker.active) "Desactivar" else "Activar"
        LaborDialog("$label trabajador", dismiss, busy = state.busy, message = state.message, actions = {
            SecondaryAction("Cancelar", dismiss, enabled = !state.busy)
            PrimaryAction(label, {
                model.withAccount({ active(it, worker, !worker.active) }) { update(it); status = false }
            }, enabled = !state.busy)
        }) {
            Text(worker.name, fontWeight = FontWeight.Bold)
            Text(if (worker.active) "Su acceso y su carné dejarán de estar vigentes."
                else "La ficha volverá a quedar activa.", color = MutedBlue)
        }
    }
}
