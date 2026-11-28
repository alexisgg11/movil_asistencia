package com.example.movil_final.ui

import android.util.Patterns
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.movil_final.domain.*
import kotlinx.coroutines.delay

private val workerTabs = listOf("Datos", "Laboral", "Contacto")
private val personalName = Regex("\\p{L}[\\p{L}\\p{M} .'’\\-]*")

@Composable
internal fun WorkerEditor(
    current: WorkerRecord?,
    state: LaborState,
    model: LaborViewModel,
    onClose: () -> Unit,
    save: (WorkerRecord) -> Unit
) {
    val initial = current?.form ?: WorkerDraft()
    var draft by remember(current?.form?.dni) { mutableStateOf(initial) }
    var tab by remember { mutableIntStateOf(0) }
    var showErrors by remember { mutableStateOf(false) }
    var confirmSave by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var areas by remember { mutableStateOf<List<CatalogOption>>(emptyList()) }
    var jobs by remember { mutableStateOf<List<CatalogOption>>(emptyList()) }
    var prefixes by remember { mutableStateOf<List<PhonePrefix>>(emptyList()) }
    var catalog by remember { mutableStateOf<String?>(null) }
    var chooseDistrict by remember { mutableStateOf(false) }
    var choosePrefix by remember { mutableStateOf(false) }
    var exceedsPhoneLimit by remember { mutableStateOf(false) }
    val picture = current?.let { workerPhoto(it, model) }
    val focus = LocalFocusManager.current

    LaunchedEffect(Unit) {
        model.withAccount({ areas(it) }) { areas = it }
        model.withAccount({ phonePrefixes(it) }) { prefixes = it }
    }
    LaunchedEffect(draft.areaId) {
        jobs = emptyList()
        draft.areaId?.let { id ->
            model.withAccount({ jobs(it, id) }) { if (draft.areaId == id) jobs = it }
        }
    }

    val dniError = "Ingresa los ocho dígitos del DNI.".takeUnless { draft.dni.length == 8 }
    val firstError = nameError(draft.firstNames, current?.form?.firstNames)
    val lastError = nameError(draft.lastNames, current?.form?.lastNames)
        ?: "El nombre completo admite hasta 120 caracteres.".takeIf {
            draft.firstNames.trim().length + draft.lastNames.trim().length + 1 > 120
        }
    val prefix = remember(prefixes, draft.prefix) {
        prefixes.firstOrNull { it.code == draft.prefix } ?: PhonePrefix.fallback(draft.prefix)
    }
    val phoneError = if (exceedsPhoneLimit) "Máximo ${prefix.maxDigits} dígitos."
        else phoneError(draft, current?.form, prefix)
    val emailError = "Ingresa un correo válido.".takeIf {
        draft.email.isNotBlank() && !Patterns.EMAIL_ADDRESS.matcher(draft.email.trim()).matches()
    }
    val personalValid = dniError == null && firstError == null && lastError == null
    val close = {
        if (!state.busy) {
            if (draft != initial) discard = true else onClose()
        }
    }
    fun persist() {
        val form = draft
        model.withAccount({ saveWorker(it, form, current == null) }) { save(it) }
    }

    LaborDialog(
        if (current == null) "Nueva persona" else "Editar datos", close,
        busy = state.busy, message = if (confirmSave) null else state.message, scrollKey = tab,
        actions = {
            SecondaryAction(if (tab == 0) "Cancelar" else "Atrás", {
                if (tab == 0) close() else tab--
            }, enabled = !state.busy)
            PrimaryAction(if (tab == workerTabs.lastIndex) "Guardar" else "Siguiente", {
                showErrors = true
                when {
                    tab == 0 && !personalValid -> Unit
                    tab < workerTabs.lastIndex -> tab++
                    !personalValid -> tab = 0
                    phoneError != null || emailError != null -> Unit
                    current == null -> confirmSave = true
                    else -> persist()
                }
            }, enabled = !state.busy)
        }
    ) {
        current?.let { WorkerIdentity(it, picture) }
        LaborTabs(workerTabs, tab) { index ->
            focus.clearFocus()
            tab = index
        }
        when (tab) {
            0 -> {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LaborField("DNI", draft.dni, { value ->
                        draft = draft.copy(dni = value.filter { it in '0'..'9' }.take(8))
                    }, Modifier.weight(1f), enabled = current == null && !state.busy,
                        keyboard = KeyboardType.Number, error = dniError.takeIf { showErrors },
                        trailing = Symbol.Lock.takeIf { current != null })
                    if (current == null) {
                        SecondaryAction("Buscar", {
                            val dni = draft.dni
                            model.withAccount({ lookup(it, dni) }) { (first, last) ->
                                if (draft.dni == dni) draft = draft.copy(firstNames = first, lastNames = last)
                            }
                        }, enabled = !state.busy && dniError == null, icon = Symbol.Search)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LaborField("Nombres", draft.firstNames,
                        { draft = draft.copy(firstNames = it.take(70)) }, Modifier.weight(1f),
                        error = firstError.takeIf { showErrors || draft.firstNames.isNotBlank() })
                    LaborField("Apellidos", draft.lastNames,
                        { draft = draft.copy(lastNames = it.take(70)) }, Modifier.weight(1f),
                        error = lastError.takeIf { showErrors || draft.lastNames.isNotBlank() })
                }
            }
            1 -> {
                CatalogPicker("Área", areas, draft.areaId, {
                    if (it != draft.areaId) draft = draft.copy(areaId = it, jobId = null)
                }, enabled = !state.busy, add = { catalog = "Área" })
                CatalogPicker("Cargo", jobs, draft.jobId, { draft = draft.copy(jobId = it) },
                    enabled = !state.busy && draft.areaId != null, add = { catalog = "Cargo" })
            }
            2 -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LaborSelect("Código", draft.prefix, { choosePrefix = true },
                        Modifier.width(if (prefix.regions.size > 1) 133.dp else 112.dp),
                        enabled = !state.busy && prefixes.isNotEmpty(), leadingContent = { PhoneFlags(prefix) })
                    LaborField("Teléfono", draft.phone, { value ->
                        val digits = value.filter { it in '0'..'9' }
                        val accepted = digits.length <= prefix.maxDigits || digits.length < draft.phone.length
                        exceedsPhoneLimit = !accepted
                        if (accepted) draft = draft.copy(phone = digits)
                    }, Modifier.weight(1f), enabled = !state.busy, keyboard = KeyboardType.Phone,
                        error = phoneError.takeIf { exceedsPhoneLimit || showErrors || draft.phone.isNotBlank() })
                }
                LaborField("Correo electrónico", draft.email, { draft = draft.copy(email = it.trimStart().take(254)) },
                    keyboard = KeyboardType.Email, error = emailError.takeIf { showErrors || draft.email.isNotBlank() })
                LaborSelect("Distrito", draft.district.ifBlank { null }, { chooseDistrict = true }, enabled = !state.busy)
                LaborField("Dirección", draft.address, { draft = draft.copy(address = it.take(200)) })
            }
        }
    }

    if (confirmSave) {
        val dismiss = { if (!state.busy) confirmSave = false }
        LaborDialog("Guardar nueva persona", dismiss, busy = state.busy, message = state.message, actions = {
            SecondaryAction("Cancelar", dismiss, enabled = !state.busy)
            PrimaryAction("Guardar", ::persist, enabled = !state.busy)
        }) {
            Text("¿Confirmas el registro de esta persona?", color = MutedBlue)
            Text("${draft.firstNames.trim()} ${draft.lastNames.trim()}", fontWeight = FontWeight.Bold)
            DetailValue("DNI", draft.dni)
        }
    }
    if (discard) {
        LaborDialog("Descartar cambios", { discard = false }, actions = {
            SecondaryAction("Continuar", { discard = false })
            PrimaryAction("Descartar", onClose)
        }) { Text("Los datos de esta ficha aún no se han guardado.", color = MutedBlue) }
    }
    if (choosePrefix) {
        PhonePrefixPicker(prefixes, draft.prefix, { choosePrefix = false }) {
            draft = draft.copy(prefix = it)
            exceedsPhoneLimit = false
            choosePrefix = false
        }
    }
    if (chooseDistrict) {
        DistrictPicker(state, model, { chooseDistrict = false }) { district ->
            draft = draft.copy(district = district?.name.orEmpty(), districtId = district?.id)
            chooseDistrict = false
        }
    }
    catalog?.let { label ->
        var name by remember(label) { mutableStateOf("") }
        val dismiss = { catalog = null }
        LaborDialog("Añadir ${label.lowercase()}", dismiss, busy = state.busy, message = state.message, actions = {
            SecondaryAction("Cancelar", dismiss, enabled = !state.busy)
            PrimaryAction("Guardar", {
                val isArea = label == "Área"
                model.withAccount({ addCatalog(it, name.trim(), if (isArea) null else draft.areaId) }) { value ->
                    if (isArea) {
                        areas = (areas + value).sortedBy { it.name }
                        draft = draft.copy(areaId = value.id, jobId = null)
                    } else {
                        jobs = (jobs + value).sortedBy { it.name }
                        draft = draft.copy(jobId = value.id)
                    }
                    catalog = null
                }
            }, enabled = name.isNotBlank() && !state.busy)
        }) { LaborField("Nombre", name, { name = it.take(100) }) }
    }
}

private fun nameError(value: String, previous: String?): String? {
    val name = value.trim()
    if (name.isBlank()) return "Completa este campo."
    if (value == previous) return null
    return "Usa letras, espacios, guiones o apóstrofos.".takeUnless { personalName.matches(name) }
}

private fun phoneError(draft: WorkerDraft, previous: WorkerDraft?, prefix: PhonePrefix): String? {
    if (draft.phone.isBlank() || (draft.phone == previous?.phone && draft.prefix == previous.prefix)) return null
    if (prefix.accepts(draft.phone)) return null
    return prefix.help ?: if (prefix.lengths.size in 1..3) {
        "Escribe ${prefix.lengths.joinToString(" o ")} dígitos."
    } else "Revisa la longitud del número."
}

@Composable
internal fun CatalogPicker(
    label: String,
    options: List<CatalogOption>,
    value: Long?,
    select: (Long?) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    emptyLabel: String = "Seleccionar",
    stacked: Boolean = false,
    add: (() -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        LaborSelect(label, options.firstOrNull { it.id == value }?.name, { expanded = true },
            enabled = enabled, hint = emptyLabel, stacked = stacked)
        DropdownMenu(expanded, { expanded = false }, modifier = Modifier.heightIn(max = 330.dp),
            shape = RoundedCornerShape(8.dp), containerColor = Color.White, tonalElevation = 0.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            for ((id, name) in listOf(null to emptyLabel) + options.map { it.id to it.name }) {
                val active = id == value
                val color = if (active) MaterialTheme.colorScheme.secondary else DeepBlue
                DropdownMenuItem(
                    text = { Text(name, color = color, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal) },
                    modifier = Modifier.background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.White),
                    trailingIcon = if (active) ({ AppIcon(Symbol.Check, Modifier.size(17.dp), color) }) else null,
                    onClick = { expanded = false; select(id) }
                )
            }
            add?.let { callback ->
                DropdownMenuItem(text = { Text("Añadir ${label.lowercase()}", color = MaterialTheme.colorScheme.secondary) }, leadingIcon = {
                    AppIcon(Symbol.Plus, color = MaterialTheme.colorScheme.primary)
                }, onClick = { expanded = false; callback() })
            }
        }
    }
}

@Composable
private fun PhonePrefixPicker(
    options: List<PhonePrefix>, selected: String, close: () -> Unit, choose: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    LaborDialog("Código de país", close, actions = { SecondaryAction("Cancelar", close) }) {
        LaborField("Buscar país o código", query, { query = it.take(80) },
            hint = "País o prefijo", leading = Symbol.Search)
        val filtered = options.filter { it.code.contains(query.trim()) || it.country.contains(query.trim(), true) }
        if (filtered.isEmpty()) Text("No hay códigos para esa búsqueda.", color = MutedBlue)
        filtered.forEach { prefix ->
            SelectionRow(prefix.country, prefix.code, prefix.code == selected, prefix) { choose(prefix.code) }
        }
    }
}

@Composable
private fun DistrictPicker(
    state: LaborState, model: LaborViewModel, close: () -> Unit, choose: (DistrictOption?) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<List<DistrictOption>?>(null) }
    val term = query.trim()
    LaunchedEffect(term) {
        result = null
        if (term.length < 2) return@LaunchedEffect
        delay(250)
        model.withAccount({ districts(it, term) }) { if (query.trim() == term) result = it }
    }
    LaborDialog("Seleccionar distrito", close, actions = {
        SecondaryAction("Cancelar", close)
    }, message = state.message) {
        LaborField("Buscar distrito", query, { query = it.take(120) }, hint = "Distrito o provincia", leading = Symbol.Search)
        TextButton(onClick = { choose(null) }) { Text("Sin distrito") }
        when {
            term.length < 2 -> Text("Escribe dos letras o más para buscar.", color = MutedBlue)
            result == null && state.message == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            result?.isEmpty() == true -> Text("No se encontraron distritos.", color = MutedBlue)
        }
        result.orEmpty().forEach { district ->
            val place = listOf(district.province, district.region).distinct().joinToString(", ")
            SelectionRow(district.name, place) { choose(district) }
        }
    }
}

@Composable
private fun SelectionRow(
    name: String, detail: String, selected: Boolean = false, prefix: PhonePrefix? = null, choose: () -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth().clickable(onClick = choose).padding(vertical = 8.dp, horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            prefix?.let { PhoneFlags(it) }
            Column(Modifier.weight(1f)) {
                Text(name, color = DeepBlue, fontWeight = FontWeight.SemiBold)
                Text(detail, color = MutedBlue, style = MaterialTheme.typography.bodySmall)
            }
            if (selected) AppIcon(Symbol.Check, color = MaterialTheme.colorScheme.primary)
            else AppIcon(Symbol.Right, Modifier.size(15.dp), MutedBlue)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun PhoneFlags(prefix: PhonePrefix) {
    val flags = remember(prefix.regions) {
        buildString {
            for (region in prefix.regions) {
                if (region.length == 2 && region.all { it in 'A'..'Z' }) {
                    region.forEach { appendCodePoint(0x1F1E6 + (it - 'A')) }
                }
            }
        }
    }
    if (flags.isNotEmpty()) Text(flags, fontSize = 15.sp)
}
