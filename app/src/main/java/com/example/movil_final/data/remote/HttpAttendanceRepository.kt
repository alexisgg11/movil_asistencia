package com.example.movil_final.data.remote

import com.example.movil_final.domain.model.Dashboard
import com.example.movil_final.domain.model.DayStats
import com.example.movil_final.domain.model.Entry
import com.example.movil_final.domain.model.Jornada
import com.example.movil_final.domain.model.JornadaSummary
import com.example.movil_final.domain.model.Person
import com.example.movil_final.domain.model.PersonalQr
import com.example.movil_final.domain.model.Receipt
import com.example.movil_final.domain.model.Role
import com.example.movil_final.domain.model.Session
import com.example.movil_final.domain.repository.AttendanceRepository
import java.time.Instant
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

class HttpAttendanceRepository(endpoint: String?) : AttendanceRepository {
    private val transport = ApiTransport(endpoint)
    override suspend fun login(dni: String, password: String): Session {
        val result = request("/acceso", method = "POST", body = credentials(dni, password)).jsonObject()
        return Session(result.getString("dni"), result.getString("nombre"),
            Role.valueOf(result.getString("rol")), result.getString("token"))
    }

    override suspend fun logout(session: Session) {
        request("/acceso", session, "DELETE")
    }

    override suspend fun dashboard(session: Session, date: LocalDate?): Dashboard {
        val path = if (date == null) "/admin/panel" else "/admin/panel?fecha=$date"
        val result = request(path, session).jsonObject()
        return Dashboard(LocalDate.parse(result.getString("fecha")), result.getInt("personasActivas"),
            result.getJSONArray("jornadas").read(::summary), result.getJSONArray("semana").read { day ->
                DayStats(LocalDate.parse(day.getString("fecha")), day.getInt("esperadas"), day.getInt("registradas"))
            })
    }

    override suspend fun activeJornada(session: Session): JornadaSummary? {
        val result = request("/admin/jornadas/activa", session)
        return result.takeIf { it.isNotEmpty() }?.jsonObject()?.let(::summary)
    }

    override suspend fun openJornada(session: Session, name: String, minutes: Int): JornadaSummary {
        val body = JSONObject().put("nombre", name).put("minutos", minutes)
        return summary(request("/admin/jornadas", session, "POST", body).jsonObject())
    }

    override suspend fun issuePersonalQr(session: Session): PersonalQr {
        val result = request("/asistencias/mi-qr", session, "POST").jsonObject()
        return PersonalQr(result.getString("codigo"), result.getLong("vigenciaMillis"))
    }

    override suspend fun closeJornada(session: Session, jornadaId: Long) {
        request("/admin/jornadas/$jornadaId/cierre", session, "POST")
    }

    override suspend fun mark(session: Session, jornadaId: Long, code: String): Receipt {
        val body = JSONObject().put("codigo", code)
        val result = request("/admin/jornadas/$jornadaId/asistencias", session, "POST", body).jsonObject()
        val person = result.getJSONObject("persona")
        return Receipt(entry(result.getJSONObject("asistencia")), person.getString("dni"),
            person.getString("nombre"), result.getBoolean("yaRegistrada"))
    }

    override suspend fun history(session: Session): List<Entry> =
        request("/asistencias/mias", session).jsonArray().read(::entry)

    override suspend fun people(session: Session): List<Person> =
        request("/admin/personas", session).jsonArray().read(::person)

    override suspend fun createPerson(session: Session, dni: String, name: String, password: String): Person {
        val body = credentials(dni, password).put("nombre", name)
        return person(request("/admin/personas", session, "POST", body).jsonObject())
    }

    override suspend fun setPersonActive(session: Session, dni: String, active: Boolean): Person {
        val body = JSONObject().put("activa", active)
        return person(request("/admin/personas/$dni/estado", session, "PUT", body).jsonObject())
    }

    override suspend fun report(session: Session, jornadaId: Long): ByteArray =
        request("/admin/jornadas/$jornadaId/reporte", session)

    private suspend fun request(
        path: String,
        session: Session? = null,
        method: String = "GET",
        body: JSONObject? = null
    ): ByteArray = transport.request(method, "/api" + path, session?.token, body)

    private fun credentials(dni: String, password: String) = JSONObject().put("dni", dni).put("password", password)

    private fun summary(value: JSONObject): JornadaSummary {
        val data = value.getJSONObject("jornada")
        val closedAt = if (data.isNull("cerradaEn")) null else Instant.parse(data.getString("cerradaEn"))
        val jornada = Jornada(data.getLong("id"), data.getString("nombre"), LocalDate.parse(data.getString("fecha")),
            Instant.parse(data.getString("abiertaEn")), Instant.parse(data.getString("terminaEn")), closedAt)
        return JornadaSummary(jornada, value.getInt("esperadas"), value.getInt("registradas"))
    }

    private fun person(value: JSONObject) =
        Person(value.getString("dni"), value.getString("nombre"), value.getBoolean("activa"))

    private fun entry(value: JSONObject) =
        Entry(value.getLong("jornadaId"), value.getString("jornada"), Instant.parse(value.getString("registradaEn")))

    private fun ByteArray.jsonObject() = JSONObject(toString(Charsets.UTF_8))

    private fun ByteArray.jsonArray() = JSONArray(toString(Charsets.UTF_8))

    private fun <T> JSONArray.read(parse: (JSONObject) -> T) = List(length()) { index -> parse(getJSONObject(index)) }
}
