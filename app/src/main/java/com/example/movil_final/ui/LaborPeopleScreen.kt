package com.example.movil_final.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import com.example.movil_final.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val directoryAvatars = listOf(
    Color(0xFFE7F0FB) to Color(0xFF235785),
    Color(0xFFE6F1EC) to Color(0xFF41635B),
    Color(0xFFEFE9F6) to Color(0xFF665282),
    Color(0xFFF7EBDD) to Color(0xFF855932)
)

@Composable
internal fun LaborPeopleScreen(state: LaborState, model: LaborViewModel, save: SaveDocument) {
    var page by rememberSaveable { mutableIntStateOf(1) }
    var filter by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<WorkerPage?>(null) }
    var selected by remember { mutableStateOf<WorkerRecord?>(null) }
    var editor by remember { mutableStateOf(false) }
    var config by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    LaunchedEffect(page, filter, revision) {
        if (filter.isNotEmpty()) delay(260)
        val query = filter
        val requestPage = page
        model.withAccount({ workers(it, query, requestPage) }) {
            if (filter == query && page == requestPage) result = it
        }
    }
    Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 17.dp, bottom = 5.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("Personas", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            OutlinedIconButton(onClick = { config = true }, enabled = !state.busy, shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                AppIcon(Symbol.Settings, Modifier.size(18.dp), MutedBlue, "Configuración de asistencias")
            }
            PrimaryAction("Nueva persona", { selected = null; editor = true }, enabled = !state.busy, icon = Symbol.Plus)
        }
        LaborField("Buscar por nombre o DNI", filter, { filter = it.take(120); page = 1 },
            hint = "Buscar por nombre o DNI", leading = Symbol.Search, showLabel = false)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (result?.rows?.isEmpty() == true) item { EmptyCard("No hay personas para esta búsqueda.") }
            items(result?.rows.orEmpty(), key = { it.form.dni }) { worker ->
                Surface(Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).clickable { selected = worker },
                    color = Color.White, shape = RoundedCornerShape(11.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        val (background, foreground) = directoryAvatars[Math.floorMod(worker.form.dni.hashCode(), directoryAvatars.size)]
                        LaborAvatar(workerPhoto(worker, model), worker.name, 44, background, foreground)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(worker.name, fontSize = 15.sp, fontWeight = FontWeight(650), color = DeepBlue)
                            worker.job?.let { DirectoryLabel(Symbol.Briefcase, it) }
                        }
                        Text(if (worker.active) "Activa" else "Inactiva", style = MaterialTheme.typography.labelSmall,
                            color = if (worker.active) SuccessGreen else MutedBlue, fontWeight = FontWeight.SemiBold)
                        AppIcon(Symbol.Right, Modifier.size(17.dp), MutedBlue)
                    }
                }
            }
        }
        result?.let { DirectoryPages(it, state.busy) { page = it } }
    }
    if (editor) {
        WorkerEditor(selected, state, model, onClose = { editor = false }) {
            selected = it
            editor = false
            revision++
        }
    } else {
        selected?.let { worker ->
            WorkerDossier(worker, state, model, save, { selected = null }, { editor = true }) {
                selected = it
                revision++
            }
        }
    }
    if (config) StationSettings(state, model) { config = false }
}

@Composable
private fun DirectoryLabel(icon: Symbol, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        AppIcon(icon, Modifier.size(14.dp), MaterialTheme.colorScheme.secondary)
        Text(value, color = MutedBlue, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DirectoryPages(loaded: WorkerPage, busy: Boolean, navigate: (Int) -> Unit) {
    val pages = ((loaded.total + loaded.size - 1) / loaded.size).toInt().coerceAtLeast(1)
    val firstPage = (loaded.page - 2).coerceIn(1, (pages - 4).coerceAtLeast(1))
    val shown = firstPage..(firstPage + 4).coerceAtMost(pages)
    val first = if (loaded.total == 0L) 0 else (loaded.page - 1L) * loaded.size + 1
    val last = (loaded.page.toLong() * loaded.size).coerceAtMost(loaded.total)
    HorizontalDivider(color = Color(0xFFE2EAF3))
    Column(Modifier.fillMaxWidth().heightIn(min = 59.dp).padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            IconButton({ navigate(loaded.page - 1) }, Modifier.size(40.dp), enabled = loaded.page > 1 && !busy) {
                AppIcon(Symbol.Left, Modifier.size(15.dp), description = "Página anterior")
            }
            for (number in shown) {
                val selected = number == loaded.page
                TextButton({ navigate(number) }, Modifier.size(40.dp), enabled = !busy,
                    contentPadding = PaddingValues(0.dp),
                    shape = RoundedCornerShape(7.dp),
                    colors = ButtonDefaults.textButtonColors(
                        containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    )) { Text(number.toString(), color = if (selected) MaterialTheme.colorScheme.primary else DeepBlue) }
            }
            IconButton({ navigate(loaded.page + 1) }, Modifier.size(40.dp), enabled = loaded.page < pages && !busy) {
                AppIcon(Symbol.Right, Modifier.size(15.dp), description = "Página siguiente")
            }
        }
        Text("$first–$last de ${loaded.total}", style = MaterialTheme.typography.bodySmall, color = MutedBlue)
    }
}

@Composable
private fun WorkerDossier(worker: WorkerRecord, state: LaborState, model: LaborViewModel, save: SaveDocument,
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

private enum class CardChange(val label: String, val warning: String) {
    Revoke("Revocar", "El QR de este carné dejará de funcionar para marcar asistencia."),
    Replace("Reemitir", "El QR anterior dejará de funcionar para marcar asistencia. Se generará un carné con un QR nuevo.")
}

private data class CardPhotoReview(val photo: String, val download: Boolean)

@Composable
private fun CardManager(worker: WorkerRecord, state: LaborState, model: LaborViewModel, save: SaveDocument,
                        close: () -> Unit, update: (WorkerRecord) -> Unit) {
    val context = LocalContext.current
    var delivery by remember { mutableStateOf<DeliveryStatus?>(null) }
    var pendingChange by remember(worker.form.dni) { mutableStateOf<CardChange?>(null) }
    var photoReview by remember(worker.form.dni) { mutableStateOf<CardPhotoReview?>(null) }
    val profilePhoto = worker.photo?.takeIf { it != worker.officialPhoto }
    val picture = workerPhoto(worker, model)

    fun downloadPdf() {
        model.withAccount({ cardPdf(it, worker.form.dni) }) {
            save(DocumentFile("carne-${worker.form.dni}.pdf", PDF, it))
        }
    }

    LaborDialog("Acceso y carné", close, busy = state.busy, message = state.message, actions = {
        SecondaryAction("Cancelar", close, enabled = !state.busy)
        PrimaryAction(if (worker.activated) "Restablecer clave" else "Emitir y enviar", {
            model.withAccount({ invite(it, worker, worker.activated) }) {
                delivery = it
                if (!worker.activated) update(worker.copy(card = true))
            }
        }, enabled = !state.busy && worker.active && worker.form.email.isNotBlank() &&
            (worker.activated || worker.officialPhoto != null), icon = Symbol.Mail)
    }) {
        Surface(shape = RoundedCornerShape(9.dp), color = Color(0xFFF3F7FC),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Row(Modifier.fillMaxWidth().padding(9.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LaborAvatar(picture, worker.name, 43)
                Column(Modifier.weight(1f)) {
                    Text(worker.name, color = DeepBlue, fontWeight = FontWeight.Bold)
                    worker.job?.let { Text(it, color = MutedBlue, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        AccessStatus("Acceso a la app", if (worker.activated) "Activo" else "Sin activar")
        LaborField("Enviar a", worker.form.email, {}, enabled = false, trailing = Symbol.Mail)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AccessStatus("Carné QR", if (worker.card) "Vigente" else "Por emitir")
        if (profilePhoto != null) {
            SecondaryAction("Usar foto de perfil", { photoReview = CardPhotoReview(profilePhoto, download = false) },
                enabled = !state.busy && picture != null, icon = Symbol.Camera)
        } else if (worker.officialPhoto == null) {
            Text("Carga una foto oficial tocando el avatar de la ficha.", color = MutedBlue)
        } else if (!worker.activated) {
            Text("Se adjuntará el carné en PDF junto con el enlace de activación.", color = MutedBlue,
                style = MaterialTheme.typography.bodyMedium)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val padding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
            val hasCard = worker.card && !state.busy
            SecondaryAction("PDF", {
                if (profilePhoto == null) downloadPdf()
                else photoReview = CardPhotoReview(profilePhoto, download = true)
            }, Modifier.weight(.8f).semantics { contentDescription = "Descargar PDF" },
                enabled = hasCard && (profilePhoto == null || picture != null), icon = Symbol.Download,
                contentPadding = padding)
            SecondaryAction("Revocar", { pendingChange = CardChange.Revoke }, Modifier.weight(1.1f),
                enabled = hasCard, icon = Symbol.Lock, contentPadding = padding)
            SecondaryAction(if (worker.card) "Reemitir" else "Emitir", {
                if (worker.card) pendingChange = CardChange.Replace
                else model.withAccount({ card(it, worker, false) }, update)
            }, Modifier.weight(1.1f), enabled = !state.busy && worker.active && worker.officialPhoto != null,
                icon = Symbol.Exchange, contentPadding = padding)
        }
        delivery?.let { result ->
            Text(when (result.status) {
                "ENVIADO" -> "Correo enviado"
                "VISTA_PREVIA" -> "Invitación de prueba creada"
                else -> "Error de envío"
            }, fontWeight = FontWeight.SemiBold)
            result.previewUrl?.let { url ->
                TextButton(onClick = { openBrowser(context, url) }) { Text("Abrir enlace de prueba") }
            }
            if (result.status == "ERROR") {
                result.message?.let { Text(it, color = MutedBlue, style = MaterialTheme.typography.bodyMedium) }
                TextButton(onClick = { model.withAccount({ retryMail(it, worker) }) { delivery = it } }, enabled = !state.busy) {
                    Text("Reintentar envío")
                }
            }
        }
    }
    photoReview?.let { review ->
        val dismiss = { if (!state.busy) photoReview = null }
        LaborDialog("Validar foto del carné", dismiss, busy = state.busy, message = state.message, actions = {
            SecondaryAction("Cancelar", dismiss, enabled = !state.busy)
            PrimaryAction(if (review.download) "Validar y descargar" else "Validar foto", {
                model.withAccount({ approvePhoto(it, worker.form.dni, review.photo) }) { result ->
                    update(result)
                    photoReview = null
                    if (review.download) downloadPdf()
                }
            }, enabled = !state.busy && review.photo == profilePhoto && picture != null)
        }) {
            LaborAvatar(picture, worker.name, 72)
            Text("Esta foto se usará en el carné. El QR vigente se conserva.", color = MutedBlue)
        }
    }
    pendingChange?.let { change ->
        val dismiss = { if (!state.busy) pendingChange = null }
        LaborDialog("¿${change.label} el carné?", dismiss, busy = state.busy, message = state.message, actions = {
            SecondaryAction("Cancelar", dismiss, enabled = !state.busy)
            PrimaryAction("${change.label} carné", {
                model.withAccount({
                    when (change) {
                        CardChange.Revoke -> revokeCard(it, worker)
                        CardChange.Replace -> card(it, worker, true)
                    }
                }) { result ->
                    update(result)
                    pendingChange = null
                }
            }, enabled = !state.busy)
        }) {
            Text(change.warning, color = MutedBlue, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun AccessStatus(label: String, status: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), color = DeepBlue, fontWeight = FontWeight.Bold)
        Text(status, color = MutedBlue, style = MaterialTheme.typography.bodySmall)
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
internal fun InformationRow(symbol: Symbol, label: String, value: String) {
    if (value.isBlank()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppIcon(symbol, color = MaterialTheme.colorScheme.primary)
            DetailValue(label, value)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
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

@Composable
internal fun WorkerIdentity(worker: WorkerRecord, picture: ByteArray?, photo: (() -> Unit)? = null) {
    Surface(Modifier.fillMaxWidth(), color = Color(0xFFF7FAFE), shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFFE5EDF6))) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 11.dp).heightIn(min = 74.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(if (photo == null) Modifier else Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = photo)) {
                LaborAvatar(picture, worker.name, 68)
                if (photo != null) {
                    Surface(Modifier.align(Alignment.BottomEnd).size(26.dp), shape = RoundedCornerShape(13.dp),
                        color = MaterialTheme.colorScheme.primary) {
                        Box(contentAlignment = Alignment.Center) {
                            AppIcon(Symbol.Camera, Modifier.size(15.dp), Color.White, "Cambiar foto")
                        }
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(worker.name, fontWeight = FontWeight(650), fontSize = 19.sp, lineHeight = 24.sp, color = DeepBlue)
                worker.job?.let { Text(it, color = MutedBlue, style = MaterialTheme.typography.bodySmall) }
                if (worker.form.phone.isNotBlank()) Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(Symbol.Phone, Modifier.size(14.dp), MutedBlue)
                    Text("${worker.form.prefix} ${worker.form.phone}", color = MutedBlue,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
internal fun workerPhoto(worker: WorkerRecord, model: LaborViewModel): ByteArray? {
    val dni = worker.form.dni
    val id = worker.photo ?: worker.officialPhoto
    var bytes by remember(dni, id) { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(dni, id) { bytes = id?.let { model.workerPhoto(dni, it) } }
    return bytes
}

@Composable
internal fun DetailValue(label: String, value: String) {
    if (value.isBlank()) return
    Column {
        Text(label, color = MutedBlue, style = MaterialTheme.typography.bodySmall)
        Text(value, fontWeight = FontWeight.SemiBold, color = DeepBlue, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun imagePicker(model: LaborViewModel, receive: (ByteArray) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val image = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val output = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        while (output.size() <= 5 * 1024 * 1024) {
                            val count = input.read(chunk)
                            if (count < 0) break
                            output.write(chunk, 0, count)
                        }
                        output.toByteArray().takeIf { it.isNotEmpty() && it.size <= 5 * 1024 * 1024 }
                    }
                }.getOrNull()
            }
            if (image == null) model.notify("Selecciona una imagen de hasta 5 MB.") else receive(image)
        }
    }
    return { launcher.launch("image/*") }
}
