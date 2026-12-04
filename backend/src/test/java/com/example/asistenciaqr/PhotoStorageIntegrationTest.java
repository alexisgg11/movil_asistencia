package com.example.asistenciaqr;

import com.example.asistenciaqr.error.RuleViolation;
import com.example.asistenciaqr.model.labor.PeopleModels.Draft;
import com.example.asistenciaqr.model.labor.PeopleModels.Worker;
import com.example.asistenciaqr.repository.jdbc.JdbcWorkers;
import com.example.asistenciaqr.service.LaborAccess;
import com.example.asistenciaqr.service.LaborPeople;
import com.example.asistenciaqr.service.LegacyPhotoImport;
import com.example.asistenciaqr.storage.ProfilePhotos;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "QR_PHOTO_TEST_DB_URL", matches = "jdbc:postgresql:.*")
class PhotoStorageIntegrationTest {
    private static final String ADMIN_DNI = "99000502";
    private static final String ADMIN_PASSWORD = "Prueba-de-documentos-123";

    @LocalServerPort int port;
    @Autowired LaborAccess access;
    @Autowired LaborPeople people;
    @Autowired JdbcWorkers workers;
    @Autowired ProfilePhotos photos;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transactions;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("QR_PHOTO_TEST_DB_URL"));
        properties.add("spring.datasource.username", () -> System.getenv("QR_PHOTO_TEST_DB_USER"));
        properties.add("spring.datasource.password", () -> System.getenv("QR_PHOTO_TEST_DB_PASSWORD"));
        properties.add("PROFILE_STORAGE_PATH", () -> System.getenv("QR_PHOTO_TEST_STORAGE"));
        properties.add("server.address", () -> "127.0.0.1");
        properties.add("ADMIN_DNI", () -> ADMIN_DNI);
        properties.add("ADMIN_NAME", () -> "Administración de prueba");
        properties.add("ADMIN_PASSWORD", () -> ADMIN_PASSWORD);
    }

    @Test
    void storesNewPhotosAndImportsLegacyFilesIntoPostgresql() throws Exception {
        String dni = "90000501";
        Path root = Path.of(System.getenv("QR_PHOTO_TEST_STORAGE"));
        long area = people.addArea("Área de prueba de fotos").id();
        long role = people.addJob(area, "Cargo de prueba de fotos").id();
        people.save(new Draft(dni, "Trabajador", "De prueba", "fotos@example.com",
                area, role, null, null, null, null, null), true);
        byte[] input;
        try (var buffer = new ByteArrayOutputStream()) {
            ImageIO.write(new BufferedImage(1000, 740, BufferedImage.TYPE_INT_RGB), "png", buffer);
            input = buffer.toByteArray();
        }

        var record = people.upload(dni, input, true);
        var id = record.fotoOficial();
        assertThat(record.foto()).isEqualTo(id);
        assertThat(root.resolve(id + ".jpg")).doesNotExist();
        assertThatThrownBy(() -> people.photo("90000502", id)).isInstanceOf(RuleViolation.class);
        assertThatThrownBy(() -> people.upload(dni, new byte[] { 1, 2, 3 }, true)).isInstanceOf(RuleViolation.class);
        byte[] stored = workers.photoBytes(id).orElseThrow();
        assertThat(people.photo(dni, id)).isEqualTo(stored);
        assertThat(ImageIO.read(new ByteArrayInputStream(stored)).getWidth()).isEqualTo(800);

        Files.createDirectories(root);
        Path legacy = root.resolve(id + ".jpg");
        Files.write(legacy, stored);
        try {
            jdbc.update("UPDATE asistencia_qr.foto_perfil SET jpeg=NULL WHERE id=?", id);
            assertThat(people.photo(dni, id)).isEqualTo(stored);
            transactions.executeWithoutResult(tx ->
                    new LegacyPhotoImport(workers, photos).run(new DefaultApplicationArguments()));
            assertThat(workers.legacyPhotoIds()).isEmpty();
        } finally {
            Files.deleteIfExists(legacy);
        }
        var restored = people.photo(dni, id);
        assertThat(ImageIO.read(new ByteArrayInputStream(restored)).getWidth()).isEqualTo(800);
        assertThat(new String(people.issueCard(dni, false).pdf(), 0, 5, StandardCharsets.US_ASCII))
                .isEqualTo("%PDF-");
    }

    @Test
    void usesTheLatestProfilePhotoForThePdfAndKeepsTheOfficialPhotoForTheReader() throws Exception {
        String dni = "90000502";
        long area = people.addArea("Operaciones de prueba").id();
        long role = people.addJob(area, "Auxiliar de prueba").id();
        people.save(new Draft(dni, "Valeria", "De prueba", "carne@example.test",
                area, role, null, null, null, null, null), true);
        people.upload(dni, photo(Color.RED, 240, 120), true);
        var issued = people.issueCard(dni, false);
        assertThat(portraitColor(issued.pdf()).getRed()).isGreaterThan(240);
        String qr = readQr(issued.pdf());
        String hash = jdbc.queryForObject("SELECT token_hash FROM asistencia_qr.carne WHERE id=?",
                String.class, issued.id());
        String admin = access.login(ADMIN_DNI, ADMIN_PASSWORD, null, "127.0.0.1").token();

        var upload = new LinkedMultiValueMap<String, Object>();
        upload.add("imagen", new ByteArrayResource(photo(Color.BLUE, 120, 240)) {
            @Override public String getFilename() { return "foto.png"; }
        });
        var worker = client().post().uri("/api/laboral/personas/{dni}/foto", dni)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(upload).retrieve().body(Worker.class);
        var newPhoto = worker.fotoOficial();
        var activePhoto = jdbc.queryForObject("SELECT foto_id FROM asistencia_qr.carne WHERE id=?",
                UUID.class, issued.id());
        assertThat(activePhoto).isEqualTo(newPhoto);
        var savedPdf = jdbc.queryForObject("SELECT pdf FROM asistencia_qr.carne WHERE id=?", byte[].class, issued.id());
        assertThat(portraitColor(savedPdf).getBlue()).isGreaterThan(240);
        byte[] downloaded = downloadCard(dni, admin);
        assertThat(portraitColor(downloaded).getBlue()).isGreaterThan(240);
        assertThat(readQr(downloaded)).isEqualTo(qr);
        assertThat(jdbc.queryForList("SELECT token_hash FROM asistencia_qr.carne WHERE dni=?",
                String.class, dni)).containsExactly(hash);
        assertThat(jdbc.queryForObject("SELECT foto_id FROM asistencia_qr.carne WHERE id=? AND revocado_en IS NULL",
                UUID.class, issued.id())).isEqualTo(newPhoto);

        var pending = people.upload(dni, photo(Color.GREEN, 140, 140), false).foto();
        byte[] latest = downloadCard(dni, admin);
        assertThat(portraitColor(latest).getGreen()).isGreaterThan(240);
        assertThat(readQr(latest)).isEqualTo(qr);
        assertThat(jdbc.queryForObject("SELECT foto_pdf_id FROM asistencia_qr.carne WHERE id=?",
                UUID.class, issued.id())).isEqualTo(pending);
        assertThat(people.worker(dni).fotoOficial()).isEqualTo(newPhoto);
        assertThat(jdbc.queryForObject("SELECT foto_id FROM asistencia_qr.carne WHERE id=?",
                UUID.class, issued.id())).isEqualTo(newPhoto);

        jdbc.update("UPDATE asistencia_qr.carne SET foto_pdf_id=NULL,pdf=? WHERE id=?", downloaded, issued.id());
        byte[] repaired = downloadCard(dni, admin);
        assertThat(portraitColor(repaired).getGreen()).isGreaterThan(240);
        assertThat(readQr(repaired)).isEqualTo(qr);
        assertThat(jdbc.queryForObject("SELECT foto_pdf_id FROM asistencia_qr.carne WHERE id=?",
                UUID.class, issued.id())).isEqualTo(pending);

        assertThatThrownBy(() -> approvePhoto(dni, admin, newPhoto))
                .isInstanceOf(HttpClientErrorException.Conflict.class);
        approvePhoto(dni, admin, pending);
        byte[] validated = downloadCard(dni, admin);
        assertThat(portraitColor(validated).getGreen()).isGreaterThan(240);
        assertThat(readQr(validated)).isEqualTo(qr);
        assertThat(jdbc.queryForObject("SELECT foto_id FROM asistencia_qr.carne WHERE id=?",
                UUID.class, issued.id())).isEqualTo(pending);

        var latestProfile = people.upload(dni, photo(Color.YELLOW, 240, 120), false).foto();
        var replaced = people.issueCard(dni, true);
        assertThat(portraitColor(replaced.pdf()).getRed()).isGreaterThan(240);
        assertThat(portraitColor(replaced.pdf()).getGreen()).isGreaterThan(240);
        assertThat(replaced.fotoPdf()).isEqualTo(latestProfile);
        assertThat(replaced.foto()).isEqualTo(pending);
        assertThat(readQr(replaced.pdf())).isNotEqualTo(qr);
        var activeCards = jdbc.queryForList("SELECT id FROM asistencia_qr.carne WHERE dni=? AND revocado_en IS NULL",
                UUID.class, dni);
        assertThat(activeCards).containsExactly(replaced.id());
    }

    private RestClient client() {
        return RestClient.create("http://127.0.0.1:" + port);
    }

    private void approvePhoto(String dni, String token, UUID photo) {
        client().put().uri("/api/laboral/personas/{dni}/foto-oficial", dni)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("foto", photo))
                .retrieve().toBodilessEntity();
    }

    private byte[] downloadCard(String dni, String token) {
        return client().get()
                .uri("/api/laboral/personas/{dni}/carne.pdf", dni)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve().body(byte[].class);
    }

    private static byte[] photo(Color color, int width, int height) throws IOException {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            graphics.setColor(color);
            graphics.fillRect(0, 0, width, height);
        } finally {
            graphics.dispose();
        }
        try (var bytes = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", bytes);
            return bytes.toByteArray();
        }
    }

    private static Color portraitColor(byte[] pdf) throws IOException {
        try (var document = Loader.loadPDF(pdf)) {
            var image = new PDFRenderer(document).renderImageWithDPI(0, 144);
            int centerY = Math.round(image.getHeight() * .389f - image.getWidth() * .179f);
            return new Color(image.getRGB(image.getWidth() / 2, centerY));
        }
    }

    private static String readQr(byte[] pdf) throws IOException, ReaderException {
        try (var document = Loader.loadPDF(pdf)) {
            var image = new PDFRenderer(document).renderImageWithDPI(0, 240);
            int width = image.getWidth();
            int height = image.getHeight();
            int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
            var source = new RGBLuminanceSource(width, height, pixels);
            return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText();
        }
    }
}
