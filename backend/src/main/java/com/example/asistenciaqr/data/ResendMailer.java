package com.example.asistenciaqr.data;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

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
        if (!configured()) throw new IllegalStateException("Falta configurar Resend.");
        Map<String, Object> mail = new LinkedHashMap<>();
        mail.put("from", sender);
        mail.put("to", List.of(recipient));
        mail.put("subject", "Activa tu cuenta en Asistencia QR");
        mail.put("text", "Abre este enlace para elegir y confirmar tu clave de seis dígitos.\n\n" + link
                + "\n\nEl enlace es de un solo uso y vence 24 horas después de emitirse."
                + (pdf == null ? "" : "\n\nAdjuntamos tu carné para marcar asistencia."));
        if (pdf != null) mail.put("attachments", List.of(
                Map.of("filename", "carne-de-trabajador.pdf", "content", Base64.getEncoder().encodeToString(pdf))));
        client.post().uri("/emails").contentType(MediaType.APPLICATION_JSON)
                .headers(h -> h.setBearerAuth(apiKey)).header("Idempotency-Key", "activacion/" + id)
                .body(mail).retrieve().toBodilessEntity();
    }
}
