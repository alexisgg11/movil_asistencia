package com.example.asistenciaqr.dto.labor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

import static com.example.asistenciaqr.dto.RequestPatterns.DNI;
import static com.example.asistenciaqr.service.LaborAccess.*;

public final class SessionRequests {
    private SessionRequests() {}

    public record LoginInput(@NotBlank @Pattern(regexp=DNI) String dni, @NotBlank @Size(max=128) String clave,
                             @Size(max=43) String vinculoAnterior) {}
}
