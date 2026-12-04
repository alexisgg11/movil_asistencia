package com.example.movil_final.domain.repository

import com.example.movil_final.domain.model.CatalogOption
import com.example.movil_final.domain.model.DeliveryStatus
import com.example.movil_final.domain.model.DistrictOption
import com.example.movil_final.domain.model.LaborMark
import com.example.movil_final.domain.model.LaborSession
import com.example.movil_final.domain.model.LaborSummary
import com.example.movil_final.domain.model.PersonalQr
import com.example.movil_final.domain.model.PhonePrefix
import com.example.movil_final.domain.model.PunchLocation
import com.example.movil_final.domain.model.RangeFilter
import com.example.movil_final.domain.model.ScanResult
import com.example.movil_final.domain.model.StationPolicy
import com.example.movil_final.domain.model.WorkSchedule
import com.example.movil_final.domain.model.WorkerDraft
import com.example.movil_final.domain.model.WorkerPage
import com.example.movil_final.domain.model.WorkerRecord
import java.time.LocalDate
import java.util.UUID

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
