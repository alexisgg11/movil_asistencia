package com.example.movil_final.domain.model

import java.time.Instant
import java.time.LocalDate

data class PunchLocation(val latitude: Double, val longitude: Double, val precision: Float)

enum class PunchType { ENTRADA, SALIDA }

data class CardVerification(
    val token: String,
    val name: String,
    val job: String?,
    val area: String?,
    val type: PunchType
)

data class LaborMark(
    val name: String,
    val timestamp: Instant,
    val date: LocalDate,
    val type: PunchType,
    val lateMinutes: Int,
    val source: String,
    val stationIp: String?,
    val workerIp: String?,
    val job: String?,
    val area: String?
)

data class ScanResult(val mark: LaborMark?, val pending: CardVerification?)

data class LaborRow(
    val dni: String, val name: String, val area: String?, val job: String?, val date: LocalDate,
    val status: String, val entry: LaborMark?, val exit: LaborMark?
)

data class LaborSummary(
    val rows: List<LaborRow>, val onTime: Int, val late: Int, val absent: Int, val scheduled: Int
)

data class RangeFilter(
    val start: LocalDate,
    val end: LocalDate = start,
    val own: Boolean = false,
    val dni: String? = null,
    val area: Long? = null,
    val job: Long? = null
)
