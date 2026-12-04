package com.example.asistenciaqr.controller;

import com.example.asistenciaqr.error.RuleViolation;
import com.example.asistenciaqr.service.LaborAccess;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

@RestController
public class ActivationPage {
    private final LaborAccess access;
    private final String form;

    public ActivationPage(LaborAccess access) throws IOException {
        this.access = access;
        try (var input = new ClassPathResource("pages/activar.html").getInputStream()) {
            form = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @GetMapping(value = "/activar", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> show() {
        return response(200, "", "", "");
    }

    @PostMapping(value = "/activar", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE,
            produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> activate(@RequestParam String token, @RequestParam String clave,
                                           @RequestParam String confirmar) {
        try {
            access.activate(token, clave, confirmar);
            return response(200, "", "Tu acceso está activo. Abre Asistencia QR e ingresa con tu DNI y tu clave.", "success");
        } catch (RuleViolation failure) {
            boolean invalidCredentials = failure.code().equals("CLAVES_NO_COINCIDEN");
            return response(invalidCredentials ? 400 : 409,
                    invalidCredentials && token.matches("[A-Za-z0-9_-]{43}") ? token : "",
                    failure.getMessage(), invalidCredentials ? "error" : "closed");
        }
    }

    private ResponseEntity<String> response(int status, String token, String message, String state) {
        return ResponseEntity.status(status).contentType(new MediaType("text", "html", StandardCharsets.UTF_8))
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .header("Content-Security-Policy",
                        "default-src 'none'; script-src 'self'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'")
                .body(form.replace("{{token}}", token).replace("{{message}}", HtmlUtils.htmlEscape(message))
                        .replace("{{state}}", state));
    }
}
