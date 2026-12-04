package com.example.asistenciaqr.model.labor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class CredentialModels {
    private CredentialModels() {}

    public record Format(short id, float anchoMm, float altoMm, String marca) {}

    public record Card(UUID id, String dni, UUID foto, UUID fotoPdf, byte[] pdf, Instant revocadoEn) {}

    public record Invitation(UUID id, String dni, String correo, Instant venceEn, Instant utilizadaEn,
                             Instant revocadaEn, boolean restablecimiento) {}

    public record MailJob(UUID id, String correo, byte[] tokenProtegido, byte[] pdf, Instant venceEn) {}

    public record Delivery(String estado, Instant venceEn, String enlaceDePrueba, String mensaje) {}

    public record Link(String dni, Instant venceEn, String ip) {}

    public record MobileCode(String dni, Instant venceEn, Instant usadoEn, String ip) {}

    public record Login(String dni, String nombre, String rol, String token, Instant venceEn,
                        List<String> permisos, String vinculoQr) {}
}
