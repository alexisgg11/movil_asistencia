package com.example.asistenciaqr.dto.labor;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.web.bind.annotation.*;

import static com.example.asistenciaqr.service.LaborAccess.*;

public final class ScheduleRequests {
    private ScheduleRequests() {}

    public record PolicyInput(@NotBlank @Size(max=120) String sede, @NotBlank @Size(max=50) String zona,
                              double latitud, double longitud, @Min(1) @Max(10000) int radio,
                              @NotNull LocalTime inicio, @NotNull LocalTime fin,
                              @Min(0) @Max(240) int anticipacion, @Min(0) @Max(240) int tolerancia) {}

    public record ScheduleInput(@NotNull LocalDate vigenteDesde, @NotNull @Size(max=7) List<@Valid @NotNull DayInput> dias) {}

    public record DayInput(@Min(1) @Max(7) int dia, @NotNull LocalTime entrada, @NotNull LocalTime salida,
                           LocalTime pausaInicio, LocalTime pausaFin) {}
}
