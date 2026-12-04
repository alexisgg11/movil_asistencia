package com.example.movil_final.ui.navigation

import android.os.SystemClock
import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.movil_final.domain.*
import com.example.movil_final.domain.model.CardVerification
import com.example.movil_final.domain.model.LaborMark
import com.example.movil_final.domain.model.LaborSession
import com.example.movil_final.domain.model.PunchLocation
import com.example.movil_final.domain.model.RememberedQr
import com.example.movil_final.domain.repository.AttendanceFailure
import com.example.movil_final.domain.repository.LaborRepository
import com.example.movil_final.domain.repository.RememberedQrStore
import com.example.movil_final.ui.qr.DisplayQr
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class LaborTab(val label: String) {
    SCANNER("Asistencia"), HISTORY("Historial"), PANEL("Panel"), PEOPLE("Personas"),
    QR("Mi QR"), PROFILE("Mi perfil")
}

data class LaborState(
    val session: LaborSession? = null,
    val remembered: RememberedQr? = null,
    val tab: LaborTab = LaborTab.QR,
    val busy: Boolean = false,
    val message: String? = null,
    val pinAttempt: Int = 0,
    val qr: DisplayQr? = null,
    val qrError: String? = null,
    val pending: CardVerification? = null,
    val photo: ByteArray? = null,
    val confirmedPerson: CardVerification? = null,
    val mark: LaborMark? = null,
    val historyDates: Pair<LocalDate, LocalDate>? = null
)

class LaborViewModel(private val repository: LaborRepository, private val storage: RememberedQrStore) : ViewModel() {
    private val mutable = MutableStateFlow(LaborState(remembered = storage.restore()))
    val state = mutable.asStateFlow()
    private val tasks = Mutex()
    private val workerPhotos = object : LruCache<String, ByteArray>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    fun login(dni: String, pin: String) {
        if (mutable.value.busy) return
        execute {
            try {
                val previous = mutable.value.remembered?.takeIf { it.dni == dni }?.token
                val session = repository.login(dni, pin, previous)
                val remembered = session.qrToken?.let { RememberedQr(session.dni, it) }
                runCatching { storage.remember(remembered) }
                workerPhotos.evictAll()
                mutable.update { it.copy(session = session, remembered = remembered, qr = null, qrError = null,
                    tab = if (session.canScan) LaborTab.SCANNER else LaborTab.QR) }
            } finally {
                mutable.update { it.copy(pinAttempt = it.pinAttempt + 1) }
            }
        }
    }

    fun logout() {
        val session = mutable.value.session ?: return
        execute {
            repository.logout(session)
            storage.remember(null)
            workerPhotos.evictAll()
            mutable.value = LaborState()
        }
    }

    fun select(tab: LaborTab) {
        mutable.update { it.copy(tab = tab, message = null, mark = null, pending = null, photo = null, confirmedPerson = null) }
    }

    fun showHistory(first: LocalDate, last: LocalDate) {
        mutable.update {
            it.copy(tab = LaborTab.HISTORY, message = null, historyDates = first to last)
        }
    }

    fun clearMessage(message: String) {
        mutable.update { if (it.message == message) it.copy(message = null) else it }
    }

    fun notify(message: String) {
        mutable.update { it.copy(message = message) }
    }

    fun dismissMark() = mutable.update { it.copy(mark = null, pending = null, photo = null, confirmedPerson = null) }

    suspend fun workerPhoto(dni: String, id: String): ByteArray? {
        val session = mutable.value.session ?: return null
        val key = "$dni/$id"
        workerPhotos.get(key)?.let { return it }
        return try {
            val photo = repository.photo(session, dni, id)
            if (mutable.value.session != session) return null
            workerPhotos.put(key, photo)
            photo
        } catch (ex: CancellationException) {
            throw ex
        } catch (_: Exception) {
            null
        }
    }

    fun scan(code: String, location: suspend () -> PunchLocation) {
        if (mutable.value.busy || mutable.value.mark != null || mutable.value.pending != null) return
        withAccount({ session -> scan(session, code, UUID.randomUUID(), location()) }) { result ->
            mutable.update { it.copy(mark = result.mark, pending = result.pending, photo = null, confirmedPerson = null) }
            result.pending?.let { pending ->
                withAccount({ session -> verificationPhoto(session, pending.token) }) { photo ->
                    mutable.update { if (it.pending == pending) it.copy(photo = photo) else it }
                }
            }
        }
    }

    fun confirm(location: suspend () -> PunchLocation) {
        val pending = mutable.value.pending ?: return
        if (mutable.value.photo == null || mutable.value.busy) return
        withAccount({ session -> confirm(session, pending.token, UUID.randomUUID(), location()) }) { mark ->
            mutable.update { it.copy(mark = mark, pending = null, confirmedPerson = pending) }
        }
    }

    suspend fun keepQr(token: String) {
        while (mutable.value.remembered?.token == token || mutable.value.session?.qrToken == token) {
            val requested = SystemClock.elapsedRealtime()
            try {
                val value = repository.personalQr(token)
                if (mutable.value.remembered?.token != token && mutable.value.session?.qrToken != token) return
                val deadline = requested + value.lifetimeMillis
                mutable.update { it.copy(qr = DisplayQr(value.content, deadline), qrError = null) }
                delay((deadline - SystemClock.elapsedRealtime() - 1800).coerceAtLeast(1000))
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                val failure = ex as? AttendanceFailure
                if (failure?.status == 401) {
                    storage.remember(null)
                    workerPhotos.evictAll()
                    mutable.update { it.copy(qr = null, remembered = null, session = null, message = failure.message) }
                    return
                }
                mutable.update { it.copy(qrError = failure?.message ?: "No se pudo renovar el QR.") }
                delay(2500)
            }
        }
    }

    fun <T> withAccount(action: suspend LaborRepository.(LaborSession) -> T, done: (T) -> Unit = {}) {
        execute {
            val current = mutable.value.session ?: return@execute
            val value = repository.action(current)
            if (mutable.value.session == current) done(value)
        }
    }

    private fun execute(task: suspend () -> Unit) {
        viewModelScope.launch {
            tasks.withLock {
                mutable.update { it.copy(busy = true, message = null) }
                try {
                    task()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    val error = ex as? AttendanceFailure
                    if (error?.status == 401 && mutable.value.session != null) {
                        workerPhotos.evictAll()
                        mutable.update { it.copy(session = null, message = error.message) }
                    } else {
                        mutable.update { it.copy(message = error?.message ?: "No se pudo completar la operación.") }
                    }
                } finally {
                    mutable.update { it.copy(busy = false) }
                }
            }
        }
    }
}
