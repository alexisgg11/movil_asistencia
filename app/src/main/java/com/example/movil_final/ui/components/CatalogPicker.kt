package com.example.movil_final.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.movil_final.domain.*
import com.example.movil_final.domain.model.CatalogOption
import com.example.movil_final.domain.model.PhonePrefix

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
internal fun SelectionRow(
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
