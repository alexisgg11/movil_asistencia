package com.example.asistenciaqr.model.labor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class AttendanceModels {
    private AttendanceModels() {}

    public enum MarkType { ENTRADA, SALIDA }

    public enum Source { CELULAR, CARNE }

    public record Location(double latitud, double longitud, double precision) {}

    public record CardCheck(String dni, UUID carne, String operador, LocalDate fecha, MarkType tipo, Instant venceEn) {}

    public record Mark(long id, String dni, String nombre, LocalDate fecha, MarkType tipo, Instant registradaEn,
                       int minutosTarde, Source origen, String ipPuesto, String ipTrabajador,
                       String cargo, String area) {}

    public record Pending(String confirmacion, String dni, String nombre, String cargo,
                          String area, UUID foto, MarkType tipo) {}

    public record Scan(Mark marca, Pending confirmar) {}

    public record History(String dni, String trabajador, String area, String cargo, LocalDate fecha, String estado,
                          Mark entrada, Mark salida) {}

    public record Summary(List<History> registros, long aTiempo, long tardanzas, long inasistencias,
                          long programados) {}
}
