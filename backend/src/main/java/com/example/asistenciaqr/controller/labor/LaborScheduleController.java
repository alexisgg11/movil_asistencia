package com.example.asistenciaqr.controller.labor;

import com.example.asistenciaqr.document.LaborExports;
import com.example.asistenciaqr.dto.labor.ScheduleRequests.PolicyInput;
import com.example.asistenciaqr.dto.labor.ScheduleRequests.ScheduleInput;
import com.example.asistenciaqr.error.RuleViolation;
import com.example.asistenciaqr.model.labor.ScheduleModels.Day;
import com.example.asistenciaqr.model.labor.ScheduleModels.Policy;
import com.example.asistenciaqr.model.labor.ScheduleModels.Schedule;
import com.example.asistenciaqr.service.LaborAccess;
import com.example.asistenciaqr.service.LaborAttendance;
import com.example.asistenciaqr.service.LaborPeople;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static com.example.asistenciaqr.controller.labor.FileResponses.download;
import static com.example.asistenciaqr.dto.RequestPatterns.DNI;
import static com.example.asistenciaqr.service.LaborAccess.PEOPLE;
import static com.example.asistenciaqr.service.LaborAccess.PERSONAL;
import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;

@RestController
@RequestMapping("/api/laboral")
public class LaborScheduleController {
    private final LaborAccess access;
    private final LaborAttendance attendance;
    private final LaborPeople people;
    private final LaborExports exports;

    public LaborScheduleController(LaborAccess access, LaborAttendance attendance, LaborPeople people,
                                   LaborExports exports) {
        this.access = access;
        this.attendance = attendance;
        this.people = people;
        this.exports = exports;
    }

    @GetMapping("/perfil/sede")
    public Map<String, String> profileSite(@RequestHeader(value=AUTHORIZATION, required=false) String authorization) {
        access.require(authorization, PERSONAL);
        Policy policy = attendance.policy();
        return Map.of("nombre", policy == null ? "" : policy.sede());
    }

    @GetMapping("/configuracion")
    public Policy policy(@RequestHeader(value=AUTHORIZATION, required=false) String authorization) {
        access.require(authorization, PEOPLE);
        return attendance.policy();
    }

    @PutMapping("/configuracion")
    public Policy savePolicy(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                             @Valid @RequestBody PolicyInput config) {
        access.require(authorization, PEOPLE);
        return attendance.savePolicy(new Policy(0, config.sede().strip(), config.zona(), config.latitud(), config.longitud(),
                config.radio(), config.inicio(), config.fin(), config.anticipacion(), config.tolerancia()));
    }

    @GetMapping("/personas/{dni}/horario")
    public Schedule schedule(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                             @PathVariable @Pattern(regexp=DNI) String dni,
                             @RequestParam @DateTimeFormat(iso=DATE) LocalDate fecha) {
        access.requireWorkerAccess(authorization, dni);
        return attendance.schedule(dni, fecha);
    }

    @PutMapping("/personas/{dni}/horario")
    public Schedule saveSchedule(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                                 @PathVariable @Pattern(regexp=DNI) String dni, @Valid @RequestBody ScheduleInput input) {
        access.require(authorization, PEOPLE);
        return attendance.saveSchedule(dni, input.vigenteDesde(), input.dias().stream()
                .map(day -> new Day(day.dia(), day.entrada(), day.salida(), day.pausaInicio(), day.pausaFin())).toList());
    }

    @GetMapping("/personas/{dni}/horario.pdf")
    public ResponseEntity<byte[]> schedulePdf(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                                              @PathVariable @Pattern(regexp=DNI) String dni,
                                              @RequestParam @DateTimeFormat(iso=DATE) LocalDate fecha) {
        access.requireWorkerAccess(authorization, dni);
        var schedule = attendance.schedule(dni, fecha);
        if (schedule == null) throw new RuleViolation(RuleViolation.Kind.NOT_FOUND, "HORARIO_NO_ENCONTRADO", "No hay horario vigente.");
        return download(exports.schedule(people.worker(dni), schedule), "horario-" + dni + ".pdf", MediaType.APPLICATION_PDF);
    }
}
