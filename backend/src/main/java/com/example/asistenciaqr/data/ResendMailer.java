package com.example.asistenciaqr.data;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class ResendMailer {
    private final String apiKey;
    private final String sender;
    private final RestClient client;

    public ResendMailer(@Value("${RESEND_API_KEY:}") String apiKey,
                        @Value("${MAIL_FROM:}") String sender) {
        this.apiKey = apiKey;
        this.sender = sender;
        var requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8)).build());
        requestFactory.setReadTimeout(Duration.ofSeconds(15));
        client = RestClient.builder().requestFactory(requestFactory).baseUrl("https://api.resend.com").build();
    }

    public boolean configured() {
        return !apiKey.isBlank() && !sender.isBlank();
    }

    public void send(UUID id, String recipient, String link, byte[] pdf) {
        if (!configured()) throw new DeliveryFailure(0, "Configura el remitente y la clave de Resend.");
        Map<String, Object> mail = new LinkedHashMap<>();
        mail.put("from", sender);
        mail.put("to", List.of(recipient));
        mail.put("subject", "Activa tu cuenta en Asistencia QR");
        mail.put("text", "Abre este enlace para elegir y confirmar tu clave de seis dígitos.\n\n" + link
                + "\n\nEl enlace es de un solo uso y vence 24 horas después de emitirse."
                + (pdf == null ? "" : "\n\nAdjuntamos tu carné para marcar asistencia."));
        if (pdf != null) mail.put("attachments", List.of(
                Map.of("filename", "carne-de-trabajador.pdf", "content", Base64.getEncoder().encodeToString(pdf))));
        try {
            client.post().uri("/emails").contentType(MediaType.APPLICATION_JSON)
                    .headers(h -> h.setBearerAuth(apiKey)).header("Idempotency-Key", "activacion/" + id)
                    .body(mail).retrieve().toBodilessEntity();
        } catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            String response = failure.getResponseBodyAsString().toLowerCase(Locale.ROOT);
            String message = switch (status) {
                case 401 -> "Resend rechazó la clave de envío. Revisa su configuración.";
                case 403 -> response.contains("only send testing emails")
                        ? "El remitente de prueba solo envía al correo de tu cuenta Resend. Verifica un dominio "
                            + "en Resend y configura su remitente para enviar a los trabajadores."
                        : "Resend rechazó el envío. Revisa el dominio del remitente y los permisos de la clave.";
                case 400, 422 -> "Resend rechazó los datos del correo. Revisa el remitente y el destinatario.";
                case 429 -> "Resend alcanzó un límite de envío. Reintenta más tarde.";
                default -> "Resend no pudo completar el envío. Reintenta más tarde.";
            };
            throw new DeliveryFailure(status, message);
        } catch (RestClientException failure) {
            throw new DeliveryFailure(0, "No se pudo conectar con Resend. Reintenta más tarde.");
        }
    }

    public static final class DeliveryFailure extends RuntimeException {
        private final int status;

        private DeliveryFailure(int status, String message) {
            super(message);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }
}
