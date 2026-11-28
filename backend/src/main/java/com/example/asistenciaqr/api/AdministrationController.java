package com.example.asistenciaqr.api;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.CONTENT_DISPOSITION;

import com.example.asistenciaqr.application.AccessService;
import com.example.asistenciaqr.application.AttendanceService;
import com.example.asistenciaqr.domain.AccessModels.Person;
import com.example.asistenciaqr.domain.AccessModels.Role;
import com.example.asistenciaqr.domain.AttendanceModels.Dashboard;
import com.example.asistenciaqr.domain.AttendanceModels.Mark;
import com.example.asistenciaqr.domain.AttendanceModels.Summary;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdministrationController {
    private static final MediaType EXCEL = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private final AccessService access;
    private final AttendanceService attendance;

    public AdministrationController(AccessService access, AttendanceService attendance) {
        this.access = access;
        this.attendance = attendance;
    }

    @GetMapping("/personas")
    public List<Person> people(@RequestHeader(value = AUTHORIZATION, required = false) String authorization) {
        requireAdministrator(authorization);
        return access.people();
    }

    @PostMapping("/personas")
    @ResponseStatus(HttpStatus.CREATED)
    public Person createPerson(@RequestHeader(value = AUTHORIZATION, required = false) String authorization,
                               @Valid @RequestBody PersonInput input) {
        requireAdministrator(authorization);
        return access.createPerson(input.dni(), input.nombre(), input.password());
    }

    @PutMapping("/personas/{dni}/estado")
    public Person setPersonActive(@RequestHeader(value = AUTHORIZATION, required = false) String authorization,
                                  @PathVariable @Pattern(regexp = "[0-9]{8}") String dni,
                                  @Valid @RequestBody Activity input) {
        requireAdministrator(authorization);
        return access.setActive(dni, input.activa());
    }

    @GetMapping("/panel")
    public Dashboard dashboard(@RequestHeader(value = AUTHORIZATION, required = false) String authorization,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                               LocalDate fecha) {
        requireAdministrator(authorization);
        return attendance.dashboard(fecha);
    }

    @GetMapping("/jornadas/activa")
    public ResponseEntity<Summary> active(@RequestHeader(value = AUTHORIZATION, required = false) String authorization) {
        requireAdministrator(authorization);
        return attendance.active().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/jornadas")
    @ResponseStatus(HttpStatus.CREATED)
    public Summary open(@RequestHeader(value = AUTHORIZATION, required = false) String authorization,
                        @Valid @RequestBody JornadaInput input) {
        requireAdministrator(authorization);
        return attendance.open(input.nombre(), input.minutos());
    }

    @PostMapping("/jornadas/{id}/asistencias")
    public Mark mark(@RequestHeader(value = AUTHORIZATION, required = false) String authorization,
                     @PathVariable long id, @Valid @RequestBody Scan scan) {
        requireAdministrator(authorization);
        return attendance.mark(id, scan.codigo());
    }

    @PostMapping("/jornadas/{id}/cierre")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close(@RequestHeader(value = AUTHORIZATION, required = false) String authorization,
                      @PathVariable long id) {
        requireAdministrator(authorization);
        attendance.close(id);
    }

    @GetMapping("/jornadas/{id}/reporte")
    public ResponseEntity<byte[]> download(@RequestHeader(value = AUTHORIZATION, required = false) String authorization,
                                           @PathVariable long id) {
        requireAdministrator(authorization);
        return ResponseEntity.ok().contentType(EXCEL).cacheControl(CacheControl.noStore())
                .header(CONTENT_DISPOSITION, "attachment; filename=asistencia-jornada-" + id + ".xlsx")
                .body(attendance.report(id));
    }

    private void requireAdministrator(String authorization) {
        access.require(authorization, Role.ADMINISTRADOR);
    }

    public record PersonInput(@NotBlank @Pattern(regexp = "[0-9]{8}") String dni,
                              @NotBlank @Size(max = 120) String nombre,
                              @NotBlank @Size(min = 12, max = 128) String password) {}

    public record Activity(@NotNull Boolean activa) {}

    public record JornadaInput(@NotBlank @Size(max = 100) String nombre, @Min(1) @Max(720) int minutos) {}

    public record Scan(@NotBlank @Size(max = 128) String codigo) {}
}
