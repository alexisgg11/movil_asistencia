package com.example.movil_final.data.remote

import android.net.Uri
import com.example.movil_final.domain.*
import com.example.movil_final.domain.model.CardVerification
import com.example.movil_final.domain.model.CatalogOption
import com.example.movil_final.domain.model.DeliveryStatus
import com.example.movil_final.domain.model.DistrictOption
import com.example.movil_final.domain.model.LaborMark
import com.example.movil_final.domain.model.LaborRow
import com.example.movil_final.domain.model.LaborSession
import com.example.movil_final.domain.model.LaborSummary
import com.example.movil_final.domain.model.PersonalQr
import com.example.movil_final.domain.model.PhonePrefix
import com.example.movil_final.domain.model.PunchLocation
import com.example.movil_final.domain.model.PunchType
import com.example.movil_final.domain.model.RangeFilter
import com.example.movil_final.domain.model.ScanResult
import com.example.movil_final.domain.model.StationPolicy
import com.example.movil_final.domain.model.WorkDay
import com.example.movil_final.domain.model.WorkSchedule
import com.example.movil_final.domain.model.WorkerDraft
import com.example.movil_final.domain.model.WorkerPage
import com.example.movil_final.domain.model.WorkerRecord
import com.example.movil_final.domain.repository.LaborRepository
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

class HttpLaborRepository(endpoint: String?) : LaborRepository {
    private val transport = ApiTransport(endpoint)

    override suspend fun login(dni: String, pin: String, previous: String?): LaborSession {
        val value = request("POST", "/sesion", body = json("dni" to dni, "clave" to pin, "vinculoAnterior" to previous)).obj()
        val permissions = value.getJSONArray("permisos")
        return LaborSession(value.getString("dni"), value.getString("nombre"), value.getString("token"),
            List(permissions.length()) { permissions.getString(it) }.toSet(), value.text("vinculoQr"))
    }

    override suspend fun logout(session: LaborSession) {
        transport.request("DELETE", "/api/laboral/sesion", session.token,
            headers = session.qrToken?.let { mapOf("X-Vinculo-QR" to it) }.orEmpty())
    }

    override suspend fun personalQr(token: String): PersonalQr {
        val value = transport.request("POST", "/api/laboral/qr", token).obj()
        return PersonalQr(value.getString("codigo"), value.getLong("vigenciaMillis"))
    }

    override suspend fun scan(session: LaborSession, value: String, id: UUID, location: PunchLocation): ScanResult {
        val result = request("POST", "/lector/escanear", session,
            json("codigo" to value, "solicitud" to id.toString(), "ubicacion" to location.json())).obj()
        return ScanResult(result.optJSONObject("marca")?.mark(), result.optJSONObject("confirmar")?.let {
            CardVerification(it.getString("confirmacion"), it.getString("nombre"), it.text("cargo"),
                it.text("area"), PunchType.valueOf(it.getString("tipo")))
        })
    }

    override suspend fun verificationPhoto(session: LaborSession, confirmation: String): ByteArray =
        request("GET", "/lector/foto/$confirmation", session)

    override suspend fun confirm(session: LaborSession, token: String, id: UUID, location: PunchLocation): LaborMark =
        request("POST", "/lector/confirmar", session,
            json("confirmacion" to token, "solicitud" to id.toString(), "ubicacion" to location.json())).obj().mark()

    override suspend fun workers(session: LaborSession, query: String, page: Int): WorkerPage {
        val value = request("GET", "/personas?buscar=${Uri.encode(query)}&pagina=$page&tamano=5", session).obj()
        return WorkerPage(value.getJSONArray("personas").objects { it.worker() },
            value.getLong("total"), value.getInt("pagina"), value.getInt("tamano"))
    }

    override suspend fun saveWorker(session: LaborSession, worker: WorkerDraft, creating: Boolean): WorkerRecord =
        request(if (creating) "POST" else "PUT", if (creating) "/personas" else "/personas/${worker.dni}",
            session, worker.json()).obj().worker()

    override suspend fun active(session: LaborSession, worker: WorkerRecord, enabled: Boolean): WorkerRecord =
        request("PUT", "/personas/${worker.form.dni}/estado", session, json("activo" to enabled)).obj().worker()

    override suspend fun profile(session: LaborSession): WorkerRecord = request("GET", "/perfil", session).obj().worker()

    override suspend fun profileSite(session: LaborSession): String? =
        request("GET", "/perfil/sede", session).obj().text("nombre")?.takeIf(String::isNotBlank)

    override suspend fun lookup(session: LaborSession, dni: String): Pair<String, String> {
        val result = request("GET", "/dni/$dni", session).obj()
        return result.getString("nombres") to result.getString("apellidos")
    }

    override suspend fun areas(session: LaborSession): List<CatalogOption> =
        request("GET", "/areas", session).array().objects { it.catalog() }

    override suspend fun phonePrefixes(session: LaborSession): List<PhonePrefix> =
        request("GET", "/prefijos", session).array().objects { entry ->
            val fallback = PhonePrefix.fallback(entry.getString("prefijo"), entry.getString("pais"))
            fallback.copy(
                regions = entry.optJSONArray("regiones")?.let { array -> List(array.length(), array::getString) }
                    ?: fallback.regions,
                lengths = entry.optJSONArray("longitudes")?.let { array -> List(array.length(), array::getInt) }
                    ?: fallback.lengths,
                nationalPattern = if (entry.has("patronNacional")) entry.text("patronNacional") else fallback.nationalPattern,
                help = entry.text("ayuda") ?: fallback.help
            )
        }

    override suspend fun districts(session: LaborSession, search: String): List<DistrictOption> =
        request("GET", "/distritos?buscar=${Uri.encode(search)}", session).array().objects {
            DistrictOption(it.getString("id"), it.getString("nombre"), it.getString("provincia"), it.getString("region"))
        }

    override suspend fun jobs(session: LaborSession, area: Long): List<CatalogOption> =
        request("GET", "/areas/$area/cargos", session).array().objects { it.catalog() }

    override suspend fun addCatalog(session: LaborSession, name: String, area: Long?): CatalogOption =
        request("POST", if (area == null) "/areas" else "/areas/$area/cargos", session, json("nombre" to name)).obj().catalog()

    override suspend fun photo(session: LaborSession, dni: String, id: String): ByteArray =
        request("GET", "/personas/$dni/foto/$id", session)

    override suspend fun uploadPhoto(session: LaborSession, dni: String?, bytes: ByteArray): WorkerRecord {
        val boundary = "asistencia-${UUID.randomUUID()}"
        val payload = ByteArrayOutputStream(bytes.size + 250).apply {
            write(("--$boundary\r\nContent-Disposition: form-data; name=\"imagen\"; filename=\"foto\"\r\n" +
                "Content-Type: application/octet-stream\r\n\r\n").toByteArray(Charsets.US_ASCII))
            write(bytes)
            write("\r\n--$boundary--\r\n".toByteArray(Charsets.US_ASCII))
        }.toByteArray()
        return transport.request("POST", if (dni == null) "/api/laboral/perfil/foto" else "/api/laboral/personas/$dni/foto",
            session.token, bytes = payload, media = "multipart/form-data; boundary=$boundary").obj().worker()
    }

    override suspend fun approvePhoto(session: LaborSession, dni: String, photo: String): WorkerRecord =
        request("PUT", "/personas/$dni/foto-oficial", session, json("foto" to photo)).obj().worker()

    override suspend fun invite(session: LaborSession, worker: WorkerRecord, reset: Boolean): DeliveryStatus =
        request("POST", "/personas/${worker.form.dni}/invitacion?restablecer=$reset", session).obj().delivery()

    override suspend fun retryMail(session: LaborSession, worker: WorkerRecord): DeliveryStatus =
        request("POST", "/personas/${worker.form.dni}/envio", session).obj().delivery()

    override suspend fun card(session: LaborSession, worker: WorkerRecord, replace: Boolean): WorkerRecord =
        request("POST", "/personas/${worker.form.dni}/carne?reemplazar=$replace", session).obj().worker()

    override suspend fun revokeCard(session: LaborSession, worker: WorkerRecord): WorkerRecord =
        request("DELETE", "/personas/${worker.form.dni}/carne", session).obj().worker()

    override suspend fun cardPdf(session: LaborSession, dni: String): ByteArray =
        request("GET", "/personas/$dni/carne.pdf", session)

    override suspend fun policy(session: LaborSession): StationPolicy? =
        request("GET", "/configuracion", session).optional()?.policy()

    override suspend fun savePolicy(session: LaborSession, policy: StationPolicy): StationPolicy =
        request("PUT", "/configuracion", session, json("sede" to policy.location, "zona" to policy.zone,
            "latitud" to policy.latitude, "longitud" to policy.longitude, "radio" to policy.radius,
            "inicio" to policy.opens.toString(), "fin" to policy.closes.toString(),
            "anticipacion" to policy.advance, "tolerancia" to policy.tolerance)).obj().policy()

    override suspend fun schedule(session: LaborSession, dni: String, date: LocalDate): WorkSchedule? =
        request("GET", "/personas/$dni/horario?fecha=$date", session).optional()?.schedule()

    override suspend fun saveSchedule(session: LaborSession, dni: String, schedule: WorkSchedule): WorkSchedule =
        request("PUT", "/personas/$dni/horario", session, json("vigenteDesde" to schedule.since.toString(),
            "dias" to JSONArray(schedule.days.map { day ->
                json("dia" to day.day, "entrada" to day.entry.toString(), "salida" to day.exit.toString(),
                    "pausaInicio" to day.breakStart?.toString(), "pausaFin" to day.breakEnd?.toString())
            }))).obj().schedule()

    override suspend fun schedulePdf(session: LaborSession, dni: String, date: LocalDate): ByteArray =
        request("GET", "/personas/$dni/horario.pdf?fecha=$date", session)

    override suspend fun history(session: LaborSession, filter: RangeFilter): LaborSummary {
        val value = request("GET", "/asistencias?${filter.query()}", session).obj()
        return LaborSummary(value.getJSONArray("registros").objects { row ->
            LaborRow(row.getString("dni"), row.getString("trabajador"), row.text("area"), row.text("cargo"),
                LocalDate.parse(row.getString("fecha")), row.getString("estado"),
                row.optJSONObject("entrada")?.mark(), row.optJSONObject("salida")?.mark())
        }, value.getInt("aTiempo"), value.getInt("tardanzas"), value.getInt("inasistencias"), value.getInt("programados"))
    }

    override suspend fun export(session: LaborSession, filter: RangeFilter, pdf: Boolean): ByteArray =
        request("GET", "/asistencias/archivo?${filter.query()}&formato=${if (pdf) "pdf" else "xlsx"}", session)

    private suspend fun request(method: String, path: String, session: LaborSession? = null, body: JSONObject? = null) =
        transport.request(method, "/api/laboral" + path, session?.token, body)

    private fun JSONObject.worker(): WorkerRecord {
        val names = text("nombres") ?: getString("nombre")
        val form = WorkerDraft(getString("dni"), names, text("apellidos").orEmpty(),
            text("correo").orEmpty(), number("areaId"), number("cargoId"), text("prefijo") ?: "+51",
            text("telefono").orEmpty(), text("distrito").orEmpty(), text("direccion").orEmpty(), text("distritoId"))
        return WorkerRecord(form, getString("nombre"), text("area"), text("cargo"), getBoolean("activa"),
            getBoolean("activada"), text("foto"), text("fotoOficial"), getBoolean("carneVigente"))
    }

    private fun WorkerDraft.json() = json("dni" to dni, "nombres" to firstNames, "apellidos" to lastNames,
        "correo" to email.trim().takeIf(String::isNotBlank),
        "areaId" to areaId, "cargoId" to jobId, "prefijo" to prefix.takeIf { phone.isNotBlank() },
        "telefono" to phone.takeIf(String::isNotBlank), "distrito" to district, "direccion" to address,
        "distritoId" to districtId)

    private fun PunchLocation.json() = json("latitud" to latitude, "longitud" to longitude, "precision" to precision)

    private fun JSONObject.mark() = LaborMark(getString("nombre"), Instant.parse(getString("registradaEn")),
        LocalDate.parse(getString("fecha")), PunchType.valueOf(getString("tipo")), getInt("minutosTarde"),
        getString("origen"), text("ipPuesto"), text("ipTrabajador"), text("cargo"), text("area"))

    private fun JSONObject.delivery() =
        DeliveryStatus(getString("estado"), Instant.parse(getString("venceEn")), text("enlaceDePrueba"), text("mensaje"))

    private fun JSONObject.policy() = StationPolicy(getString("sede"), getString("zona"), getDouble("latitud"),
        getDouble("longitud"), getInt("radio"), LocalTime.parse(getString("inicio")), LocalTime.parse(getString("fin")),
        getInt("anticipacion"), getInt("tolerancia"))

    private fun JSONObject.schedule() = WorkSchedule(LocalDate.parse(getString("vigenteDesde")),
        getJSONArray("dias").objects { entry ->
            WorkDay(entry.getInt("dia"), LocalTime.parse(entry.getString("entrada")),
                LocalTime.parse(entry.getString("salida")), entry.text("pausaInicio")?.let(LocalTime::parse),
                entry.text("pausaFin")?.let(LocalTime::parse))
        })

    private fun RangeFilter.query(): String = buildString {
        append("desde=$start&hasta=$end&propias=$own")
        dni?.let { append("&dni=$it") }
        area?.let { append("&area=$it") }
        job?.let { append("&cargo=$it") }
    }

    private fun JSONObject.catalog() = CatalogOption(getLong("id"), getString("nombre"))
    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else getString(key)
    private fun JSONObject.number(key: String): Long? = if (isNull(key)) null else getLong(key)
    private fun ByteArray.obj() = JSONObject(toString(Charsets.UTF_8))
    private fun ByteArray.optional() = toString(Charsets.UTF_8).let { if (it.isBlank() || it == "null") null else JSONObject(it) }
    private fun ByteArray.array() = JSONArray(toString(Charsets.UTF_8))
    private fun <T> JSONArray.objects(read: (JSONObject) -> T): List<T> = List(length()) { read(getJSONObject(it)) }
    private fun json(vararg fields: Pair<String, Any?>) = JSONObject().apply {
        fields.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) }
    }
}
