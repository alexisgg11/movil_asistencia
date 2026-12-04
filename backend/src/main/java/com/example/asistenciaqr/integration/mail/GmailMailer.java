package com.example.asistenciaqr.integration.mail;

import com.example.asistenciaqr.error.RuleViolation;
import com.example.asistenciaqr.integration.mail.InvitationMailer;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.activation.DataHandler;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.util.ByteArrayDataSource;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
@ConditionalOnProperty(name = "MAIL_MODE", havingValue = "gmail")
public class GmailMailer implements InvitationMailer {
    static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    static final String SEND_URL = "https://gmail.googleapis.com/gmail/v1/users/me/messages/send";
    private static final String UTF_8 = StandardCharsets.UTF_8.name();
    private static final Session MIME = Session.getInstance(new Properties());

    private final String sender;
    private final String clientId;
    private final String clientSecret;
    private final String refreshToken;
    private final Clock clock;
    private final RestClient client;
    private AccessToken cached;

    @Autowired
    public GmailMailer(@Value("${GMAIL_FROM:}") String sender, @Value("${GMAIL_CLIENT_ID:}") String clientId,
                       @Value("${GMAIL_CLIENT_SECRET:}") String clientSecret,
                       @Value("${GMAIL_REFRESH_TOKEN:}") String refreshToken, Clock clock) {
        this(sender, clientId, clientSecret, refreshToken, clock, googleClient());
    }

    GmailMailer(String sender, String clientId, String clientSecret, String refreshToken, Clock clock, RestClient client) {
        this.sender = sender.strip();
        this.clientId = clientId.strip();
        this.clientSecret = clientSecret.strip();
        this.refreshToken = refreshToken.strip();
        this.clock = clock;
        this.client = client;
    }

    @Override
    public String name() {
        return "Gmail";
    }

    @Override
    public void validateConfiguration() {
        if (sender.isBlank() || clientId.isBlank() || clientSecret.isBlank() || refreshToken.isBlank()) {
            throw configurationError("Completa el remitente y las credenciales de Gmail en el backend.");
        }
        try {
            var address = new InternetAddress(sender, true);
            address.validate();
            if (address.isGroup() || !sender.equals(address.getAddress())) {
                throw configurationError("En GMAIL_FROM coloca el correo de la cuenta autorizada.");
            }
        } catch (AddressException failure) {
            throw configurationError("En GMAIL_FROM coloca el correo de la cuenta autorizada.");
        }
    }

    @Override
    public void send(InvitationEmail email) {
        String rawMessage = encode(email);
        String token = accessToken();
        try {
            postMessage(token, rawMessage);
        } catch (DeliveryFailure failure) {
            if (failure.status() != 401) throw failure;
            forgetToken(token);
            postMessage(accessToken(), rawMessage);
        }
    }

    private synchronized String accessToken() {
        Instant requested = clock.instant();
        if (cached != null && cached.expiry().isAfter(requested.plusSeconds(60))) return cached.value();

        var fields = new LinkedMultiValueMap<String, String>();
        fields.add("grant_type", "refresh_token");
        fields.add("client_id", clientId);
        fields.add("client_secret", clientSecret);
        fields.add("refresh_token", refreshToken);
        try {
            TokenResponse result = client.post().uri(TOKEN_URL).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(fields).retrieve().body(TokenResponse.class);
            if (result == null || result.token() == null || result.token().isBlank() || result.expiresIn() < 1) {
                throw new DeliveryFailure(0, "Google no devolvió una autorización válida para Gmail.");
            }
            cached = new AccessToken(result.token(), requested.plusSeconds(result.expiresIn()));
            return cached.value();
        } catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            String message = "Google rechazó la autorización de Gmail. Revisa el cliente OAuth y su configuración.";
            if (failure.getResponseBodyAsString().contains("\"invalid_grant\"")) {
                message = "Vuelve a autorizar Gmail en Google y actualiza el token de renovación en el backend.";
            } else if (status >= 500 || status == 429) {
                message = "Google no pudo renovar la autorización de Gmail. Reintenta más tarde.";
            }
            throw new DeliveryFailure(status, message);
        } catch (RestClientException failure) {
            throw new DeliveryFailure(0, "No se pudo renovar la autorización de Gmail. Reintenta más tarde.");
        }
    }

    private synchronized void forgetToken(String value) {
        if (cached != null && cached.value().equals(value)) cached = null;
    }

    private void postMessage(String token, String raw) {
        try {
            client.post().uri(SEND_URL).contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> headers.setBearerAuth(token))
                    .body(Map.of("raw", raw)).retrieve().toBodilessEntity();
        } catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            String body = failure.getResponseBodyAsString().toLowerCase(Locale.ROOT);
            boolean rateLimit = status == 429 || (status == 403 &&
                    (body.contains("ratelimitexceeded") || body.contains("dailylimitexceeded") || body.contains("quotaexceeded")));
            if (rateLimit) {
                throw new DeliveryFailure(status, "Gmail alcanzó un límite de envío. Reintenta más tarde.");
            }
            String message = switch (status) {
                case 400 -> "Gmail rechazó los datos del mensaje. Revisa el correo del destinatario.";
                case 401 -> "Gmail rechazó la autorización. Vuelve a autorizar la cuenta en Google.";
                case 403 -> "Gmail rechazó el envío. Verifica que la API esté habilitada y el permiso gmail.send esté autorizado.";
                default -> "No se pudo confirmar el envío con Gmail. Revisa Enviados antes de reintentar.";
            };
            throw new DeliveryFailure(status, message);
        } catch (RestClientException failure) {
            throw new DeliveryFailure(0, "No se pudo confirmar el envío con Gmail. Revisa Enviados antes de reintentar.");
        }
    }

    private String encode(InvitationEmail email) {
        try {
            var recipient = new InternetAddress(email.recipient(), true);
            recipient.validate();
            if (recipient.isGroup()) throw new AddressException("Se requiere una sola dirección.");
            var message = new MimeMessage(MIME);
            message.setFrom(new InternetAddress(sender, "Asistencia QR", UTF_8));
            message.setRecipient(Message.RecipientType.TO, recipient);
            message.setSubject(InvitationEmail.SUBJECT, UTF_8);
            message.setSentDate(Date.from(clock.instant()));
            if (email.card() == null) {
                message.setText(email.body(), UTF_8);
            } else {
                var body = new MimeBodyPart();
                body.setText(email.body(), UTF_8);
                var card = new MimeBodyPart();
                card.setDataHandler(new DataHandler(new ByteArrayDataSource(email.card(), "application/pdf")));
                card.setFileName(InvitationEmail.CARD_FILENAME);
                card.setDisposition(MimeBodyPart.ATTACHMENT);
                var content = new MimeMultipart();
                content.addBodyPart(body);
                content.addBodyPart(card);
                message.setContent(content);
            }
            message.saveChanges();
            message.setHeader("Message-ID", "<asistencia-" + email.id() + "@asistencia-qr.local>");
            var buffer = new ByteArrayOutputStream();
            message.writeTo(buffer);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(buffer.toByteArray());
        } catch (AddressException failure) {
            throw new DeliveryFailure(0, "Revisa el correo del destinatario en la ficha.");
        } catch (MessagingException | IOException failure) {
            throw new DeliveryFailure(0, "No se pudo preparar el correo de activación para Gmail.");
        }
    }

    private static RestClient googleClient() {
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8)).build());
        requests.setReadTimeout(Duration.ofSeconds(15));
        return RestClient.builder().requestFactory(requests).build();
    }

    private static RuleViolation configurationError(String message) {
        return new RuleViolation(RuleViolation.Kind.CONFLICT, "CORREO_NO_CONFIGURADO", message);
    }

    private record AccessToken(String value, Instant expiry) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record TokenResponse(@JsonProperty("access_token") String token, @JsonProperty("expires_in") long expiresIn) {}
}
