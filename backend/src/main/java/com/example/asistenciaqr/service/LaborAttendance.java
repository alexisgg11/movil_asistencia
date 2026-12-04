package com.example.asistenciaqr.service;

import com.example.asistenciaqr.error.RuleViolation;
import com.example.asistenciaqr.model.labor.AttendanceModels.CardCheck;
import com.example.asistenciaqr.model.labor.AttendanceModels.History;
import com.example.asistenciaqr.model.labor.AttendanceModels.Location;
import com.example.asistenciaqr.model.labor.AttendanceModels.Mark;
import com.example.asistenciaqr.model.labor.AttendanceModels.MarkType;
import com.example.asistenciaqr.model.labor.AttendanceModels.Pending;
import com.example.asistenciaqr.model.labor.AttendanceModels.Scan;
import com.example.asistenciaqr.model.labor.AttendanceModels.Source;
import com.example.asistenciaqr.model.labor.AttendanceModels.Summary;
import com.example.asistenciaqr.model.labor.CredentialModels.Card;
import com.example.asistenciaqr.model.labor.CredentialModels.MobileCode;
import com.example.asistenciaqr.model.labor.PeopleModels.Worker;
import com.example.asistenciaqr.model.labor.ScheduleModels.Day;
import com.example.asistenciaqr.model.labor.ScheduleModels.Policy;
import com.example.asistenciaqr.model.labor.ScheduleModels.Schedule;
import com.example.asistenciaqr.model.labor.ScheduleModels.Shift;
import com.example.asistenciaqr.repository.jdbc.JdbcCredentials;
import com.example.asistenciaqr.repository.jdbc.JdbcLaborLedger;
import com.example.asistenciaqr.repository.jdbc.JdbcWorkers;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.example.asistenciaqr.error.RuleViolation.Kind.*;
import static com.example.asistenciaqr.model.labor.AttendanceModels.MarkType.ENTRADA;
import static com.example.asistenciaqr.model.labor.AttendanceModels.MarkType.SALIDA;

@Service
public class LaborAttendance {
    private final JdbcLaborLedger ledger;
    private final JdbcCredentials codes;
    private final JdbcWorkers workers;
    private final LaborPeople people;
    private final Clock clock;

    public LaborAttendance(JdbcLaborLedger ledger, JdbcCredentials codes, JdbcWorkers workers,
                           LaborPeople people, Clock clock) {
        this.ledger = ledger;
        this.codes = codes;
        this.workers = workers;
        this.people = people;
        this.clock = clock;
    }

    public Policy policy() {
        return ledger.policy().orElse(null);
    }

    public Policy savePolicy(Policy policy) {
        if (!coordinates(policy.latitud(), policy.longitud())) throw invalid("Revisa la ubicación de la sede.");
        try {
            ZoneId.of(policy.zona());
        } catch (java.time.DateTimeException ex) {
            throw invalid("Selecciona una zona horaria válida.");
        }
        return ledger.savePolicy(policy, clock.instant());
    }

    public Schedule schedule(String dni, LocalDate date) {
        people.worker(dni);
        return ledger.schedule(dni, date).orElse(null);
    }

    @Transactional
    public Schedule saveSchedule(String dni, LocalDate date, List<Day> days) {
        if (days.size() > 7) throw invalid("El horario contiene más de siete días.");
        var seen = new HashSet<Integer>();
        Policy policy = ledger.policy().orElse(null);
        for (Day day : days) {
            if (day.dia() < 1 || day.dia() > 7 || !seen.add(day.dia()) || day.entrada().equals(day.salida())) {
                throw invalid("Revisa los días y las horas de entrada y salida.");
            }
            if (policy != null && (window(policy, date.atTime(day.entrada())).isEmpty()
                    || window(policy, date.atTime(day.salida())).isEmpty())) {
                throw invalid("Las horas del turno deben estar dentro de la franja de la sede.");
            }
            if ((day.pausaInicio() == null) != (day.pausaFin() == null)) throw invalid("Completa ambas horas de pausa.");
            if (day.pausaInicio() != null) {
                long shift = offset(day.entrada(), day.salida());
                long start = offset(day.entrada(), day.pausaInicio());
                long end = offset(day.entrada(), day.pausaFin());
                if (start <= 0 || end <= start || end >= shift) throw invalid("La pausa debe quedar dentro del turno.");
            }
        }
        workers.lock(dni);
        people.worker(dni);
        return ledger.saveSchedule(dni, date, days);
    }

    @Transactional
    public Scan scan(String operator, String code, UUID request, Location location, String ip) {
        var previous = ledger.byRequest(operator, request);
        if (previous.isPresent()) return new Scan(previous.get(), null);
        Instant now = clock.instant();
        Policy policy = verifyLocation(location, now);
        if (code.startsWith(LaborAccess.CELULAR)) {
            String hash = digest(code.substring(LaborAccess.CELULAR.length()));
            MobileCode first = codes.mobileCode(hash, now).orElseThrow(LaborAttendance::invalidCode);
            workers.lock(first.dni());
            now = clock.instant();
            MobileCode current = codes.mobileCode(hash, now).orElseThrow(LaborAttendance::invalidCode);
            Worker worker = active(current.dni());
            Target target = target(worker.dni(), now, policy);
            Optional<Mark> existing = ledger.mark(worker.dni(), target.shift().fecha(), target.type());
            if (existing.isPresent()) return new Scan(existing.get(), null);
            if (current.usadoEn() != null || !codes.consumeMobileCode(hash, now)) throw invalidCode();
            return new Scan(record(worker, target, policy, now, Source.CELULAR, null, operator, request,
                    location, ip, current.ip()), null);
        }
        if (code.startsWith(LaborAccess.CARNE)) {
            String hash = digest(code.substring(LaborAccess.CARNE.length()));
            Card first = codes.readCard(hash).orElseThrow(LaborAttendance::invalidCode);
            workers.lock(first.dni());
            Card card = codes.readCard(hash).orElseThrow(LaborAttendance::invalidCode);
            Worker worker = active(card.dni());
            Target target = target(worker.dni(), now, policy);
            Optional<Mark> existing = ledger.mark(worker.dni(), target.shift().fecha(), target.type());
            if (existing.isPresent()) return new Scan(existing.get(), null);
            String token = OpaqueTokens.create();
            ledger.pending(OpaqueTokens.digest(token), operator, card.id(), target.shift().fecha(), target.type(),
                    now.plusSeconds(90));
            return new Scan(null, new Pending(token, worker.dni(), worker.nombre(), worker.cargo(),
                    worker.area(), card.foto(), target.type()));
        }
        throw invalidCode();
    }

    public byte[] verificationPhoto(String operator, String token) {
        var check = check(operator, digest(token), clock.instant());
        var card = codes.inspectCard(check.carne()).orElseThrow(LaborAttendance::invalidCode);
        return people.photo(check.dni(), card.foto());
    }

    @Transactional
    public Mark confirm(String operator, String token, UUID request, Location location, String ip) {
        var previous = ledger.byRequest(operator, request);
        if (previous.isPresent()) return previous.get();
        String hash = digest(token);
        CardCheck first = check(operator, hash, clock.instant());
        workers.lock(first.dni());
        previous = ledger.byRequest(operator, request);
        if (previous.isPresent()) return previous.get();
        Instant now = clock.instant();
        CardCheck valid = check(operator, hash, now);
        Policy policy = verifyLocation(location, now);
        Worker worker = active(valid.dni());
        Target target = target(worker.dni(), now, policy);
        if (!valid.fecha().equals(target.shift().fecha()) || valid.tipo() != target.type()) {
            throw new RuleViolation(CONFLICT, "MARCA_CAMBIO", "Volvió a cambiar la ventana. Escanea el carné otra vez.");
        }
        Mark result = ledger.mark(worker.dni(), valid.fecha(), valid.tipo()).orElseGet(() ->
                record(worker, target, policy, now, Source.CARNE, valid.carne(), operator, request, location, ip, null));
        ledger.consumePending(hash);
        return result;
    }

    public Summary history(String dni, LocalDate start, LocalDate end, Long area, Long cargo) {
        long span = ChronoUnit.DAYS.between(start, end);
        if (span < 0 || span > 365) throw invalid("Selecciona un período válido de hasta 366 días.");
        Policy policy = ledger.policy().orElse(null);
        Instant now = clock.instant();
        List<History> history = new ArrayList<>();
        long onTime = 0, late = 0, absent = 0;
        for (var day : ledger.history(dni, start, end, area, cargo)) {
            String status = "POR_MARCAR";
            if (day.entrada() != null) {
                if (day.entrada().minutosTarde() > 0) {
                    status = "TARDANZA";
                    late++;
                } else {
                    status = "ASISTENCIA";
                    onTime++;
                }
            } else if (policy != null && day.shift() != null && close(policy, day.shift()).isPresent()
                    && !close(policy, day.shift()).get().atZone(ZoneId.of(policy.zona())).toInstant().isAfter(now)) {
                status = "INASISTENCIA";
                absent++;
            }
            history.add(new History(day.dni(), day.nombre(), day.area(), day.cargo(), day.fecha(), status,
                    day.entrada(), day.salida()));
        }
        return new Summary(history, onTime, late, absent, history.size());
    }

    private Worker active(String dni) {
        Worker worker = people.worker(dni);
        if (!worker.activa()) throw invalidCode();
        return worker;
    }

    private Mark record(Worker worker, Target target, Policy policy, Instant now, Source source, UUID card,
                        String operator, UUID request, Location location, String ip, String phoneIp) {
        Shift shift = target.shift();
        int late = 0;
        if (target.type() == ENTRADA) {
            Duration offset = Duration.between(start(shift).atZone(ZoneId.of(policy.zona())).toInstant(), now);
            if (offset.compareTo(Duration.ofMinutes(policy.tolerancia())) > 0) {
                late = (int) Math.max(1, (offset.toSeconds() + 59) / 60);
            }
        } else if (ledger.mark(worker.dni(), shift.fecha(), ENTRADA).isEmpty()) {
            throw new RuleViolation(CONFLICT, "SIN_ENTRADA", "La salida requiere una entrada registrada.");
        }
        return ledger.record(worker.dni(), shift.fecha(), target.type(), now, late, source, card, operator,
                request, policy.id(), shift.horarioId(), ip, phoneIp, location);
    }

    private Target target(String worker, Instant now, Policy policy) {
        LocalDateTime local = LocalDateTime.ofInstant(now, ZoneId.of(policy.zona()));
        LocalDate date = local.toLocalDate();
        for (LocalDate candidate : List.of(date.plusDays(1), date, date.minusDays(1))) {
            var match = ledger.shift(worker, candidate);
            if (match.isEmpty()) continue;
            Shift shift = match.get();
            var close = close(policy, shift);
            if (close.isPresent() && !local.isBefore(start(shift).minusMinutes(policy.anticipacion()))
                    && local.isBefore(close.get())) {
                MarkType type = !local.isBefore(end(shift).minusMinutes(policy.anticipacion())) ? SALIDA : ENTRADA;
                if (type == SALIDA && ledger.mark(worker, candidate, ENTRADA).isEmpty()) {
                    throw new RuleViolation(CONFLICT, "SIN_ENTRADA", "La salida requiere una entrada registrada.");
                }
                return new Target(shift, type);
            }
        }
        throw new RuleViolation(CONFLICT, "FUERA_DEL_HORARIO", "La marcación está fuera del horario del trabajador.");
    }

    private Policy verifyLocation(Location place, Instant now) {
        Policy policy = ledger.policy().orElseThrow(() ->
                new RuleViolation(CONFLICT, "SEDE_NO_CONFIGURADA", "Configura la sede antes de registrar asistencias."));
        if (window(policy, LocalDateTime.ofInstant(now, ZoneId.of(policy.zona()))).isEmpty()) {
            throw new RuleViolation(CONFLICT, "PUESTO_CERRADO", "El puesto está fuera de su franja de marcación.");
        }
        if (place == null || !coordinates(place.latitud(), place.longitud())
                || !Double.isFinite(place.precision()) || place.precision() < 0) {
            throw invalid("Obtén la ubicación del puesto para continuar.");
        }
        double latitude = Math.toRadians(place.latitud() - policy.latitud());
        double longitude = Math.toRadians(place.longitud() - policy.longitud());
        double a = Math.pow(Math.sin(latitude / 2), 2) + Math.cos(Math.toRadians(place.latitud()))
                * Math.cos(Math.toRadians(policy.latitud())) * Math.pow(Math.sin(longitude / 2), 2);
        double meters = 12_742_000 * Math.asin(Math.sqrt(Math.min(1, a)));
        if (meters + place.precision() > policy.radio()) {
            throw new RuleViolation(CONFLICT, "UBICACION_FUERA_DE_SEDE", "La ubicación del puesto está fuera del radio o falta precisión.");
        }
        return policy;
    }

    private CardCheck check(String operator, String hash, Instant now) {
        return ledger.pending(hash, operator, now).orElseThrow(() ->
                new RuleViolation(CONFLICT, "CONFIRMACION_VENCIDA", "Vuelve a escanear el carné para confirmar."));
    }

    private static LocalDateTime start(Shift shift) {
        return shift.fecha().atTime(shift.entrada());
    }

    private static LocalDateTime end(Shift shift) {
        return shift.fecha().plusDays(shift.salida().isBefore(shift.entrada()) ? 1 : 0).atTime(shift.salida());
    }

    private static Optional<LocalDateTime> close(Policy policy, Shift shift) {
        return window(policy, start(shift)).flatMap(first -> window(policy, end(shift)).map(Window::end));
    }

    private static Optional<Window> window(Policy policy, LocalDateTime at) {
        LocalDate date = at.toLocalDate();
        LocalDateTime start = date.atTime(policy.inicio());
        if (at.isBefore(start)) start = start.minusDays(1);
        LocalDateTime end = start.toLocalDate().plusDays(policy.fin().isAfter(policy.inicio()) ? 0 : 1)
                .atTime(policy.fin());
        return at.isBefore(end) ? Optional.of(new Window(end)) : Optional.empty();
    }

    private static long offset(LocalTime start, LocalTime at) {
        return Math.floorMod(ChronoUnit.SECONDS.between(start, at), 86400);
    }

    private static boolean coordinates(double lat, double lng) {
        return Double.isFinite(lat) && lat >= -90 && lat <= 90 && Double.isFinite(lng) && lng >= -180 && lng <= 180;
    }

    private static String digest(String token) {
        if (!OpaqueTokens.isValid(token)) throw invalidCode();
        return OpaqueTokens.digest(token);
    }

    private static RuleViolation invalidCode() {
        return new RuleViolation(INVALID, "QR_INVALIDO", "El QR no está vigente. Usa un QR actualizado o un carné activo.");
    }

    private static RuleViolation invalid(String message) {
        return new RuleViolation(INVALID, "DATOS_INVALIDOS", message);
    }

    private record Target(Shift shift, MarkType type) {}
    private record Window(LocalDateTime end) {}
}
