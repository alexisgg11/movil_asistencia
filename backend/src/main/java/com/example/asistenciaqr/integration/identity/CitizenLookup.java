package com.example.asistenciaqr.integration.identity;

import com.example.asistenciaqr.error.RuleViolation;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import static com.example.asistenciaqr.error.RuleViolation.Kind.*;

@Component
public class CitizenLookup {
    private final String token;
    private final RestClient client;

    public CitizenLookup(@Value("${APISPERU_TOKEN:}") String token) {
        this.token = token;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(8));
        client = RestClient.builder().baseUrl("https://dniruc.apisperu.com").requestFactory(factory).build();
    }

    public Identity lookup(String dni) {
        if (token.isBlank()) throw new RuleViolation(CONFLICT, "DNI_NO_CONFIGURADO",
                "La consulta de DNI aún no está configurada. Completa los nombres manualmente.");
        try {
            Map<String, Object> result = client.get()
                    .uri(builder -> builder.path("/api/v1/dni/{dni}").queryParam("token", token).build(dni))
                    .retrieve().body(new ParameterizedTypeReference<>() {});
            if (result == null || !(result.get("nombres") instanceof String name) || name.isBlank()) throw missing();
            return new Identity(name, (string(result, "apellidoPaterno") + " " + string(result, "apellidoMaterno")).strip());
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) throw missing();
            throw unavailable();
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private static String string(Map<String, Object> body, String key) {
        return body.get(key) instanceof String value ? value : "";
    }

    private static RuleViolation missing() {
        return new RuleViolation(NOT_FOUND, "DNI_NO_ENCONTRADO", "El proveedor no encontró ese DNI.");
    }

    private static RuleViolation unavailable() {
        return new RuleViolation(CONFLICT, "DNI_NO_DISPONIBLE", "La consulta no está disponible. Completa los nombres manualmente.");
    }

    public record Identity(String nombres, String apellidos) {}
}
