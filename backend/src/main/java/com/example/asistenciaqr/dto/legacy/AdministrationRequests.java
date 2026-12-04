package com.example.asistenciaqr.dto.legacy;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AdministrationRequests {
    private AdministrationRequests() {}

    public record PersonInput(@NotBlank @Pattern(regexp = "[0-9]{8}") String dni,
                              @NotBlank @Size(max = 120) String nombre,
                              @NotBlank @Size(min = 12, max = 128) String password) {}

    public record Activity(@NotNull Boolean activa) {}

    public record JornadaInput(@NotBlank @Size(max = 100) String nombre, @Min(1) @Max(720) int minutos) {}

    public record Scan(@NotBlank @Size(max = 128) String codigo) {}
}
