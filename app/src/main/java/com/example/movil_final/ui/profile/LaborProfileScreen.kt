package com.example.movil_final.ui.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.movil_final.domain.*
import com.example.movil_final.domain.model.WorkSchedule
import com.example.movil_final.domain.model.WorkerRecord
import com.example.movil_final.ui.components.ContentCard
import com.example.movil_final.ui.components.DeepBlue
import com.example.movil_final.ui.components.EmptyCard
import com.example.movil_final.ui.components.MutedBlue
import com.example.movil_final.ui.components.PagePadding
import com.example.movil_final.ui.components.SectionHeading
import com.example.movil_final.ui.components.WorkerIdentity
import com.example.movil_final.ui.components.compactDate
import com.example.movil_final.ui.components.imagePicker
import com.example.movil_final.ui.components.workerPhoto
import com.example.movil_final.ui.export.SaveDocument
import com.example.movil_final.ui.navigation.LaborState
import com.example.movil_final.ui.navigation.LaborViewModel
import com.example.movil_final.ui.people.schedule.TodaySchedule
import com.example.movil_final.ui.people.schedule.localToday

@Composable
internal fun LaborProfileScreen(state: LaborState, model: LaborViewModel, save: SaveDocument) {
    var worker by remember { mutableStateOf<WorkerRecord?>(null) }
    var schedule by remember { mutableStateOf<WorkSchedule?>(null) }
    var site by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.session?.dni) {
        if (state.session?.personal == true) {
            model.withAccount({ profile(it) }) { worker = it }
            model.withAccount({ schedule(it, it.dni, localToday()) }) { schedule = it }
            model.withAccount({ profileSite(it) }) { site = it }
        }
    }
    val record = worker
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeading("Mi perfil")
        if (record != null) {
            val picture = workerPhoto(record, model)
            val pick = imagePicker(model) { bytes -> model.withAccount({ uploadPhoto(it, null, bytes) }) { worker = it } }
            WorkerIdentity(record, picture, pick)
            val padding = PaddingValues(horizontal = 15.dp, vertical = 12.dp)
            ContentCard(padding = padding) { PersonalDetails(record) }
            ContentCard(padding = padding) { JobDetails(record, site, schedule) }
            ContentCard(padding = padding) { TodaySchedule(record, schedule, state, model, save) }
        } else if (!state.busy) {
            state.session?.let { EmptyCard(it.name) }
        }
    }
}

@Composable
private fun PersonalDetails(worker: WorkerRecord) {
    Text("Datos personales", fontWeight = FontWeight.Bold, color = DeepBlue)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) { ProfileValue("DNI", worker.form.dni) }
        Box(Modifier.weight(1f)) { ProfileValue("Distrito", worker.form.district) }
    }
    ProfileValue("Correo", worker.form.email)
    ProfileValue("Dirección", worker.form.address)
}

@Composable
private fun JobDetails(worker: WorkerRecord, site: String?, schedule: WorkSchedule?) {
    Text("Información laboral", fontWeight = FontWeight.Bold, color = DeepBlue)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) { ProfileValue("Área", worker.area) }
        Box(Modifier.weight(1f)) { ProfileValue("Sede", site) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) { ProfileValue("Estado laboral", if (worker.active) "Activa" else "Inactiva") }
        Box(Modifier.weight(1f)) { ProfileValue("Horario vigente desde", schedule?.since?.compactDate()) }
    }
}

@Composable
private fun ProfileValue(label: String, value: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = MutedBlue, style = MaterialTheme.typography.bodySmall)
        Text(value?.ifBlank { "—" } ?: "—", color = DeepBlue, style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold)
    }
}
