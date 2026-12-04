package com.example.asistenciaqr.controller.labor;

import com.example.asistenciaqr.document.LaborExports;
import com.example.asistenciaqr.dto.labor.AttendanceRequests.ConfirmInput;
import com.example.asistenciaqr.dto.labor.AttendanceRequests.ScanInput;
import com.example.asistenciaqr.model.labor.AttendanceModels.Mark;
import com.example.asistenciaqr.model.labor.AttendanceModels.Scan;
import com.example.asistenciaqr.model.labor.AttendanceModels.Summary;
import com.example.asistenciaqr.model.labor.ScheduleModels.Policy;
import com.example.asistenciaqr.service.LaborAccess;
import com.example.asistenciaqr.service.LaborAttendance;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static com.example.asistenciaqr.controller.labor.FileResponses.download;
import static com.example.asistenciaqr.controller.labor.FileResponses.image;
import static com.example.asistenciaqr.service.LaborAccess.PERSONAL;
import static com.example.asistenciaqr.service.LaborAccess.REPORTS;
import static com.example.asistenciaqr.service.LaborAccess.SCANNER;
import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;

@RestController
@RequestMapping("/api/laboral")
public class LaborAttendanceController {
    private final LaborAccess access;
    private final LaborAttendance attendance;
    private final LaborExports exports;

    public LaborAttendanceController(LaborAccess access, LaborAttendance attendance, LaborExports exports) {
        this.access = access;
        this.attendance = attendance;
        this.exports = exports;
    }

    @PostMapping("/lector/escanear")
    public Scan scan(@RequestHeader(value=AUTHORIZATION, required=false) String authorization, @Valid @RequestBody ScanInput input,
                     HttpServletRequest request) {
        String operator = access.require(authorization, SCANNER).dni();
        return attendance.scan(operator, input.codigo(), input.solicitud(), input.ubicacion(), request.getRemoteAddr());
    }

    @GetMapping("/lector/foto/{token}")
    public ResponseEntity<byte[]> verificationPhoto(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                                                     @PathVariable @Pattern(regexp="[A-Za-z0-9_-]{43}") String token) {
        return image(attendance.verificationPhoto(access.require(authorization, SCANNER).dni(), token));
    }

    @PostMapping("/lector/confirmar")
    public Mark confirm(@RequestHeader(value=AUTHORIZATION, required=false) String authorization, @Valid @RequestBody ConfirmInput input,
                        HttpServletRequest request) {
        String operator = access.require(authorization, SCANNER).dni();
        return attendance.confirm(operator, input.confirmacion(), input.solicitud(), input.ubicacion(), request.getRemoteAddr());
    }

    @GetMapping("/asistencias")
    public Summary history(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                           @RequestParam(defaultValue="") @Pattern(regexp="(|[0-9]{8})") String dni,
                           @RequestParam @DateTimeFormat(iso=DATE) LocalDate desde,
                           @RequestParam @DateTimeFormat(iso=DATE) LocalDate hasta,
                           @RequestParam(required=false) Long area, @RequestParam(required=false) Long cargo,
                           @RequestParam(defaultValue="false") boolean propias) {
        return attendance.history(historyOwner(authorization, dni, propias), desde, hasta, area, cargo);
    }

    @GetMapping("/asistencias/archivo")
    public ResponseEntity<byte[]> report(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                                          @RequestParam(defaultValue="") @Pattern(regexp="(|[0-9]{8})") String dni,
                                          @RequestParam @DateTimeFormat(iso=DATE) LocalDate desde,
                                          @RequestParam @DateTimeFormat(iso=DATE) LocalDate hasta,
                                          @RequestParam(required=false) Long area, @RequestParam(required=false) Long cargo,
                                          @RequestParam(defaultValue="false") boolean propias,
                                          @RequestParam(defaultValue="xlsx") @Pattern(regexp="xlsx|pdf") String formato) {
        var result = history(authorization, dni, desde, hasta, area, cargo, propias);
        Policy policy = attendance.policy();
        var zone = ZoneId.of(policy == null ? "America/Lima" : policy.zona());
        String name = "asistencias-" + desde + "-" + hasta;
        return formato.equals("pdf")
                ? download(exports.pdf(result.registros(), zone, desde, hasta), name + ".pdf", MediaType.APPLICATION_PDF)
                : download(exports.excel(result.registros(), zone), name + ".xlsx",
                MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
    }

    private String historyOwner(String authorization, String dni, boolean own) {
        if (own) return access.require(authorization, PERSONAL).dni();
        access.require(authorization, REPORTS);
        return dni;
    }
}
