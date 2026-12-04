package com.example.movil_final.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.sp
import com.example.movil_final.domain.*
import com.example.movil_final.domain.model.PhonePrefix

@Composable
internal fun PhoneFlags(prefix: PhonePrefix) {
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
