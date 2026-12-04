package com.example.movil_final.ui.people

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.movil_final.domain.*
import com.example.movil_final.domain.model.WorkerPage
import com.example.movil_final.domain.model.WorkerRecord
import com.example.movil_final.ui.components.AppIcon
import com.example.movil_final.ui.components.DeepBlue
import com.example.movil_final.ui.components.EmptyCard
import com.example.movil_final.ui.components.LaborAvatar
import com.example.movil_final.ui.components.LaborField
import com.example.movil_final.ui.components.MutedBlue
import com.example.movil_final.ui.components.PrimaryAction
import com.example.movil_final.ui.components.SuccessGreen
import com.example.movil_final.ui.components.Symbol
import com.example.movil_final.ui.components.workerPhoto
import com.example.movil_final.ui.export.SaveDocument
import com.example.movil_final.ui.navigation.LaborState
import com.example.movil_final.ui.navigation.LaborViewModel
import com.example.movil_final.ui.settings.StationSettings
import kotlinx.coroutines.delay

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
