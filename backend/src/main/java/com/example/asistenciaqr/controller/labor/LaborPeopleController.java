package com.example.asistenciaqr.controller.labor;

import com.example.asistenciaqr.dto.labor.PeopleRequests.Name;
import com.example.asistenciaqr.dto.labor.PeopleRequests.PhotoApproval;
import com.example.asistenciaqr.dto.labor.PeopleRequests.Toggle;
import com.example.asistenciaqr.dto.labor.PeopleRequests.WorkerInput;
import com.example.asistenciaqr.error.RuleViolation;
import com.example.asistenciaqr.integration.identity.CitizenLookup;
import com.example.asistenciaqr.model.labor.PeopleModels.CatalogItem;
import com.example.asistenciaqr.model.labor.PeopleModels.District;
import com.example.asistenciaqr.model.labor.PeopleModels.PhonePrefix;
import com.example.asistenciaqr.model.labor.PeopleModels.Worker;
import com.example.asistenciaqr.model.labor.PeopleModels.WorkerPage;
import com.example.asistenciaqr.service.LaborAccess;
import com.example.asistenciaqr.service.LaborPeople;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import static com.example.asistenciaqr.controller.labor.FileResponses.image;
import static com.example.asistenciaqr.dto.RequestPatterns.DNI;
import static com.example.asistenciaqr.service.LaborAccess.PEOPLE;
import static com.example.asistenciaqr.service.LaborAccess.PERSONAL;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;

@RestController
@RequestMapping("/api/laboral")
public class LaborPeopleController {
    private final LaborAccess access;
    private final LaborPeople people;
    private final CitizenLookup citizens;

    public LaborPeopleController(LaborAccess access, LaborPeople people, CitizenLookup citizens) {
        this.access = access;
        this.people = people;
        this.citizens = citizens;
    }

    @GetMapping("/personas")
    public WorkerPage workers(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                             @RequestParam(defaultValue="") @Size(max=120) String buscar,
                             @RequestParam(defaultValue="1") @Min(1) int pagina,
                             @RequestParam(defaultValue="10") @Min(1) @Max(50) int tamano) {
        access.require(authorization, PEOPLE);
        return people.page(buscar, pagina, tamano);
    }

    @PostMapping("/personas")
    public Worker create(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                         @Valid @RequestBody WorkerInput input) {
        access.require(authorization, PEOPLE);
        return people.save(input.draft(), true);
    }

    @PutMapping("/personas/{dni}")
    public Worker edit(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                       @PathVariable @Pattern(regexp=DNI) String dni, @Valid @RequestBody WorkerInput input) {
        access.require(authorization, PEOPLE);
        if (!dni.equals(input.dni())) throw new RuleViolation(RuleViolation.Kind.INVALID, "DNI_INMUTABLE", "El DNI no se puede cambiar.");
        return people.save(input.draft(), false);
    }

    @PutMapping("/personas/{dni}/estado")
    public Worker status(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                         @PathVariable @Pattern(regexp=DNI) String dni, @RequestBody Toggle input) {
        access.require(authorization, PEOPLE);
        return people.setActive(dni, input.activo());
    }

    @PutMapping("/personas/{dni}/lector")
    public Worker operator(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                           @PathVariable @Pattern(regexp=DNI) String dni, @RequestBody Toggle input) {
        access.require(authorization, PEOPLE);
        return people.grantReader(dni, input.activo());
    }

    @GetMapping("/perfil")
    public Worker profile(@RequestHeader(value=AUTHORIZATION, required=false) String authorization) {
        return people.worker(access.require(authorization, PERSONAL).dni());
    }

    @PostMapping("/perfil/foto")
    public Worker ownPhoto(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                           @RequestPart MultipartFile imagen) throws IOException {
        return people.upload(access.require(authorization, PERSONAL).dni(), imagen.getBytes(), false);
    }

    @PostMapping("/personas/{dni}/foto")
    public Worker officialPhoto(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                                @PathVariable @Pattern(regexp=DNI) String dni,
                                @RequestPart MultipartFile imagen) throws IOException {
        access.require(authorization, PEOPLE);
        return people.upload(dni, imagen.getBytes(), true);
    }

    @PutMapping("/personas/{dni}/foto-oficial")
    public Worker approvePhoto(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                               @PathVariable @Pattern(regexp=DNI) String dni,
                               @Valid @RequestBody PhotoApproval input) {
        access.require(authorization, PEOPLE);
        return people.approveProfilePhoto(dni, input.foto());
    }

    @GetMapping("/personas/{dni}/foto/{id}")
    public ResponseEntity<byte[]> workerPhoto(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                                              @PathVariable @Pattern(regexp=DNI) String dni, @PathVariable UUID id) {
        access.requireWorkerAccess(authorization, dni);
        return image(people.photo(dni, id));
    }

    @GetMapping("/dni/{dni}")
    public CitizenLookup.Identity identity(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                                           @PathVariable @Pattern(regexp=DNI) String dni) {
        access.require(authorization, PEOPLE);
        return citizens.lookup(dni);
    }

    @GetMapping("/areas")
    public List<CatalogItem> areas(@RequestHeader(value=AUTHORIZATION, required=false) String authorization) {
        access.require(authorization, PEOPLE);
        return people.areas();
    }

    @GetMapping("/prefijos")
    public List<PhonePrefix> phonePrefixes(@RequestHeader(value=AUTHORIZATION, required=false) String authorization) {
        access.require(authorization, PEOPLE);
        return people.phonePrefixes();
    }

    @GetMapping("/distritos")
    public List<District> districts(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                                    @RequestParam(defaultValue="") @Size(max=120) String buscar) {
        access.require(authorization, PEOPLE);
        return people.districts(buscar.strip());
    }

    @PostMapping("/areas")
    public CatalogItem addArea(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                               @RequestBody @Valid Name name) {
        access.require(authorization, PEOPLE);
        return people.addArea(name.nombre());
    }

    @GetMapping("/areas/{area}/cargos")
    public List<CatalogItem> jobs(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                                  @PathVariable long area) {
        access.require(authorization, PEOPLE);
        return people.jobs(area);
    }

    @PostMapping("/areas/{area}/cargos")
    public CatalogItem addJob(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                              @PathVariable long area, @RequestBody @Valid Name name) {
        access.require(authorization, PEOPLE);
        return people.addJob(area, name.nombre());
    }
}
