package com.example.movil_final.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.movil_final.domain.*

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
internal fun DetailValue(label: String, value: String) {
    if (value.isBlank()) return
    Column {
        Text(label, color = MutedBlue, style = MaterialTheme.typography.bodySmall)
        Text(value, fontWeight = FontWeight.SemiBold, color = DeepBlue, style = MaterialTheme.typography.bodyMedium)
    }
}
