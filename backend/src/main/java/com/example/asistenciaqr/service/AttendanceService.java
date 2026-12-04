package com.example.asistenciaqr.service;

import com.example.asistenciaqr.document.AttendanceReport;
import com.example.asistenciaqr.error.RuleViolation;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Dashboard;
import com.example.asistenciaqr.model.legacy.AttendanceModels.DayStats;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Entry;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Jornada;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Mark;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Participant;
import com.example.asistenciaqr.model.legacy.AttendanceModels.PersonalQr;
import com.example.asistenciaqr.model.legacy.AttendanceModels.PersonalQrGrant;
import com.example.asistenciaqr.model.legacy.AttendanceModels.ReportRow;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Summary;
import com.example.asistenciaqr.repository.AttendanceStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static com.example.asistenciaqr.error.RuleViolation.Kind.CONFLICT;
import static com.example.asistenciaqr.error.RuleViolation.Kind.FORBIDDEN;
import static com.example.asistenciaqr.error.RuleViolation.Kind.INVALID;
import static com.example.asistenciaqr.error.RuleViolation.Kind.NOT_FOUND;
import static com.example.asistenciaqr.error.RuleViolation.Kind.UNAUTHENTICATED;
import static com.example.asistenciaqr.model.legacy.AttendanceModels.ZONE;

@Service
public class AttendanceService {
    private static final String QR_PREFIX = "asistencia-qr:persona:v2:";
    private static final Duration QR_DURATION = Duration.ofSeconds(30);

    private final AttendanceStore store;
    private final AttendanceReport report;
    private final Clock clock;

    public AttendanceService(AttendanceStore store, AttendanceReport report, Clock clock) {
        this.store = store;
        this.report = report;
        this.clock = clock;
    }

    @Transactional
    public Summary open(String name, int minutes) {
        String title = name.strip();
        if (title.isEmpty() || title.length() > 100 || minutes < 1 || minutes > 720) {
            throw new RuleViolation(INVALID, "JORNADA_INVALIDA", "Indica un nombre y una duración de 1 a 720 minutos.");
        }
        closeIfExpired();
        Instant now = clock.instant();
        Jornada jornada = store.createJornada(title, now.atZone(ZONE).toLocalDate(), now,
                        now.plus(Duration.ofMinutes(minutes)))
                .orElseThrow(() -> new RuleViolation(CONFLICT, "JORNADA_ACTIVA", "Ya hay una jornada abierta."));
        int expected = store.snapshotRoster(jornada.id());
        if (expected == 0) {
            throw new RuleViolation(CONFLICT, "SIN_PERSONAS", "Registra una persona activa para abrir la jornada.");
        }
        return new Summary(jornada, expected, 0);
    }

    public Optional<Summary> active() {
        return store.activeJornada(clock.instant());
    }

    public PersonalQr issuePersonalQr(String sessionHash) {
        Instant now = clock.instant();
        String token = OpaqueTokens.create();
        Instant expiresAt = store.savePersonalQr(OpaqueTokens.digest(token), sessionHash, now, now.plus(QR_DURATION))
                .orElseThrow(() -> new RuleViolation(UNAUTHENTICATED, "SESION_INVALIDA", "Vuelve a iniciar sesión."));
        long lifetime = Math.max(0, Duration.between(clock.instant(), expiresAt).toMillis());
        return new PersonalQr(QR_PREFIX + token, expiresAt, lifetime);
    }

    @Transactional
    public Mark mark(long jornadaId, String code) {
        if (!code.startsWith(QR_PREFIX) || !OpaqueTokens.isValid(code.substring(QR_PREFIX.length()))) {
            throw new RuleViolation(INVALID, "QR_INVALIDO", "Escanea el código vigente de la pantalla Mi QR.");
        }
        String tokenHash = OpaqueTokens.digest(code.substring(QR_PREFIX.length()));
        Jornada jornada = store.lockJornadaForMark(jornadaId).orElseThrow(AttendanceService::missingJornada);
        Instant now = clock.instant();
        requireOpen(jornada, now);
        PersonalQrGrant grant = store.findPersonalQr(tokenHash).orElseThrow(AttendanceService::expiredQr);
        requireValidQr(grant, jornadaId, now);
        Participant person = store.lockEligiblePerson(jornadaId, grant.dni()).orElseThrow(() ->
                new RuleViolation(FORBIDDEN, "SIN_CONVOCATORIA", "Escanea el QR de una persona activa convocada para esta jornada."));
        // The account is already locked before locking a QR that can be deleted by session revocation.
        PersonalQrGrant locked = store.lockPersonalQr(tokenHash).orElseThrow(AttendanceService::expiredQr);
        now = clock.instant();
        requireOpen(jornada, now);
        requireValidQr(locked, jornadaId, now);
        boolean inserted = store.insertMark(jornadaId, person.dni(), now);
        if (locked.usedJornadaId() == null) {
            store.usePersonalQr(tokenHash, jornadaId);
        }
        Instant registeredAt = store.markedAt(jornadaId, person.dni());
        return new Mark(new Entry(jornadaId, jornada.nombre(), jornada.fecha(), registeredAt), person, !inserted);
    }

    public List<Entry> personalHistory(String dni) {
        return store.personalHistory(dni);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Dashboard dashboard(LocalDate requestedDate) {
        LocalDate date = requestedDate == null ? clock.instant().atZone(ZONE).toLocalDate() : requestedDate;
        if (date.getYear() < 1 || date.getYear() > 9999) {
            throw new RuleViolation(INVALID, "FECHA_INVALIDA", "Indica una fecha válida.");
        }
        LocalDate start = date.minusDays(6);
        Map<LocalDate, DayStats> totals = store.dailyStats(start, date).stream()
                .collect(Collectors.toMap(DayStats::fecha, Function.identity()));
        List<DayStats> week = start.datesUntil(date.plusDays(1))
                .map(day -> totals.getOrDefault(day, new DayStats(day, 0, 0))).toList();
        return new Dashboard(date, store.countActivePeople(), store.summaries(date), week);
    }

    @Transactional
    public void close(long jornadaId) {
        Jornada jornada = store.lockJornadaForClose(jornadaId).orElseThrow(AttendanceService::missingJornada);
        if (jornada.cerradaEn() == null) {
            Instant closedAt = earlier(clock.instant(), jornada.terminaEn());
            List<ReportRow> rows = store.reportRows(jornadaId);
            store.closeJornada(jornadaId, closedAt, report.create(jornada, closedAt, rows));
        }
    }

    @Transactional
    public void closeIfExpired() {
        store.expiredJornadaId(clock.instant()).ifPresent(this::close);
    }

    public void cleanExpiredQr() {
        store.deleteExpiredQr(clock.instant());
    }

    public byte[] report(long jornadaId) {
        return store.findReport(jornadaId).orElseThrow(() ->
                new RuleViolation(NOT_FOUND, "REPORTE_NO_DISPONIBLE", "El reporte estará disponible al cerrar la jornada."));
    }

    private static void requireOpen(Jornada jornada, Instant now) {
        if (!jornada.isOpen(now)) {
            throw new RuleViolation(CONFLICT, "JORNADA_CERRADA", "La jornada ya terminó.");
        }
    }

    private static void requireValidQr(PersonalQrGrant grant, long jornadaId, Instant now) {
        if (!grant.expiresAt().isAfter(now)) {
            throw expiredQr();
        }
        if (grant.usedJornadaId() != null && grant.usedJornadaId() != jornadaId) {
            throw new RuleViolation(CONFLICT, "QR_YA_USADO", "Este QR se usó en otra jornada. Escanea el código actualizado.");
        }
    }

    private static RuleViolation expiredQr() {
        return new RuleViolation(CONFLICT, "QR_VENCIDO", "El QR perdió vigencia. Escanea el código actualizado.");
    }

    private static RuleViolation missingJornada() {
        return new RuleViolation(NOT_FOUND, "JORNADA_NO_ENCONTRADA", "No se encontró la jornada.");
    }

    private static Instant earlier(Instant first, Instant second) {
        return first.isBefore(second) ? first : second;
    }
}
