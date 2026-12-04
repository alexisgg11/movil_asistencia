package com.example.asistenciaqr.controller.labor;

import com.example.asistenciaqr.model.labor.CredentialModels.Delivery;
import com.example.asistenciaqr.model.labor.PeopleModels.Worker;
import com.example.asistenciaqr.service.LaborAccess;
import com.example.asistenciaqr.service.LaborInvitations;
import com.example.asistenciaqr.service.LaborPeople;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static com.example.asistenciaqr.controller.labor.FileResponses.download;
import static com.example.asistenciaqr.dto.RequestPatterns.DNI;
import static com.example.asistenciaqr.service.LaborAccess.PEOPLE;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;

@RestController
@RequestMapping("/api/laboral")
public class LaborCardController {
    private final LaborAccess access;
    private final LaborPeople people;
    private final LaborInvitations invites;

    public LaborCardController(LaborAccess access, LaborPeople people, LaborInvitations invites) {
        this.access = access;
        this.people = people;
        this.invites = invites;
    }

    @PostMapping("/personas/{dni}/invitacion")
    public ResponseEntity<Delivery> invite(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                                           @PathVariable @Pattern(regexp=DNI) String dni,
                                           @RequestParam(defaultValue="false") boolean restablecer) {
        access.require(authorization, PEOPLE);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(invites.issue(dni, restablecer));
    }

    @PostMapping("/personas/{dni}/envio")
    public Delivery retry(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                          @PathVariable @Pattern(regexp=DNI) String dni) {
        access.require(authorization, PEOPLE);
        return invites.retry(dni);
    }

    @PostMapping("/personas/{dni}/carne")
    public Worker issueCard(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                            @PathVariable @Pattern(regexp=DNI) String dni, @RequestParam(defaultValue="false") boolean reemplazar) {
        access.require(authorization, PEOPLE);
        people.issueCard(dni, reemplazar);
        return people.worker(dni);
    }

    @DeleteMapping("/personas/{dni}/carne")
    public Worker revokeCard(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                              @PathVariable @Pattern(regexp=DNI) String dni) {
        access.require(authorization, PEOPLE);
        people.revokeCard(dni);
        return people.worker(dni);
    }

    @GetMapping("/personas/{dni}/carne.pdf")
    public ResponseEntity<byte[]> card(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                                       @PathVariable @Pattern(regexp=DNI) String dni) {
        access.require(authorization, PEOPLE);
        return download(people.card(dni).pdf(), "carne-" + dni + ".pdf", MediaType.APPLICATION_PDF);
    }
}
