package com.example.asistenciaqr.model.labor;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class ScheduleModels {
    private ScheduleModels() {}

    public record Policy(long id, String sede, String zona, double latitud, double longitud,
                         int radio, LocalTime inicio, LocalTime fin, int anticipacion, int tolerancia) {}

    public record Day(int dia, LocalTime entrada, LocalTime salida, LocalTime pausaInicio, LocalTime pausaFin) {}

    public record Schedule(long id, LocalDate vigenteDesde, List<Day> dias) {}

    public record Shift(long horarioId, LocalDate fecha, LocalTime entrada, LocalTime salida) {}
}
