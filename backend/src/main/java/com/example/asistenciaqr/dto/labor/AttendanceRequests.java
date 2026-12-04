package com.example.asistenciaqr.dto.labor;

import com.example.asistenciaqr.model.labor.AttendanceModels.Location;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

import static com.example.asistenciaqr.service.LaborAccess.*;

public final class AttendanceRequests {
    private AttendanceRequests() {}

    public record ScanInput(@NotBlank @Size(max=120) String codigo, @NotNull UUID solicitud, @NotNull Location ubicacion) {}

    public record ConfirmInput(@NotBlank @Size(max=43) String confirmacion, @NotNull UUID solicitud, @NotNull Location ubicacion) {}
}
