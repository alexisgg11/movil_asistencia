package com.example.movil_final.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal val laborZone = ZoneId.of("America/Lima")
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(laborZone)
internal fun Instant.punchTime(): String = clockFormat.format(this)
