package com.example.asistenciaqr.api;

import com.example.asistenciaqr.application.LaborAccess;
import com.example.asistenciaqr.application.LaborAttendance;
import com.example.asistenciaqr.application.LaborInvitations;
import com.example.asistenciaqr.application.LaborPeople;
import com.example.asistenciaqr.data.LaborExports;
import com.example.asistenciaqr.data.CitizenLookup;
import com.example.asistenciaqr.domain.LaborModels.*;
import com.example.asistenciaqr.domain.RuleViolation;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import static com.example.asistenciaqr.application.LaborAccess.*;
import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE;

@RestController
@RequestMapping("/api/laboral")
public class LaborController {
    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String DNI = "[0-9]{8}";
    private final LaborAccess access;
    private final LaborPeople people;
    private final LaborInvitations invites;
    private final LaborAttendance attendance;
    private final LaborExports exports;
    private final CitizenLookup citizens;

    public LaborController(LaborAccess access, LaborPeople people, LaborInvitations invites,
                           LaborAttendance attendance, LaborExports exports, CitizenLookup citizens) {
        this.access = access;
        this.people = people;
        this.invites = invites;
        this.attendance = attendance;
        this.exports = exports;
        this.citizens = citizens;
    }

    @PostMapping("/sesion")
    public ResponseEntity<Login> login(@Valid @RequestBody LoginInput input, HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(access.login(input.dni(), input.clave(), input.vinculoAnterior(), request.getRemoteAddr()));
    }

    @DeleteMapping("/sesion")
    public ResponseEntity<Void> logout(@RequestHeader(value = AUTH, required = false) String authorization,
                                      @RequestHeader(value = "X-Vinculo-QR", required = false) String qrLink) {
        access.logout(authorization, qrLink);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/qr")
    public ResponseEntity<LaborAccess.PersonalCode> code(@RequestHeader(value=AUTH, required=false) String authorization,
                                                        HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(access.issue(authorization, request.getRemoteAddr()));
    }

    @GetMapping("/personas")
    public WorkerPage workers(@RequestHeader(value=AUTH, required=false) String authorization,
                             @RequestParam(defaultValue="") @Size(max=120) String buscar,
                             @RequestParam(defaultValue="1") @Min(1) int pagina,
                             @RequestParam(defaultValue="10") @Min(1) @Max(50) int tamano) {
        access.require(authorization, PEOPLE);
        return people.page(buscar, pagina, tamano);
    }

    @PostMapping("/personas")
    public Worker create(@RequestHeader(value=AUTH, required=false) String authorization,
                         @Valid @RequestBody WorkerInput input) {
        access.require(authorization, PEOPLE);
        return people.save(input.draft(), true);
    }

    @PutMapping("/personas/{dni}")
    public Worker edit(@RequestHeader(value=AUTH, required=false) String authorization,
                       @PathVariable @Pattern(regexp=DNI) String dni, @Valid @RequestBody WorkerInput input) {
        access.require(authorization, PEOPLE);
        if (!dni.equals(input.dni())) throw new RuleViolation(RuleViolation.Kind.INVALID, "DNI_INMUTABLE", "El DNI no se puede cambiar.");
        return people.save(input.draft(), false);
    }

    @PutMapping("/personas/{dni}/estado")
    public Worker status(@RequestHeader(value=AUTH, required=false) String authorization,
                         @PathVariable @Pattern(regexp=DNI) String dni, @RequestBody Toggle input) {
        access.require(authorization, PEOPLE);
        return people.setActive(dni, input.activo());
    }

    @PutMapping("/personas/{dni}/lector")
    public Worker operator(@RequestHeader(value=AUTH, required=false) String authorization,
                           @PathVariable @Pattern(regexp=DNI) String dni, @RequestBody Toggle input) {
        access.require(authorization, PEOPLE);
        return people.grantReader(dni, input.activo());
    }

    @GetMapping("/perfil")
    public Worker profile(@RequestHeader(value=AUTH, required=false) String authorization) {
        return people.worker(access.require(authorization, PERSONAL).dni());
    }

    @GetMapping("/perfil/sede")
    public Map<String, String> profileSite(@RequestHeader(value=AUTH, required=false) String authorization) {
        access.require(authorization, PERSONAL);
        Policy policy = attendance.policy();
        return Map.of("nombre", policy == null ? "" : policy.sede());
    }

    @PostMapping("/perfil/foto")
    public Worker ownPhoto(@RequestHeader(value=AUTH, required=false) String authorization,
                           @RequestPart MultipartFile imagen) throws IOException {
        return people.upload(access.require(authorization, PERSONAL).dni(), imagen.getBytes(), false);
    }

    @PostMapping("/personas/{dni}/foto")
    public Worker officialPhoto(@RequestHeader(value=AUTH, required=false) String authorization,
                                @PathVariable @Pattern(regexp=DNI) String dni,
                                @RequestPart MultipartFile imagen) throws IOException {
        access.require(authorization, PEOPLE);
        return people.upload(dni, imagen.getBytes(), true);
    }

    @PutMapping("/personas/{dni}/foto-oficial")
    public Worker approvePhoto(@RequestHeader(value=AUTH, required=false) String authorization,
                               @PathVariable @Pattern(regexp=DNI) String dni,
                               @Valid @RequestBody PhotoApproval input) {
        access.require(authorization, PEOPLE);
        return people.approveProfilePhoto(dni, input.foto());
    }

    @GetMapping("/personas/{dni}/foto/{id}")
    public ResponseEntity<byte[]> workerPhoto(@RequestHeader(value=AUTH, required=false) String authorization,
                                              @PathVariable @Pattern(regexp=DNI) String dni, @PathVariable UUID id) {
        access.require(authorization, accessRole(authorization, dni));
        return image(people.photo(dni, id));
    }

    @GetMapping("/dni/{dni}")
    public CitizenLookup.Identity identity(@RequestHeader(value=AUTH, required=false) String authorization,
                                           @PathVariable @Pattern(regexp=DNI) String dni) {
        access.require(authorization, PEOPLE);
        return citizens.lookup(dni);
    }

    @GetMapping("/areas")
    public List<CatalogItem> areas(@RequestHeader(value=AUTH, required=false) String authorization) {
        access.require(authorization, PEOPLE);
        return people.areas();
    }

    @GetMapping("/prefijos")
    public List<PhonePrefix> phonePrefixes(@RequestHeader(value=AUTH, required=false) String authorization) {
        access.require(authorization, PEOPLE);
        return people.phonePrefixes();
    }

    @GetMapping("/distritos")
    public List<District> districts(@RequestHeader(value=AUTH, required=false) String authorization,
                                    @RequestParam(defaultValue="") @Size(max=120) String buscar) {
        access.require(authorization, PEOPLE);
        return people.districts(buscar.strip());
    }

    @PostMapping("/areas")
    public CatalogItem addArea(@RequestHeader(value=AUTH, required=false) String authorization,
                               @RequestBody @Valid Name name) {
        access.require(authorization, PEOPLE);
        return people.addArea(name.nombre());
    }

    @GetMapping("/areas/{area}/cargos")
    public List<CatalogItem> jobs(@RequestHeader(value=AUTH, required=false) String authorization,
                                  @PathVariable long area) {
        access.require(authorization, PEOPLE);
        return people.jobs(area);
    }

    @PostMapping("/areas/{area}/cargos")
    public CatalogItem addJob(@RequestHeader(value=AUTH, required=false) String authorization,
                              @PathVariable long area, @RequestBody @Valid Name name) {
        access.require(authorization, PEOPLE);
        return people.addJob(area, name.nombre());
    }

    @PostMapping("/personas/{dni}/invitacion")
    public ResponseEntity<Delivery> invite(@RequestHeader(value=AUTH, required=false) String authorization,
                                           @PathVariable @Pattern(regexp=DNI) String dni,
                                           @RequestParam(defaultValue="false") boolean restablecer) {
        access.require(authorization, PEOPLE);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(invites.issue(dni, restablecer));
    }

    @PostMapping("/personas/{dni}/envio")
    public Delivery retry(@RequestHeader(value=AUTH, required=false) String authorization,
                          @PathVariable @Pattern(regexp=DNI) String dni) {
        access.require(authorization, PEOPLE);
        return invites.retry(dni);
    }

    @PostMapping("/personas/{dni}/carne")
    public Worker issueCard(@RequestHeader(value=AUTH, required=false) String authorization,
                            @PathVariable @Pattern(regexp=DNI) String dni, @RequestParam(defaultValue="false") boolean reemplazar) {
        access.require(authorization, PEOPLE);
        people.issueCard(dni, reemplazar);
        return people.worker(dni);
    }

    @DeleteMapping("/personas/{dni}/carne")
    public Worker revokeCard(@RequestHeader(value=AUTH, required=false) String authorization,
                              @PathVariable @Pattern(regexp=DNI) String dni) {
        access.require(authorization, PEOPLE);
        people.revokeCard(dni);
        return people.worker(dni);
    }

    @GetMapping("/personas/{dni}/carne.pdf")
    public ResponseEntity<byte[]> card(@RequestHeader(value=AUTH, required=false) String authorization,
                                       @PathVariable @Pattern(regexp=DNI) String dni) {
        access.require(authorization, PEOPLE);
        return download(people.card(dni).pdf(), "carne-" + dni + ".pdf", MediaType.APPLICATION_PDF);
    }

    @GetMapping("/configuracion")
    public Policy policy(@RequestHeader(value=AUTH, required=false) String authorization) {
        access.require(authorization, PEOPLE);
        return attendance.policy();
    }

    @PutMapping("/configuracion")
    public Policy savePolicy(@RequestHeader(value=AUTH, required=false) String authorization,
                             @Valid @RequestBody PolicyInput config) {
        access.require(authorization, PEOPLE);
        return attendance.savePolicy(new Policy(0, config.sede().strip(), config.zona(), config.latitud(), config.longitud(),
                config.radio(), config.inicio(), config.fin(), config.anticipacion(), config.tolerancia()));
    }

    @GetMapping("/personas/{dni}/horario")
    public Schedule schedule(@RequestHeader(value=AUTH, required=false) String authorization,
                             @PathVariable @Pattern(regexp=DNI) String dni,
                             @RequestParam @DateTimeFormat(iso=DATE) LocalDate fecha) {
        access.require(authorization, accessRole(authorization, dni));
        return attendance.schedule(dni, fecha);
    }

    @PutMapping("/personas/{dni}/horario")
    public Schedule saveSchedule(@RequestHeader(value=AUTH, required=false) String authorization,
                                 @PathVariable @Pattern(regexp=DNI) String dni, @Valid @RequestBody ScheduleInput input) {
        access.require(authorization, PEOPLE);
        return attendance.saveSchedule(dni, input.vigenteDesde(), input.dias().stream()
                .map(day -> new Day(day.dia(), day.entrada(), day.salida(), day.pausaInicio(), day.pausaFin())).toList());
    }

    @GetMapping("/personas/{dni}/horario.pdf")
    public ResponseEntity<byte[]> schedulePdf(@RequestHeader(value=AUTH, required=false) String authorization,
                                              @PathVariable @Pattern(regexp=DNI) String dni,
                                              @RequestParam @DateTimeFormat(iso=DATE) LocalDate fecha) {
        access.require(authorization, accessRole(authorization, dni));
        var schedule = attendance.schedule(dni, fecha);
        if (schedule == null) throw new RuleViolation(RuleViolation.Kind.NOT_FOUND, "HORARIO_NO_ENCONTRADO", "No hay horario vigente.");
        return download(exports.schedule(people.worker(dni), schedule), "horario-" + dni + ".pdf", MediaType.APPLICATION_PDF);
    }

    @PostMapping("/lector/escanear")
    public Scan scan(@RequestHeader(value=AUTH, required=false) String authorization, @Valid @RequestBody ScanInput input,
                     HttpServletRequest request) {
        String operator = access.require(authorization, SCANNER).dni();
        return attendance.scan(operator, input.codigo(), input.solicitud(), input.ubicacion(), request.getRemoteAddr());
    }

    @GetMapping("/lector/foto/{token}")
    public ResponseEntity<byte[]> verificationPhoto(@RequestHeader(value=AUTH, required=false) String authorization,
                                                     @PathVariable @Pattern(regexp="[A-Za-z0-9_-]{43}") String token) {
        return image(attendance.verificationPhoto(access.require(authorization, SCANNER).dni(), token));
    }

    @PostMapping("/lector/confirmar")
    public Mark confirm(@RequestHeader(value=AUTH, required=false) String authorization, @Valid @RequestBody ConfirmInput input,
                        HttpServletRequest request) {
        String operator = access.require(authorization, SCANNER).dni();
        return attendance.confirm(operator, input.confirmacion(), input.solicitud(), input.ubicacion(), request.getRemoteAddr());
    }

    @GetMapping("/asistencias")
    public Summary history(@RequestHeader(value=AUTH, required=false) String authorization,
                           @RequestParam(defaultValue="") @Pattern(regexp="(|[0-9]{8})") String dni,
                           @RequestParam @DateTimeFormat(iso=DATE) LocalDate desde,
                           @RequestParam @DateTimeFormat(iso=DATE) LocalDate hasta,
                           @RequestParam(required=false) Long area, @RequestParam(required=false) Long cargo,
                           @RequestParam(defaultValue="false") boolean propias) {
        return attendance.history(historyOwner(authorization, dni, propias), desde, hasta, area, cargo);
    }

    @GetMapping("/asistencias/archivo")
    public ResponseEntity<byte[]> report(@RequestHeader(value=AUTH, required=false) String authorization,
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

    private String accessRole(String authorization, String dni) {
        try {
            if (access.require(authorization, PERSONAL).dni().equals(dni)) return PERSONAL;
        } catch (RuleViolation ex) {
            if (ex.kind() != RuleViolation.Kind.FORBIDDEN) throw ex;
        }
        return PEOPLE;
    }

    private String historyOwner(String authorization, String dni, boolean own) {
        if (own) return access.require(authorization, PERSONAL).dni();
        access.require(authorization, REPORTS);
        return dni;
    }

    private static ResponseEntity<byte[]> image(byte[] bytes) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_JPEG).body(bytes);
    }

    private static ResponseEntity<byte[]> download(byte[] bytes, String filename, MediaType type) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(bytes);
    }

    public record LoginInput(@NotBlank @Pattern(regexp=DNI) String dni, @NotBlank @Size(max=128) String clave,
                             @Size(max=43) String vinculoAnterior) {}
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
        Draft draft() {
            return new Draft(dni, nombres.strip(), apellidos.strip(), blank(correo), areaId, cargoId,
                    prefijo, telefono, blank(distrito), blank(direccion), distritoId);
        }
        private static String blank(String value) { return value == null || value.isBlank() ? null : value.strip(); }
    }

    public record PolicyInput(@NotBlank @Size(max=120) String sede, @NotBlank @Size(max=50) String zona,
                              double latitud, double longitud, @Min(1) @Max(10000) int radio,
                              @NotNull LocalTime inicio, @NotNull LocalTime fin,
                              @Min(0) @Max(240) int anticipacion, @Min(0) @Max(240) int tolerancia) {}
    public record ScheduleInput(@NotNull LocalDate vigenteDesde, @NotNull @Size(max=7) List<@Valid @NotNull DayInput> dias) {}
    public record DayInput(@Min(1) @Max(7) int dia, @NotNull LocalTime entrada, @NotNull LocalTime salida,
                           LocalTime pausaInicio, LocalTime pausaFin) {}
    public record ScanInput(@NotBlank @Size(max=120) String codigo, @NotNull UUID solicitud, @NotNull Location ubicacion) {}
    public record ConfirmInput(@NotBlank @Size(max=43) String confirmacion, @NotNull UUID solicitud, @NotNull Location ubicacion) {}
}
