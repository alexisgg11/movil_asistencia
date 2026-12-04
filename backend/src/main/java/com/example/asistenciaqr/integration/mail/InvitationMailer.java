package com.example.asistenciaqr.integration.mail;

import java.util.UUID;

public interface InvitationMailer {
    String name();

    void validateConfiguration();

    void send(InvitationEmail email);

    record InvitationEmail(UUID id, String recipient, String link, String apkReleaseUrl, byte[] card) {
        public static final String SUBJECT = "Activa tu cuenta en Asistencia QR";
        public static final String CARD_FILENAME = "carne-de-trabajador.pdf";

        public String body() {
            return "Abre este enlace para elegir y confirmar tu clave de seis dígitos.\n\n" + link
                    + "\n\nEl enlace es de un solo uso y vence 24 horas después de emitirse."
                    + "\n\nDescarga Asistencia QR para Android.\n" + apkReleaseUrl
                    + (card == null ? "" : "\n\nAdjuntamos tu carné para marcar asistencia.");
        }
    }

    final class DeliveryFailure extends RuntimeException {
        private final int status;

        public DeliveryFailure(int status, String message) {
            super(message);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }
}
