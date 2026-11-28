package com.example.asistenciaqr.api;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;

import com.example.asistenciaqr.application.AccessService;
import com.example.asistenciaqr.domain.AccessModels.Session;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccessController {
    private final AccessService access;

    public AccessController(AccessService access) {
        this.access = access;
    }

    @GetMapping("/api/salud")
    public Map<String, String> health() {
        return Map.of("estado", "ok");
    }

    @PostMapping("/api/acceso")
    public ResponseEntity<Session> login(@Valid @RequestBody Credentials credentials) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(access.login(credentials.dni(), credentials.password()));
    }

    @DeleteMapping("/api/acceso")
    public ResponseEntity<Void> logout(@RequestHeader(value = AUTHORIZATION, required = false) String authorization) {
        access.logout(authorization);
        return ResponseEntity.noContent().build();
    }

    public record Credentials(@NotBlank @Pattern(regexp = "[0-9]{8}") String dni,
                              @NotBlank @Size(max = 128) String password) {}
}
