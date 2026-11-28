package com.example.movil_final.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.Color
import com.example.movil_final.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        model.withAccount({ workers(it, filter, page) }) { result = it }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 17.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Personas", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            IconButton(onClick = { config = true }, enabled = !state.busy) {
                AppIcon(Symbol.Settings, description = "Configuración de asistencias")
            }
            Button({ selected = null; editor = true }, enabled = !state.busy, shape = RoundedCornerShape(9.dp)) { Text("Nueva persona") }
        }
        LineField("Buscar por nombre o DNI", filter, { filter = it; page = 1 })
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (result?.rows?.isEmpty() == true) item { EmptyCard("No hay personas para esta búsqueda.") }
            items(result?.rows.orEmpty(), key = { it.form.dni }) { worker ->
                ContentCard(Modifier.fillMaxWidth().clickable { selected = worker }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        LaborAvatar(null, worker.name, 45)
                        Column(Modifier.weight(1f)) {
                            Text(worker.name, fontWeight = FontWeight.Bold)
                            worker.job?.let { Text(it, color = MutedBlue) }
                            worker.area?.let { Text(it, color = MutedBlue, style = MaterialTheme.typography.bodySmall) }
                        }
                        Text(if (worker.active) "Activa" else "Inactiva", style = MaterialTheme.typography.bodySmall)
                        AppIcon(Symbol.Right, Modifier.size(15.dp))
                    }
                }
            }
        }
        result?.let { loaded ->
            val pages = ((loaded.total + loaded.size - 1) / loaded.size).toInt().coerceAtLeast(1)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ page-- }, enabled = page > 1 && !state.busy) {
                        AppIcon(Symbol.Left, description = "Página anterior")
                    }
                    Text("$page de $pages", fontWeight = FontWeight.SemiBold)
                    IconButton({ page++ }, enabled = page < pages && !state.busy) {
                        AppIcon(Symbol.Right, description = "Página siguiente")
                    }
                }
                Text("${loaded.total} personas", style = MaterialTheme.typography.bodySmall, color = MutedBlue)
            }
        }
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
    LaborDialog("Ficha del trabajador", close, actions = {
        OutlinedButton(close, shape = RoundedCornerShape(9.dp)) { Text("Cerrar") }
        if (tab == 0) Button(edit, enabled = !state.busy, shape = RoundedCornerShape(9.dp)) { Text("Editar") }
    }) {
        WorkerIdentity(worker, picture) { picker() }
        TabRow(selectedTabIndex = tab, containerColor = Color.White) {
            listOf("Datos", "Horario", "Historial").forEachIndexed { index, label ->
                Tab(selected = tab == index, onClick = { tab = index },
                    modifier = Modifier.background(if (tab == index) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                    text = { Text(label, style = MaterialTheme.typography.titleSmall) })
            }
        }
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
                InformationRow(Symbol.Identity, "Código de trabajador", worker.form.code)
                InformationRow(Symbol.Check, "Estado", if (worker.active) "Activa" else "Inactiva")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Permiso de portería", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Switch(worker.reader, { granted ->
                        model.withAccount({ reader(it, worker, granted) }, update)
                    }, enabled = !state.busy)
                }
                TextButton(onClick = { status = true }, enabled = !state.busy) {
                    Text(if (worker.active) "Dar de baja" else "Reactivar")
                }
            }
            1 -> LaborSchedulePane(worker, state, model, save, editable = true)
            else -> LaborHistoryContent(state, model, save, own = false, worker = worker.form.dni)
        }
    }
    if (status) AlertDialog(onDismissRequest = { status = false },
        title = { Text(if (worker.active) "Dar de baja" else "Reactivar") },
        text = { Text(worker.name) },
        confirmButton = {
            Button({ model.withAccount({ active(it, worker, !worker.active) }) { update(it); status = false } },
                enabled = !state.busy) { Text("Confirmar") }
        }, dismissButton = { TextButton({ status = false }) { Text("Cancelar") } })
}

@Composable
internal fun LaborProfileScreen(state: LaborState, model: LaborViewModel, save: SaveDocument) {
    var worker by remember { mutableStateOf<WorkerRecord?>(null) }
    LaunchedEffect(state.session?.dni) { if (state.session?.personal == true) model.withAccount({ profile(it) }) { worker = it } }
    val record = worker
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(17.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)) {
        SectionHeading("Mi perfil")
        if (record != null) {
            val picture = workerPhoto(record, model)
            val pick = imagePicker(model) { bytes -> model.withAccount({ uploadPhoto(it, null, bytes) }) { worker = it } }
            WorkerIdentity(record, picture, pick)
            ContentCard { PersonalDetails(record) }
            ContentCard { JobDetails(record) }
            ContentCard { TodaySchedule(record, state, model, save) }
        } else if (!state.busy) {
            state.session?.let { EmptyCard(it.name) }
        }
    }
}

@Composable
private fun CardManager(worker: WorkerRecord, state: LaborState, model: LaborViewModel, save: SaveDocument,
                        close: () -> Unit, update: (WorkerRecord) -> Unit) {
    val context = LocalContext.current
    var delivery by remember { mutableStateOf<DeliveryStatus?>(null) }
    var revoke by remember { mutableStateOf(false) }
    LaborDialog("Acceso y carné", close, actions = {
        TextButton(close) { Text("Cerrar") }
        Button(onClick = {
            model.withAccount({ invite(it, worker, worker.activated) }) {
                delivery = it
                if (!worker.activated) update(worker.copy(card = true))
            }
        }, enabled = !state.busy && worker.active && worker.form.email.isNotBlank() &&
            (worker.activated || worker.officialPhoto != null)) {
            Text(if (worker.activated) "Restablecer clave" else if (worker.card) "Enviar invitación" else "Emitir y enviar")
        }
    }) {
        Text(worker.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        DetailValue("Enviar a", worker.form.email)
        DetailValue("Acceso a la app", if (worker.activated) "Activo" else "Sin activar")
        DetailValue("Carné QR", if (worker.card) "Vigente" else "Por emitir")
        if (worker.officialPhoto == null) {
            Text("Carga una foto oficial tocando el avatar de la ficha.", color = MutedBlue)
        }
        if (worker.card) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                OutlinedButton(onClick = {
                    model.withAccount({ cardPdf(it, worker.form.dni) }) {
                        save(DocumentFile("carne-${worker.form.dni}.pdf", PDF, it))
                    }
                }, enabled = !state.busy) { Text("Descargar PDF") }
                TextButton(onClick = { revoke = true }, enabled = !state.busy) { Text("Revocar") }
            }
        }
        TextButton(onClick = { model.withAccount({ card(it, worker, worker.card) }, update) },
            enabled = !state.busy && worker.active && worker.officialPhoto != null) {
            Text(if (worker.card) "Reemitir carné" else "Emitir carné")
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
                TextButton(onClick = { model.withAccount({ retryMail(it, worker) }) { delivery = it } }, enabled = !state.busy) {
                    Text("Reintentar envío")
                }
            }
        }
    }
    if (revoke) AlertDialog(onDismissRequest = { revoke = false }, title = { Text("Revocar carné") },
        text = { Text("El carné dejará de servir para marcar asistencia.") },
        confirmButton = { Button(onClick = {
            model.withAccount({ revokeCard(it, worker) }) { update(it); revoke = false }
        }) { Text("Revocar") } }, dismissButton = { TextButton({ revoke = false }) { Text("Cancelar") } })
}

@Composable
private fun WorkerEditor(current: WorkerRecord?, state: LaborState, model: LaborViewModel, onClose: () -> Unit,
                         save: (WorkerRecord) -> Unit) {
    var draft by remember { mutableStateOf(current?.form ?: WorkerDraft()) }
    var areas by remember { mutableStateOf<List<CatalogOption>>(emptyList()) }
    var jobs by remember { mutableStateOf<List<CatalogOption>>(emptyList()) }
    var prefixes by remember { mutableStateOf<List<PhonePrefix>>(emptyList()) }
    var catalog by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        model.withAccount({ areas(it) }) { areas = it }
        model.withAccount({ phonePrefixes(it) }) { prefixes = it }
    }
    LaunchedEffect(draft.areaId) {
        jobs = emptyList()
        draft.areaId?.let { id -> model.withAccount({ jobs(it, id) }) { jobs = it } }
    }
    LaborDialog(if (current == null) "Nueva persona" else "Editar datos", onClose, actions = {
        TextButton(onClose) { Text("Cancelar") }
        Button(onClick = { model.withAccount({ saveWorker(it, draft, current == null) }, save) },
            enabled = !state.busy && draft.dni.length == 8 && draft.firstNames.isNotBlank() &&
                draft.lastNames.isNotBlank() && (draft.email.isBlank() ||
                android.util.Patterns.EMAIL_ADDRESS.matcher(draft.email.trim()).matches())) { Text("Guardar") }
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f)) { DniField(draft.dni, { draft = draft.copy(dni = it) }, current == null && !state.busy) }
            if (current == null) {
                OutlinedButton(onClick = {
                    model.withAccount({ lookup(it, draft.dni) }) { (first, last) ->
                        draft = draft.copy(firstNames = first, lastNames = last)
                    }
                }, enabled = !state.busy && draft.dni.length == 8) { Text("Buscar") }
            }
        }
        LineField("Nombres", draft.firstNames, { draft = draft.copy(firstNames = it) })
        LineField("Apellidos", draft.lastNames, { draft = draft.copy(lastNames = it) })
        CatalogPicker("Área", areas, draft.areaId, { draft = draft.copy(areaId = it, jobId = null) }) { catalog = "Área" }
        CatalogPicker("Cargo", jobs, draft.jobId, { draft = draft.copy(jobId = it) }, draft.areaId != null) { catalog = "Cargo" }
        LineField("Código de trabajador", draft.code, { draft = draft.copy(code = it) })
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            PhonePrefixPicker(draft.prefix, prefixes, { draft = draft.copy(prefix = it) }, Modifier.width(101.dp))
            LineField("Teléfono", draft.phone, { value -> draft = draft.copy(phone = value.filter(Char::isDigit).take(16)) },
                Modifier.weight(1f), KeyboardType.Phone)
        }
        LineField("Correo electrónico", draft.email, { draft = draft.copy(email = it) }, keyboard = KeyboardType.Email)
        LineField("Distrito", draft.district, { draft = draft.copy(district = it) })
        LineField("Dirección", draft.address, { draft = draft.copy(address = it) })
    }
    catalog?.let { label ->
        var name by remember(label) { mutableStateOf("") }
        AlertDialog(onDismissRequest = { catalog = null }, title = { Text("Nuevo " + label.lowercase()) },
            text = { LineField("Nombre", name, { name = it }) },
            confirmButton = {
                Button(onClick = {
                    val isArea = label == "Área"
                    model.withAccount({ addCatalog(it, name, if (isArea) null else draft.areaId) }) { value ->
                        if (isArea) {
                            areas = (areas + value).sortedBy { it.name }
                            draft = draft.copy(areaId = value.id, jobId = null)
                        } else {
                            jobs = (jobs + value).sortedBy { it.name }
                            draft = draft.copy(jobId = value.id)
                        }
                        catalog = null
                    }
                }, enabled = name.isNotBlank() && !state.busy) { Text("Guardar") }
            }, dismissButton = { TextButton({ catalog = null }) { Text("Cancelar") } })
    }
}

@Composable
internal fun CatalogPicker(label: String, options: List<CatalogOption>, value: Long?, select: (Long?) -> Unit,
                           enabled: Boolean = true, add: (() -> Unit)? = null) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text(options.firstOrNull { it.id == value }?.name ?: label, Modifier.weight(1f))
            Text("⌄")
        }
        DropdownMenu(expanded, { expanded = false }) {
            DropdownMenuItem(text = { Text("Sin selección") }, onClick = { expanded = false; select(null) })
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option.name) }, onClick = { expanded = false; select(option.id) })
            }
            add?.let { callback ->
                DropdownMenuItem(text = { Text("Añadir " + label.lowercase()) }, onClick = { expanded = false; callback() })
            }
        }
    }
}

@Composable
private fun PhonePrefixPicker(value: String, options: List<PhonePrefix>, select: (String) -> Unit, modifier: Modifier) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton({ menu = true }, enabled = options.isNotEmpty(), modifier = Modifier.padding(top = 6.dp)) { Text(value) }
        DropdownMenu(menu, { menu = false }) {
            options.forEach { prefix ->
                DropdownMenuItem({ Text(prefix.code + "  " + prefix.country) }, { select(prefix.code); menu = false })
            }
        }
    }
}

@Composable
private fun PersonalDetails(worker: WorkerRecord) {
    Text("Datos personales", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    DetailValue("DNI", worker.form.dni)
    DetailValue("Correo", worker.form.email)
    AddressDetail("Distrito", worker.form.district, Symbol.Pin)
    AddressDetail("Dirección", worker.form.address, Symbol.Home)
}

@Composable
private fun InformationRow(symbol: Symbol, label: String, value: String) {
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
private fun AddressDetail(label: String, value: String, symbol: Symbol) {
    if (value.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        AppIcon(symbol, Modifier.size(17.dp), MutedBlue)
        DetailValue(label, value)
    }
}

@Composable
private fun JobDetails(worker: WorkerRecord) {
    Text("Información laboral", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    DetailValue("Código de trabajador", worker.form.code)
    worker.area?.let { DetailValue("Área", it) }
    worker.job?.let { DetailValue("Cargo", it) }
    DetailValue("Estado", if (worker.active) "Activa" else "Inactiva")
}

@Composable
private fun WorkerIdentity(worker: WorkerRecord, picture: ByteArray?, photo: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = Color(0xFFF7FAFE), shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(Modifier.padding(15.dp).heightIn(min = 82.dp), horizontalArrangement = Arrangement.spacedBy(13.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable(onClick = photo)) { LaborAvatar(picture, worker.name, 76) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(worker.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, color = DeepBlue)
                worker.job?.let { Text(it, color = MutedBlue) }
                if (worker.form.phone.isNotBlank()) Text("${worker.form.prefix} ${worker.form.phone}", color = MutedBlue)
            }
        }
    }
}

@Composable
private fun workerPhoto(worker: WorkerRecord, model: LaborViewModel): ByteArray? {
    var bytes by remember(worker.photo) { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(worker.photo) {
        worker.photo?.let { id -> model.withAccount({ photo(it, worker.form.dni, id) }) { bytes = it } }
    }
    return bytes
}

@Composable
internal fun DetailValue(label: String, value: String) {
    if (value.isBlank()) return
    Column {
        Text(label, color = MutedBlue, style = MaterialTheme.typography.bodyMedium)
        Text(value, fontWeight = FontWeight.SemiBold, color = DeepBlue, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun LineField(label: String, value: String, change: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth(),
                       keyboard: KeyboardType = KeyboardType.Text) {
    OutlinedTextField(value, change, modifier, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard))
}

@Composable
internal fun LaborDialog(title: String, close: () -> Unit, actions: @Composable RowScope.() -> Unit,
                         body: @Composable ColumnScope.() -> Unit) {
    val maximumHeight = (LocalConfiguration.current.screenHeightDp - 56).coerceAtLeast(240).dp
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 620.dp).fillMaxWidth(.94f), shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().heightIn(max = maximumHeight).padding(17.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = DeepBlue)
                    IconButton(close) { AppIcon(Symbol.Close, description = "Cerrar diálogo") }
                }
                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp), content = body)
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically, content = actions)
            }
        }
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
