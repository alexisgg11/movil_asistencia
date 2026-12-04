package com.example.movil_final.domain.model

import java.time.LocalDate
import java.time.LocalTime

data class StationPolicy(
    val location: String = "",
    val zone: String = "America/Lima",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radius: Int = 100,
    val opens: LocalTime = LocalTime.of(7, 0),
    val closes: LocalTime = LocalTime.of(20, 0),
    val advance: Int = 30,
    val tolerance: Int = 10
)

data class WorkDay(
    val day: Int,
    val entry: LocalTime,
    val exit: LocalTime,
    val breakStart: LocalTime? = null,
    val breakEnd: LocalTime? = null
)

data class WorkSchedule(val since: LocalDate, val days: List<WorkDay>)
