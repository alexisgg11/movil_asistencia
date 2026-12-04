package com.example.movil_final.domain.repository

import com.example.movil_final.domain.model.Dashboard
import com.example.movil_final.domain.model.Entry
import com.example.movil_final.domain.model.JornadaSummary
import com.example.movil_final.domain.model.Person
import com.example.movil_final.domain.model.PersonalQr
import com.example.movil_final.domain.model.Receipt
import com.example.movil_final.domain.model.Session
import java.time.LocalDate

interface AttendanceRepository {
    suspend fun login(dni: String, password: String): Session
    suspend fun logout(session: Session)
    suspend fun dashboard(session: Session, date: LocalDate?): Dashboard
    suspend fun activeJornada(session: Session): JornadaSummary?
    suspend fun openJornada(session: Session, name: String, minutes: Int): JornadaSummary
    suspend fun issuePersonalQr(session: Session): PersonalQr
    suspend fun closeJornada(session: Session, jornadaId: Long)
    suspend fun mark(session: Session, jornadaId: Long, code: String): Receipt
    suspend fun history(session: Session): List<Entry>
    suspend fun people(session: Session): List<Person>
    suspend fun createPerson(session: Session, dni: String, name: String, password: String): Person
    suspend fun setPersonActive(session: Session, dni: String, active: Boolean): Person
    suspend fun report(session: Session, jornadaId: Long): ByteArray
}

class AttendanceFailure(val status: Int, val code: String, message: String) : Exception(message)
