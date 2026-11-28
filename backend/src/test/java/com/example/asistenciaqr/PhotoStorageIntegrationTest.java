package com.example.asistenciaqr;

import com.example.asistenciaqr.application.LaborPeople;
import com.example.asistenciaqr.application.LegacyPhotoImport;
import com.example.asistenciaqr.data.JdbcWorkers;
import com.example.asistenciaqr.data.ProfilePhotos;
import com.example.asistenciaqr.domain.LaborModels.Draft;
import com.example.asistenciaqr.domain.RuleViolation;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnabledIfEnvironmentVariable(named = "QR_PHOTO_TEST_DB_URL", matches = "jdbc:postgresql:.*")
class PhotoStorageIntegrationTest {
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
    }

    @Test
    void storesNewPhotosAndImportsLegacyFilesIntoPostgresql() throws Exception {
        String dni = "90000501";
        Path root = Path.of(System.getenv("QR_PHOTO_TEST_STORAGE"));
        long area = people.addArea("Área de prueba de fotos").id();
        long role = people.addJob(area, "Cargo de prueba de fotos").id();
        people.save(new Draft(dni, "Trabajador", "De prueba", null, "fotos@example.com",
                area, role, null, null, null, null), true);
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
}
