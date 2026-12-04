package com.example.asistenciaqr;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "QR_TEST_DB_URL", matches = "jdbc:postgresql:.*")
class AttendanceIntegrationTest {
    private static final Instant START = Instant.parse("2026-11-28T03:00:00Z");
    private static final AtomicReference<Instant> CURRENT = new AtomicReference<>(START);
    private static final String ADMIN = "99000101";
    private static final String PRESENT = "01000101";
    private static final String ABSENT = "02000102";
    private static final String LATE_ACCOUNT = "03000103";
    private static final String PASSWORD = "Fixture-QR-12345";
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("QR_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("QR_TEST_DB_USER"));
        registry.add("spring.datasource.password", () -> System.getenv("QR_TEST_DB_PASSWORD"));
        registry.add("server.address", () -> "127.0.0.1");
        registry.add("ADMIN_DNI", () -> ADMIN);
        registry.add("ADMIN_NAME", () -> "Administración de prueba");
        registry.add("ADMIN_PASSWORD", () -> PASSWORD);
    }

    @Test
    void validatesRotatingPersonalQrAndExportsTheOriginalRoster() throws Exception {
        send("GET", "/salud", null, null, 200);
        send("GET", "/admin/panel", null, null, 401);
        send("POST", "/acceso", null, credentials(ADMIN, "incorrecta"), 401);
        String admin = login(ADMIN);
        send("POST", "/admin/jornadas", admin, jornada("Sin convocados"), 409);
        createPerson(admin, PRESENT, "Camila Prueba");
        createPerson(admin, ABSENT, "Diego Prueba");
        send("POST", "/admin/personas", admin, person(PRESENT, "Duplicado"), 409);
        String present = login(PRESENT);
        String absent = login(ABSENT);
        send("GET", "/admin/panel", present, null, 403);
        send("POST", "/asistencias/mi-qr", null, null, 401);
        send("POST", "/asistencias/mi-qr", admin, null, 403);
        JsonNode issued = issueQr(present);
        String qr = issued.path("codigo").asText();
        assertThat(issued.path("vigenciaMillis").asLong()).isEqualTo(30_000);
        assertThat(Instant.parse(issued.path("venceEn").asText())).isEqualTo(START.plusSeconds(30));
        String absentQr = personalQr(absent);
        assertThat(qr).startsWith("asistencia-qr:persona:v2:").isNotEqualTo(absentQr);
        assertThat(personalQr(present)).isNotEqualTo(qr);

        JsonNode opened = json.readTree(send("POST", "/admin/jornadas", admin, jornada("Turno de prueba"), 201).body());
        long id = opened.path("jornada").path("id").asLong();
        String jornadaPath = "/admin/jornadas/" + id;
        String markPath = jornadaPath + "/asistencias";
        assertThat(opened.path("jornada").path("fecha").asText()).isEqualTo("2026-11-27");
        assertThat(opened.path("esperadas").asInt()).isEqualTo(2);
        send("POST", "/admin/jornadas", admin, jornada("Segundo turno"), 409);
        send("GET", jornadaPath + "/reporte", admin, null, 404);

        send("POST", markPath, present, scan(qr), 403);
        send("POST", markPath, admin, scan("asistencia-qr:persona:v1:00000000-0000-0000-0000-000000000000"), 400);
        send("POST", markPath, admin, scan("asistencia-qr:persona:v2:ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopq"), 409);
        createPerson(admin, LATE_ACCOUNT, "Cuenta posterior");
        send("POST", markPath, admin, scan(personalQr(login(LATE_ACCOUNT))), 403);

        var request = request("POST", markPath, admin, scan(qr));
        var first = client.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
        var second = client.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
        var firstResponse = first.get();
        var secondResponse = second.get();
        assertThat(firstResponse.statusCode()).isEqualTo(200);
        assertThat(secondResponse.statusCode()).isEqualTo(200);
        JsonNode firstMark = json.readTree(firstResponse.body());
        JsonNode secondMark = json.readTree(secondResponse.body());
        assertThat(firstMark.path("yaRegistrada").asBoolean()).isNotEqualTo(secondMark.path("yaRegistrada").asBoolean());
        assertThat(firstMark.path("asistencia")).isEqualTo(secondMark.path("asistencia"));
        assertThat(firstMark.path("persona").path("dni").asText()).isEqualTo(PRESENT);
        assertThat(firstMark.path("persona").path("nombre").asText()).isEqualTo("Camila Prueba");
        assertThat(json.readTree(send("GET", "/asistencias/mias", present, null, 200).body()).size()).isEqualTo(1);
        assertThat(json.readTree(send("GET", "/asistencias/mias", absent, null, 200).body()).size()).isZero();

        send("PUT", "/admin/personas/" + ABSENT + "/estado", admin, "{\"activa\":false}", 200);
        send("GET", "/asistencias/mias", absent, null, 401);
        send("POST", "/asistencias/mi-qr", absent, null, 401);
        send("POST", markPath, admin, scan(absentQr), 409);
        JsonNode panel = json.readTree(send("GET", "/admin/panel?fecha=2026-11-27", admin, null, 200).body());
        assertThat(panel.path("personasActivas").asInt()).isEqualTo(2);
        assertThat(panel.path("semana").size()).isEqualTo(7);
        assertThat(panel.path("semana").get(6).path("esperadas").asInt()).isEqualTo(2);
        assertThat(panel.path("semana").get(6).path("registradas").asInt()).isEqualTo(1);

        CURRENT.set(START.plusSeconds(29));
        JsonNode repeated = json.readTree(send("POST", markPath, admin, scan(qr), 200).body());
        assertThat(repeated.path("yaRegistrada").asBoolean()).isTrue();
        CURRENT.set(START.plusSeconds(30));
        JsonNode expired = json.readTree(send("POST", markPath, admin, scan(qr), 409).body());
        assertThat(expired.path("codigo").asText()).isEqualTo("QR_VENCIDO");
        String renewedQr = personalQr(present);
        assertThat(renewedQr).isNotEqualTo(qr);
        JsonNode renewedMark = json.readTree(send("POST", markPath, admin, scan(renewedQr), 200).body());
        assertThat(renewedMark.path("asistencia")).isEqualTo(firstMark.path("asistencia"));

        CURRENT.set(START.plusSeconds(121));
        send("GET", "/admin/jornadas/activa", admin, null, 204);
        String nextQr = personalQr(present);
        JsonNode closed = json.readTree(send("POST", markPath, admin, scan(nextQr), 409).body());
        assertThat(closed.path("codigo").asText()).isEqualTo("JORNADA_CERRADA");
        await().atMost(Duration.ofSeconds(12)).untilAsserted(() -> send("GET", jornadaPath + "/reporte", admin, null, 200));
        byte[] xlsx = send("GET", jornadaPath + "/reporte", admin, null, 200).body();
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            var totals = workbook.getSheet("Resumen").getRow(1);
            assertThat(totals.getCell(3).getNumericCellValue()).isEqualTo(2);
            assertThat(totals.getCell(4).getNumericCellValue()).isEqualTo(1);
            assertThat(totals.getCell(5).getNumericCellValue()).isEqualTo(1);
            assertThat(totals.getCell(6).getNumericCellValue()).isEqualTo(0.5);
            var attendance = workbook.getSheet("Asistencias");
            assertThat(attendance.getRow(1).getCell(0).getStringCellValue()).isEqualTo(PRESENT);
            assertThat(attendance.getRow(1).getCell(2).getStringCellValue()).isEqualTo("Presente");
            assertThat(attendance.getRow(2).getCell(2).getStringCellValue()).isEqualTo("Ausente");
        }

        send("POST", jornadaPath + "/cierre", admin, null, 204);
        assertThat(send("GET", jornadaPath + "/reporte", admin, null, 200).body()).isEqualTo(xlsx);
        JsonNode next = json.readTree(send("POST", "/admin/jornadas", admin, jornada("Cierre manual"), 201).body());
        String nextPath = "/admin/jornadas/" + next.path("jornada").path("id").asLong();
        JsonNode nextMark = json.readTree(send("POST", nextPath + "/asistencias", admin, scan(nextQr), 200).body());
        assertThat(nextMark.path("yaRegistrada").asBoolean()).isFalse();
        send("POST", nextPath + "/cierre", admin, null, 204);
        send("GET", nextPath + "/reporte", admin, null, 200);
        JsonNode last = json.readTree(send("POST", "/admin/jornadas", admin, jornada("Otra jornada"), 201).body());
        String lastPath = "/admin/jornadas/" + last.path("jornada").path("id").asLong();
        JsonNode used = json.readTree(send("POST", lastPath + "/asistencias", admin, scan(nextQr), 409).body());
        assertThat(used.path("codigo").asText()).isEqualTo("QR_YA_USADO");
        String revokedQr = personalQr(present);
        send("DELETE", "/acceso", present, null, 204);
        send("GET", "/asistencias/mias", present, null, 401);
        send("POST", lastPath + "/asistencias", admin, scan(revokedQr), 409);
        send("POST", lastPath + "/cierre", admin, null, 204);
    }

    private void createPerson(String token, String dni, String name) throws Exception {
        send("POST", "/admin/personas", token, person(dni, name), 201);
    }

    private String login(String dni) throws Exception {
        return json.readTree(send("POST", "/acceso", null, credentials(dni, PASSWORD), 200).body())
                .path("token").asText();
    }

    private String personalQr(String person) throws Exception {
        return issueQr(person).path("codigo").asText();
    }

    private JsonNode issueQr(String person) throws Exception {
        return json.readTree(send("POST", "/asistencias/mi-qr", person, null, 200).body());
    }

    private String credentials(String dni, String password) {
        return json.createObjectNode().put("dni", dni).put("password", password).toString();
    }

    private String person(String dni, String name) {
        return json.createObjectNode().put("dni", dni).put("nombre", name).put("password", PASSWORD).toString();
    }

    private String jornada(String name) {
        return json.createObjectNode().put("nombre", name).put("minutos", 2).toString();
    }

    private String scan(String code) {
        return json.createObjectNode().put("codigo", code).toString();
    }

    private HttpRequest request(String method, String path, String token, String body) {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path))
                .timeout(Duration.ofSeconds(8));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) builder.header("Content-Type", "application/json");
        return builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build();
    }

    private HttpResponse<byte[]> send(String method, String path, String token, String body, int expected) throws Exception {
        var response = client.send(request(method, path, token, body), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(response.statusCode()).as("%s %s", method, path).isEqualTo(expected);
        return response;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestTime {
        @Bean
        @Primary
        Clock adjustableClock() {
            return new Clock() {
                @Override public ZoneId getZone() { return ZoneOffset.UTC; }
                @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant(), zone); }
                @Override public Instant instant() { return CURRENT.get(); }
            };
        }
    }
}
