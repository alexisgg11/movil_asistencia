package com.example.movil_final.domain.model

import java.time.Instant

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
