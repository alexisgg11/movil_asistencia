package com.example.movil_final.domain.model

data class LaborSession(
    val dni: String,
    val name: String,
    val token: String,
    val permissions: Set<String>,
    val qrToken: String?
) {
    val canScan get() = "MARCACION" in permissions
    val canManage get() = "PERSONAS" in permissions
    val canReport get() = "REPORTES" in permissions
    val personal get() = "MIS_ASISTENCIAS" in permissions
}

data class RememberedQr(val dni: String, val token: String)
