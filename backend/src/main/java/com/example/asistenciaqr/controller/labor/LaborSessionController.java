package com.example.asistenciaqr.controller.labor;

import com.example.asistenciaqr.dto.labor.SessionRequests.LoginInput;
import com.example.asistenciaqr.model.labor.CredentialModels.Login;
import com.example.asistenciaqr.service.LaborAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;

@RestController
@RequestMapping("/api/laboral")
public class LaborSessionController {
    private final LaborAccess access;

    public LaborSessionController(LaborAccess access) {
        this.access = access;
    }

    @PostMapping("/sesion")
    public ResponseEntity<Login> login(@Valid @RequestBody LoginInput input, HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(access.login(input.dni(), input.clave(), input.vinculoAnterior(), request.getRemoteAddr()));
    }

    @DeleteMapping("/sesion")
    public ResponseEntity<Void> logout(@RequestHeader(value = AUTHORIZATION, required = false) String authorization,
                                      @RequestHeader(value = "X-Vinculo-QR", required = false) String qrLink) {
        access.logout(authorization, qrLink);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/qr")
    public ResponseEntity<LaborAccess.PersonalCode> code(@RequestHeader(value=AUTHORIZATION, required=false) String authorization,
                                                        HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(access.issue(authorization, request.getRemoteAddr()));
    }
}
