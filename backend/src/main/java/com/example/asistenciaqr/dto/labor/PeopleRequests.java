package com.example.asistenciaqr.dto.labor;

import com.example.asistenciaqr.model.labor.PeopleModels.Draft;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

import static com.example.asistenciaqr.dto.RequestPatterns.DNI;
import static com.example.asistenciaqr.service.LaborAccess.*;

public final class PeopleRequests {
    private PeopleRequests() {}

    public record Toggle(boolean activo) {}

    public record PhotoApproval(@NotNull UUID foto) {}

    public record Name(@NotBlank @Size(max=100) String nombre) {}

    @JsonIgnoreProperties("codigo")
    public record WorkerInput(
            @NotBlank @Pattern(regexp=DNI) String dni,
            @NotBlank @Size(max=70) String nombres, @NotBlank @Size(max=70) String apellidos,
            @Email @Size(max=254) String correo, Long areaId, Long cargoId,
            @Pattern(regexp="[+][0-9]{1,5}") String prefijo, @Pattern(regexp="[0-9]{5,16}") String telefono,
            @Size(max=120) String distrito, @Size(max=200) String direccion,
            @Pattern(regexp="[0-9]{6}") String distritoId) {
        public Draft draft() {
            return new Draft(dni, nombres.strip(), apellidos.strip(), blank(correo), areaId, cargoId,
                    prefijo, telefono, blank(distrito), blank(direccion), distritoId);
        }
        private static String blank(String value) { return value == null || value.isBlank() ? null : value.strip(); }
    }
}
