package com.example.movil_final.ui.legacy

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.movil_final.domain.model.Dashboard
import com.example.movil_final.domain.model.Entry
import com.example.movil_final.domain.model.Jornada
import com.example.movil_final.domain.model.JornadaSummary
import com.example.movil_final.domain.model.Person
import com.example.movil_final.domain.model.Receipt
import com.example.movil_final.domain.model.Role
import com.example.movil_final.domain.model.Session
import com.example.movil_final.domain.repository.AttendanceFailure
import com.example.movil_final.domain.repository.AttendanceRepository
import com.example.movil_final.ui.qr.DisplayQr
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Section(val title: String) {
    JORNADA("Asistencia"), PANEL("Panel"), PEOPLE("Personas"), PERSONAL_QR("Mi QR"), HISTORY("Historial")
}

data class PendingReport(val jornadaId: Long, val bytes: ByteArray, val launched: Boolean = false) {
    val filename get() = "asistencia-jornada-$jornadaId.xlsx"
}

data class AppState(
    val session: Session? = null,
    val section: Section = Section.PERSONAL_QR,
    val busy: Boolean = false,
    val dashboard: Dashboard? = null,
    val active: JornadaSummary? = null,
    val activeLoaded: Boolean = false,
    val personalQr: DisplayQr? = null,
    val qrError: String? = null,
    val people: List<Person>? = null,
    val history: List<Entry>? = null,
    val receipt: Receipt? = null,
    val report: PendingReport? = null,
    val message: String? = null
)

class AppViewModel(private val repository: AttendanceRepository) : ViewModel() {
    private val stateFlow = MutableStateFlow(AppState())
    val state = stateFlow.asStateFlow()

    fun logIn(dni: String, password: String) = work {
        val session = repository.login(dni, password)
        val section = if (session.role == Role.ADMINISTRADOR) Section.JORNADA else Section.PERSONAL_QR
        stateFlow.value = AppState(session = session, section = section, busy = true)
        loadSection(session, section)
    }

    fun logOut() = authenticated { session ->
        try {
            repository.logout(session)
        } finally {
            stateFlow.value = AppState()
        }
    }

    fun select(section: Section) = authenticated { session ->
        stateFlow.update { it.copy(section = section) }
        loadSection(session, section)
    }

    fun refresh() = authenticated { session -> loadSection(session, stateFlow.value.section) }

    fun selectDate(date: LocalDate) = authenticated { session ->
        val dashboard = repository.dashboard(session, date)
        stateFlow.update { it.copy(dashboard = dashboard) }
    }

    fun openJornada(name: String, minutes: Int, onComplete: () -> Unit) = authenticated { session ->
        val summary = repository.openJornada(session, name, minutes)
        stateFlow.update { it.copy(active = summary, activeLoaded = true) }
        onComplete()
    }

    fun closeJornada(jornadaId: Long, onComplete: () -> Unit) = authenticated { session ->
        repository.closeJornada(session, jornadaId)
        stateFlow.update {
            it.copy(active = null, receipt = null, message = "Jornada cerrada. El Excel está disponible en Panel.")
        }
        onComplete()
    }

    fun mark(jornadaId: Long, code: String) = authenticated { session ->
        val receipt = repository.mark(session, jornadaId, code)
        stateFlow.update { state ->
            val active = state.active
            if (active != null && active.jornada.id == jornadaId && !receipt.alreadyMarked) {
                state.copy(active = active.copy(marked = active.marked + 1), receipt = receipt)
            } else {
                state.copy(receipt = receipt)
            }
        }
    }

    fun dismissReceipt() = stateFlow.update { it.copy(receipt = null) }

    suspend fun maintainPersonalQr() {
        val session = stateFlow.value.session?.takeIf { it.role == Role.PERSONA } ?: return
        while (showingPersonalQr(session)) {
            val refreshIn = (stateFlow.value.personalQr?.deadline ?: 0) - SystemClock.elapsedRealtime() - 3000
            if (refreshIn > 0) delay(refreshIn)
            if (!showingPersonalQr(session)) return

            try {
                val requestedAt = SystemClock.elapsedRealtime()
                val code = repository.issuePersonalQr(session)
                if (!showingPersonalQr(session)) return
                val deadline = requestedAt + code.lifetimeMillis
                stateFlow.update { it.copy(personalQr = DisplayQr(code.content, deadline), qrError = null) }
                delay(1000)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                if (!showingPersonalQr(session)) return
                val failure = ex as? AttendanceFailure
                if (failure?.status == 401) {
                    showFailure(ex)
                    return
                }
                stateFlow.update { it.copy(qrError = failure?.message ?: "No se pudo renovar el QR.") }
                delay(2000)
            }
        }
    }

    fun createPerson(dni: String, name: String, password: String, onComplete: () -> Unit) = authenticated { session ->
        val person = repository.createPerson(session, dni, name, password)
        setPerson(person)
        onComplete()
    }

    fun setActive(person: Person, onComplete: () -> Unit) = authenticated { session ->
        setPerson(repository.setPersonActive(session, person.dni, !person.active))
        onComplete()
    }

    fun prepareReport(jornadaId: Long) = authenticated { session ->
        val bytes = repository.report(session, jornadaId)
        stateFlow.update { it.copy(report = PendingReport(jornadaId, bytes)) }
    }

    fun reportLaunched() = stateFlow.update { it.copy(report = it.report?.copy(launched = true)) }

    fun discardReport() = stateFlow.update { it.copy(report = null) }

    fun saveReport(write: suspend (ByteArray) -> Unit) {
        val report = stateFlow.value.report ?: return
        discardReport()
        work {
            write(report.bytes)
            stateFlow.update { it.copy(message = "Reporte guardado.") }
        }
    }

    fun clearMessage(message: String) = stateFlow.update { if (it.message == message) it.copy(message = null) else it }

    private suspend fun loadSection(session: Session, section: Section) {
        when (section) {
            Section.PANEL -> {
                val result = repository.dashboard(session, stateFlow.value.dashboard?.date)
                stateFlow.update { it.copy(dashboard = result) }
            }
            Section.JORNADA -> {
                val result = repository.activeJornada(session)
                stateFlow.update { it.copy(active = result, activeLoaded = true) }
            }
            Section.PEOPLE -> {
                val result = repository.people(session)
                stateFlow.update { it.copy(people = result) }
            }
            Section.HISTORY -> {
                val result = repository.history(session)
                stateFlow.update { it.copy(history = result) }
            }
            Section.PERSONAL_QR -> Unit
        }
    }

    private fun showingPersonalQr(session: Session): Boolean {
        val current = stateFlow.value
        return current.session == session && current.section == Section.PERSONAL_QR
    }

    private fun setPerson(person: Person) = stateFlow.update { state ->
        val people = state.people.orEmpty().filterNot { it.dni == person.dni } + person
        state.copy(people = people.sortedWith(compareByDescending<Person> { it.active }.thenBy { it.name }.thenBy { it.dni }))
    }

    private fun authenticated(action: suspend (Session) -> Unit) {
        val session = stateFlow.value.session ?: return
        work { action(session) }
    }

    private fun work(action: suspend () -> Unit) {
        if (stateFlow.value.busy) return
        stateFlow.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            try {
                action()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                showFailure(ex)
            } finally {
                stateFlow.update { it.copy(busy = false) }
            }
        }
    }

    private fun showFailure(ex: Exception) {
        val failure = ex as? AttendanceFailure
        val message = failure?.message ?: "No se pudo completar la operación. Inténtalo de nuevo."
        stateFlow.update {
            when {
                it.session != null && failure?.status == 401 -> AppState(message = message)
                failure?.code == "JORNADA_CERRADA" -> it.copy(active = null, activeLoaded = false, message = message)
                else -> it.copy(message = message)
            }
        }
    }
}
