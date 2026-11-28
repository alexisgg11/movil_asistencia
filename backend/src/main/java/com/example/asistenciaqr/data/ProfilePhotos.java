package com.example.asistenciaqr.data;

import com.example.asistenciaqr.domain.RuleViolation;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import static com.example.asistenciaqr.domain.RuleViolation.Kind.INVALID;
import static com.example.asistenciaqr.domain.RuleViolation.Kind.NOT_FOUND;

@Component
public class ProfilePhotos {
    private final Path root;

    public ProfilePhotos(@Value("${PROFILE_STORAGE_PATH:storage/perfiles}") String root) {
        this.root = Path.of(root).toAbsolutePath().normalize();
    }

    public byte[] normalize(byte[] bytes) {
        if (bytes.length == 0 || bytes.length > 5 * 1024 * 1024) throw invalid();
        BufferedImage original = readInput(bytes);
        double scale = Math.min(1, 800.0 / Math.max(original.getWidth(), original.getHeight()));
        BufferedImage resized = new BufferedImage((int) Math.max(1, original.getWidth() * scale),
                (int) Math.max(1, original.getHeight() * scale), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = resized.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(original, 0, 0, resized.getWidth(), resized.getHeight(), null);
        } finally {
            graphics.dispose();
        }
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (!ImageIO.write(resized, "jpeg", output)) throw new IOException("JPEG");
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo preparar la foto de perfil.", ex);
        }
    }

    public byte[] readLegacy(UUID id) {
        Path file = root.resolve(id + ".jpg");
        try {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                throw new RuleViolation(NOT_FOUND, "FOTO_NO_ENCONTRADA", "La foto anterior no está disponible.");
            }
            if (Files.size(file) > 5 * 1024 * 1024) throw invalid();
            return Files.readAllBytes(file);
        } catch (java.nio.file.NoSuchFileException ex) {
            throw new RuleViolation(NOT_FOUND, "FOTO_NO_ENCONTRADA", "La foto de perfil no está disponible.");
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo abrir la foto de perfil.", ex);
        }
    }

    private static BufferedImage readInput(byte[] bytes) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) throw invalid();
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw invalid();
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 64 || height < 64 || (long) width * height > 24_000_000) throw invalid();
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException ex) {
            throw invalid();
        }
    }

    private static RuleViolation invalid() {
        return new RuleViolation(INVALID, "FOTO_INVALIDA", "Selecciona una imagen JPG o PNG de hasta 5 MB.");
    }
}
