package com.example.asistenciaqr.model.legacy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

public final class AttendanceModels {
    public static final ZoneId ZONE = ZoneId.of("America/Lima");

    private AttendanceModels() {}

    public record Jornada(long id, String nombre, LocalDate fecha, Instant abiertaEn,
                          Instant terminaEn, Instant cerradaEn) {
        public boolean isOpen(Instant now) {
            return cerradaEn == null && terminaEn.isAfter(now);
        }
    }

    public record Summary(Jornada jornada, int esperadas, int registradas) {}
    public record DayStats(LocalDate fecha, int esperadas, int registradas) {}
    public record Dashboard(LocalDate fecha, int personasActivas, List<Summary> jornadas, List<DayStats> semana) {}
    public record PersonalQr(String codigo, Instant venceEn, long vigenciaMillis) {}
    public record PersonalQrGrant(String dni, Instant expiresAt, Long usedJornadaId) {}
    public record Participant(String dni, String nombre) {}
    public record Entry(long jornadaId, String jornada, LocalDate fecha, Instant registradaEn) {}
    public record Mark(Entry asistencia, Participant persona, boolean yaRegistrada) {}
    public record ReportRow(String dni, String nombre, Instant registradaEn) {}
}
