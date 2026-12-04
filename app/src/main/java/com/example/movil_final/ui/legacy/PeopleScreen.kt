package com.example.movil_final.ui.legacy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.movil_final.domain.model.Person
import com.example.movil_final.ui.components.AppIcon
import com.example.movil_final.ui.components.ContentCard
import com.example.movil_final.ui.components.DeepBlue
import com.example.movil_final.ui.components.DniField
import com.example.movil_final.ui.components.EmptyCard
import com.example.movil_final.ui.components.MutedBlue
import com.example.movil_final.ui.components.PasswordField
import com.example.movil_final.ui.components.PrimaryAction
import com.example.movil_final.ui.components.SectionHeading
import com.example.movil_final.ui.components.SuccessGreen
import com.example.movil_final.ui.components.Symbol

@Composable
fun PeopleScreen(state: AppState, model: AppViewModel) {
    var search by rememberSaveable { mutableStateOf("") }
    var creating by rememberSaveable { mutableStateOf(false) }
    var confirmPerson by remember { mutableStateOf<Person?>(null) }
    val people = state.people
    val query = search.trim()
    val filtered = people.orEmpty().filter { it.name.contains(query, ignoreCase = true) || it.dni.contains(query) }
    val enabled = !state.busy
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionHeading("Personas", model::refresh, enabled) }
        item {
            PrimaryAction("Nueva persona", { creating = true }, Modifier.fillMaxWidth(), enabled, Symbol.Plus)
        }
        if (!people.isNullOrEmpty()) {
            item {
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text("Buscar por nombre o DNI") }, leadingIcon = { AppIcon(Symbol.Search) })
            }
        }
        when {
            people == null -> item { if (enabled) EmptyCard("Pulsa Actualizar para consultar las cuentas.") }
            people.isEmpty() -> item { EmptyCard("Crea las cuentas de las personas que marcarán asistencia.") }
            filtered.isEmpty() -> item { EmptyCard("No hay personas que coincidan con la búsqueda.") }
            else -> items(filtered, key = { it.dni }) { person ->
                PersonRow(person, enabled, onToggle = { confirmPerson = person })
            }
        }
    }

    if (creating) {
        NewPersonDialog(enabled, state.message, dismiss = { creating = false }) { dni, name, password ->
            model.createPerson(dni, name, password) {
                search = ""
                creating = false
            }
        }
    }
    confirmPerson?.let { person ->
        val action = if (person.active) "Desactivar" else "Reactivar"
        AlertDialog(onDismissRequest = { if (enabled) confirmPerson = null }, title = { Text("$action cuenta") },
            text = {
                Text(if (person.active) "Se cerrarán las sesiones de ${person.name}."
                    else "${person.name} podrá volver a iniciar sesión.")
            }, confirmButton = {
                TextButton({ model.setActive(person) { confirmPerson = null } }, enabled = enabled) { Text(action) }
            }, dismissButton = { TextButton({ confirmPerson = null }, enabled = enabled) { Text("Cancelar") } })
    }
}

@Composable
private fun PersonRow(person: Person, enabled: Boolean, onToggle: () -> Unit) {
    ContentCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(person.name, style = MaterialTheme.typography.titleMedium, color = DeepBlue)
                Text("DNI ${person.dni}", color = MutedBlue, style = MaterialTheme.typography.bodySmall)
                Text(if (person.active) "Activa" else "Inactiva", color = if (person.active) SuccessGreen else MutedBlue,
                    style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onToggle, enabled = enabled) { Text(if (person.active) "Desactivar" else "Reactivar") }
        }
    }
}

@Composable
private fun NewPersonDialog(enabled: Boolean, message: String?, dismiss: () -> Unit, create: (String, String, String) -> Unit) {
    var dni by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { if (enabled) dismiss() }, title = { Text("Nueva persona") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DniField(dni, { dni = it }, enabled)
            OutlinedTextField(name, { name = it.take(120) }, Modifier.fillMaxWidth(), enabled = enabled,
                singleLine = true, label = { Text("Nombre completo") })
            PasswordField(password, { password = it }, enabled, creating = true)
            if (message != null) Text(message, color = MaterialTheme.colorScheme.error)
        }
    }, confirmButton = {
        TextButton({ create(dni, name.trim(), password) },
            enabled = enabled && dni.length == 8 && name.isNotBlank() && password.isNotBlank() && password.length >= 12) {
            Text("Crear cuenta")
        }
    }, dismissButton = { TextButton(dismiss, enabled = enabled) { Text("Cancelar") } })
}
