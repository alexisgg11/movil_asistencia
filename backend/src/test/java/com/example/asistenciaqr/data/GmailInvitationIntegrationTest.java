package com.example.asistenciaqr.data;

import com.example.asistenciaqr.application.LaborAccess;
import com.example.asistenciaqr.application.LaborInvitations;
import com.example.asistenciaqr.application.LaborPeople;
import com.example.asistenciaqr.domain.InvitationMailer;
import com.example.asistenciaqr.domain.LaborModels.Draft;
import com.example.asistenciaqr.domain.RuleViolation;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnabledIfEnvironmentVariable(named = "QR_GMAIL_TEST_DB_URL", matches = "jdbc:postgresql:.*")
class GmailInvitationIntegrationTest {
    private static final String WORKER = "90000601";
    private static final String SENDER = "asistencia@example.test";
    private static final String RECIPIENT = "trabajador@example.test";
    private static final String BASE_URL = "https://asistencia.example.test";
    private static final String APK_RELEASE_URL = "https://descargas.example.test/asistencia/release";

    @Autowired LaborPeople people;
    @Autowired LaborInvitations invitations;
    @Autowired LaborAccess access;
    @Autowired GoogleFixture google;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("QR_GMAIL_TEST_DB_URL"));
        properties.add("spring.datasource.username", () -> System.getenv("QR_GMAIL_TEST_DB_USER"));
        properties.add("spring.datasource.password", () -> System.getenv("QR_GMAIL_TEST_DB_PASSWORD"));
        properties.add("MAIL_MODE", () -> "gmail");
        properties.add("PUBLIC_BASE_URL", () -> BASE_URL);
        properties.add("APK_RELEASE_URL", () -> APK_RELEASE_URL);
        properties.add("LABOR_SECRET", () -> Base64.getEncoder().encodeToString(new byte[32]));
    }

    @Test
    void retriesAnInvitationOnceWithItsPdfAndKeepsTheActivationLinkValid() throws Exception {
        var payload = new AtomicReference<String>();
        google.server().expect(requestTo(GmailMailer.TOKEN_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(request -> assertThat(((MockClientHttpRequest) request).getBodyAsString())
                        .contains("grant_type=refresh_token", "refresh_token=renovacion-prueba"))
                .andRespond(withSuccess("""
                        {"access_token":"acceso-de-prueba","expires_in":3600,"token_type":"Bearer"}
                        """, MediaType.APPLICATION_JSON));
        google.server().expect(requestTo(GmailMailer.SEND_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer acceso-de-prueba"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        google.server().expect(requestTo(GmailMailer.SEND_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer acceso-de-prueba"))
                .andExpect(request -> payload.set(((MockClientHttpRequest) request).getBodyAsString()))
                .andRespond(withSuccess("{\"id\":\"correo-de-prueba\"}", MediaType.APPLICATION_JSON));

        long area = people.addArea("Área de prueba de correo").id();
        long job = people.addJob(area, "Cargo de prueba de correo").id();
        people.save(new Draft(WORKER, "Lucía", "Prueba", RECIPIENT, area, job, null, null, null, null, null), true);
        try (var photo = new ByteArrayOutputStream()) {
            ImageIO.write(new BufferedImage(180, 180, BufferedImage.TYPE_INT_RGB), "png", photo);
            people.upload(WORKER, photo.toByteArray(), true);
        }

        var first = invitations.issue(WORKER, false);
        assertThat(first.estado()).isEqualTo("ERROR");
        assertThat(first.mensaje()).contains("límite de envío");

        var start = new CountDownLatch(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> retryAtTheSameTime(start));
            var b = pool.submit(() -> retryAtTheSameTime(start));
            assertThat(List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("ENVIADO", "CORREO_NO_PENDIENTE");
        } finally {
            pool.shutdownNow();
        }
        google.server().verify();

        String raw = JsonMapper.builder().build().readTree(payload.get()).path("raw").asText();
        byte[] bytes = Base64.getUrlDecoder().decode(raw);
        var message = new MimeMessage(Session.getInstance(new Properties()), new ByteArrayInputStream(bytes));
        assertThat(((InternetAddress) message.getFrom()[0]).getAddress()).isEqualTo(SENDER);
        assertThat(((InternetAddress) message.getAllRecipients()[0]).getAddress()).isEqualTo(RECIPIENT);
        assertThat(message.getSubject()).isEqualTo("Activa tu cuenta en Asistencia QR");

        var parts = (MimeMultipart) message.getContent();
        assertThat(parts.getCount()).isEqualTo(2);
        String body = (String) parts.getBodyPart(0).getContent();
        assertThat(body).contains("vence 24 horas", "Descarga Asistencia QR para Android.", APK_RELEASE_URL);
        String link = body.lines().filter(line -> line.startsWith(BASE_URL + "/activar#")).findFirst().orElseThrow();
        var card = parts.getBodyPart(1);
        assertThat(card.getFileName()).isEqualTo("carne-de-trabajador.pdf");
        assertThat(card.isMimeType("application/pdf")).isTrue();
        try (var pdf = card.getInputStream()) {
            byte[] attachment = pdf.readAllBytes();
            assertThat(new String(attachment, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
            assertThat(attachment).isEqualTo(people.card(WORKER).pdf());
        }
        assertThat(people.worker(WORKER).activada()).isFalse();
        access.activate(URI.create(link).getFragment(), "480639", "480639");
        assertThat(people.worker(WORKER).activada()).isTrue();
    }

    private String retryAtTheSameTime(CountDownLatch start) throws InterruptedException {
        start.countDown();
        if (!start.await(3, TimeUnit.SECONDS)) throw new AssertionError("El segundo reintento no inició.");
        try {
            return invitations.retry(WORKER).estado();
        } catch (RuleViolation failure) {
            return failure.code();
        }
    }

    private record GoogleFixture(InvitationMailer mailer, MockRestServiceServer server) {}

    @TestConfiguration(proxyBeanMethods = false)
    static class GoogleTestConfiguration {
        @Bean
        GoogleFixture google(Clock clock) {
            var builder = RestClient.builder();
            var server = MockRestServiceServer.bindTo(builder).build();
            var mailer = new GmailMailer(SENDER, "cliente-de-prueba", "secreto-de-prueba", "renovacion-prueba",
                    clock, builder.build());
            return new GoogleFixture(mailer, server);
        }

        @Bean
        @Primary
        InvitationMailer testGmail(GoogleFixture google) {
            return google.mailer();
        }
    }
}
