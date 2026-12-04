package com.example.movil_final.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
internal fun LaborBrand() {
    Surface(Modifier.size(36.dp), color = DeepBlue, contentColor = Color.White, shape = RoundedCornerShape(9.dp)) {
        Box(contentAlignment = Alignment.Center) { AppIcon(Symbol.Qr, Modifier.size(22.dp)) }
    }
}
