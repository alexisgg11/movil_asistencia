package com.example.movil_final.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

val LimaZone: ZoneId = ZoneId.of("America/Lima")

enum class Role { ADMINISTRADOR, PERSONA }

data class Session(val dni: String, val name: String, val role: Role, val token: String)

data class Person(val dni: String, val name: String, val active: Boolean)

data class Jornada(
    val id: Long,
    val name: String,
    val date: LocalDate,
    val openedAt: Instant,
    val endsAt: Instant,
    val closedAt: Instant?
)

data class JornadaSummary(val jornada: Jornada, val expected: Int, val marked: Int)

data class DayStats(val date: LocalDate, val expected: Int, val marked: Int)

data class Dashboard(
    val date: LocalDate,
    val activePeople: Int,
    val jornadas: List<JornadaSummary>,
    val week: List<DayStats>
)

data class PersonalQr(val content: String, val lifetimeMillis: Long)

data class Entry(val jornadaId: Long, val jornada: String, val markedAt: Instant)

data class Receipt(val entry: Entry, val dni: String, val name: String, val alreadyMarked: Boolean)
