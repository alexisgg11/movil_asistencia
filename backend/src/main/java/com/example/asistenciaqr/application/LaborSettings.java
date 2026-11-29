package com.example.asistenciaqr.application;

import com.example.asistenciaqr.domain.RuleViolation;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import static com.example.asistenciaqr.domain.RuleViolation.Kind.CONFLICT;

@Component
public class LaborSettings {
    private final String secret;
    private final String base;
    private final String mode;
    private final String apkRelease;
    private final SecureRandom random = new SecureRandom();

    public LaborSettings(@Value("${LABOR_SECRET:}") String secret,
                         @Value("${PUBLIC_BASE_URL:}") String base,
                         @Value("${MAIL_MODE:disabled}") String mode,
                         @Value("${asistencia.apk-release-url}") String apkRelease) {
        this.secret = secret;
        this.base = base.strip().replaceAll("/+$", "");
        this.mode = mode;
        this.apkRelease = apkRelease.strip();
    }

    boolean preview() { return mode.equals("preview"); }

    void validateDelivery() {
        activationUrl(OpaqueTokens.create());
        apkReleaseUrl();
        key();
    }

    String apkReleaseUrl() {
        try {
            URI url = URI.create(apkRelease);
            if (!"https".equalsIgnoreCase(url.getScheme()) || url.getHost() == null || url.getRawUserInfo() != null) {
                throw unavailable("Configura una URL HTTPS válida para descargar la app.");
            }
            return url.toASCIIString();
        } catch (IllegalArgumentException ex) {
            throw unavailable("Configura una URL HTTPS válida para descargar la app.");
        }
    }

    String activationUrl(String token) {
        try {
            URI url = URI.create(base);
            boolean loopback = List.of("localhost", "127.0.0.1", "10.0.2.2").contains(
                    url.getHost() == null ? "" : url.getHost());
            if (url.getRawUserInfo() != null || url.getRawQuery() != null || url.getRawFragment() != null
                    || url.getHost() == null || (preview() && !loopback)
                    || !("https".equals(url.getScheme()) || (preview() && "http".equals(url.getScheme())))) {
                throw unavailable("Configura una URL de activación válida.");
            }
            return base + "/activar#" + token;
        } catch (IllegalArgumentException ex) {
            throw unavailable("Configura una URL de activación válida.");
        }
    }

    String protectPin(String pin) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key(), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(("pin:" + pin).getBytes(StandardCharsets.US_ASCII)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("No se pudo proteger la clave.", ex);
        }
    }

    byte[] seal(String token) {
        byte[] nonce = new byte[12];
        random.nextBytes(nonce);
        byte[] encrypted = crypt(Cipher.ENCRYPT_MODE, nonce, token.getBytes(StandardCharsets.US_ASCII));
        return java.nio.ByteBuffer.allocate(nonce.length + encrypted.length).put(nonce).put(encrypted).array();
    }

    String open(byte[] envelope) {
        byte[] nonce = java.util.Arrays.copyOf(envelope, 12);
        byte[] payload = java.util.Arrays.copyOfRange(envelope, 12, envelope.length);
        return new String(crypt(Cipher.DECRYPT_MODE, nonce, payload), StandardCharsets.US_ASCII);
    }

    private byte[] crypt(int mode, byte[] nonce, byte[] data) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, new SecretKeySpec(key(), "AES"), new GCMParameterSpec(128, nonce));
            return cipher.doFinal(data);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("No se pudo procesar la invitación.", ex);
        }
    }

    private byte[] key() {
        try {
            byte[] raw = Base64.getDecoder().decode(secret);
            if (raw.length == 32) return raw;
        } catch (IllegalArgumentException ex) {
            // La configuración se explica sin exponer el valor.
        }
        throw unavailable("Falta configurar LABOR_SECRET en el backend.");
    }

    private static RuleViolation unavailable(String message) {
        return new RuleViolation(CONFLICT, "ACTIVACION_NO_CONFIGURADA", message);
    }
}
