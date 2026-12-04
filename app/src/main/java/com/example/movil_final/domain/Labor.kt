package com.example.movil_final.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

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

interface RememberedQrStore {
    fun restore(): RememberedQr?
    fun remember(value: RememberedQr?)
}

data class WorkerDraft(
    val dni: String = "",
    val firstNames: String = "",
    val lastNames: String = "",
    val email: String = "",
    val areaId: Long? = null,
    val jobId: Long? = null,
    val prefix: String = "+51",
    val phone: String = "",
    val district: String = "",
    val address: String = "",
    val districtId: String? = null
)

data class WorkerRecord(
    val form: WorkerDraft,
    val name: String,
    val area: String?,
    val job: String?,
    val active: Boolean,
    val activated: Boolean,
    val photo: String?,
    val officialPhoto: String?,
    val card: Boolean
)

data class WorkerPage(val rows: List<WorkerRecord>, val total: Long, val page: Int, val size: Int)
data class CatalogOption(val id: Long, val name: String)
data class PhonePrefix(
    val code: String,
    val country: String,
    val regions: List<String>,
    val lengths: List<Int>,
    val nationalPattern: String?,
    val help: String?
) {
    val maxDigits: Int get() = minOf(lengths.maxOrNull() ?: 14, 16 - code.length)

    fun accepts(number: String): Boolean =
        number.length in lengths && number.length <= maxDigits && number.all { it in '0'..'9' } &&
            (nationalPattern == null || number.matches(Regex(nationalPattern)))

    companion object {
        fun fallback(code: String, country: String = ""): PhonePrefix =
            if (code == "+51") PhonePrefix(code, country, listOf("PE"), listOf(8, 9),
                "9[0-9]{8}|[1-8][0-9]{7}", "Usa 9 dígitos para un móvil o 8 para un fijo.")
            else PhonePrefix(code, country, emptyList(), (5..14).toList(), null, null)
    }
}
data class DistrictOption(val id: String, val name: String, val province: String, val region: String)
data class DeliveryStatus(val status: String, val expires: Instant, val previewUrl: String?, val message: String?)
data class PunchLocation(val latitude: Double, val longitude: Double, val precision: Float)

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

interface LaborRepository {
    suspend fun login(dni: String, pin: String, previous: String?): LaborSession
    suspend fun logout(session: LaborSession)
    suspend fun personalQr(token: String): PersonalQr
    suspend fun scan(session: LaborSession, value: String, id: UUID, location: PunchLocation): ScanResult
    suspend fun verificationPhoto(session: LaborSession, confirmation: String): ByteArray
    suspend fun confirm(session: LaborSession, token: String, id: UUID, location: PunchLocation): LaborMark

    suspend fun workers(session: LaborSession, query: String, page: Int): WorkerPage
    suspend fun saveWorker(session: LaborSession, worker: WorkerDraft, creating: Boolean): WorkerRecord
    suspend fun active(session: LaborSession, worker: WorkerRecord, enabled: Boolean): WorkerRecord
    suspend fun profile(session: LaborSession): WorkerRecord
    suspend fun profileSite(session: LaborSession): String?
    suspend fun lookup(session: LaborSession, dni: String): Pair<String, String>
    suspend fun areas(session: LaborSession): List<CatalogOption>
    suspend fun phonePrefixes(session: LaborSession): List<PhonePrefix>
    suspend fun districts(session: LaborSession, search: String): List<DistrictOption>
    suspend fun jobs(session: LaborSession, area: Long): List<CatalogOption>
    suspend fun addCatalog(session: LaborSession, name: String, area: Long?): CatalogOption
    suspend fun photo(session: LaborSession, dni: String, id: String): ByteArray
    suspend fun uploadPhoto(session: LaborSession, dni: String?, bytes: ByteArray): WorkerRecord
    suspend fun approvePhoto(session: LaborSession, dni: String, photo: String): WorkerRecord
    suspend fun invite(session: LaborSession, worker: WorkerRecord, reset: Boolean): DeliveryStatus
    suspend fun retryMail(session: LaborSession, worker: WorkerRecord): DeliveryStatus
    suspend fun card(session: LaborSession, worker: WorkerRecord, replace: Boolean): WorkerRecord
    suspend fun revokeCard(session: LaborSession, worker: WorkerRecord): WorkerRecord
    suspend fun cardPdf(session: LaborSession, dni: String): ByteArray

    suspend fun policy(session: LaborSession): StationPolicy?
    suspend fun savePolicy(session: LaborSession, policy: StationPolicy): StationPolicy
    suspend fun schedule(session: LaborSession, dni: String, date: LocalDate): WorkSchedule?
    suspend fun saveSchedule(session: LaborSession, dni: String, schedule: WorkSchedule): WorkSchedule
    suspend fun schedulePdf(session: LaborSession, dni: String, date: LocalDate): ByteArray
    suspend fun history(session: LaborSession, filter: RangeFilter): LaborSummary
    suspend fun export(session: LaborSession, filter: RangeFilter, pdf: Boolean): ByteArray
}
