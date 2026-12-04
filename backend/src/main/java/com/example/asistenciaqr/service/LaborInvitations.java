package com.example.asistenciaqr.service;

import com.example.asistenciaqr.error.RuleViolation;
import com.example.asistenciaqr.integration.mail.InvitationMailer.DeliveryFailure;
import com.example.asistenciaqr.integration.mail.InvitationMailer.InvitationEmail;
import com.example.asistenciaqr.integration.mail.InvitationMailer;
import com.example.asistenciaqr.model.labor.CredentialModels.Card;
import com.example.asistenciaqr.model.labor.CredentialModels.Delivery;
import com.example.asistenciaqr.model.labor.PeopleModels.Worker;
import com.example.asistenciaqr.repository.jdbc.JdbcCredentials;
import com.example.asistenciaqr.repository.jdbc.JdbcWorkers;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import static com.example.asistenciaqr.error.RuleViolation.Kind.CONFLICT;
import static com.example.asistenciaqr.error.RuleViolation.Kind.INVALID;

@Service
public class LaborInvitations {
    private static final Logger log = LoggerFactory.getLogger(LaborInvitations.class);
    private final JdbcWorkers workers;
    private final LaborPeople people;
    private final JdbcCredentials data;
    private final LaborSettings settings;
    private final Optional<InvitationMailer> mailer;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public LaborInvitations(JdbcWorkers workers, LaborPeople people, JdbcCredentials data, LaborSettings settings,
                           Optional<InvitationMailer> mailer, TransactionTemplate transactions, Clock clock) {
        this.workers = workers;
        this.people = people;
        this.data = data;
        this.settings = settings;
        this.mailer = mailer;
        this.transactions = transactions;
        this.clock = clock;
    }

    public Delivery issue(String dni, boolean reset) {
        InvitationMailer transport = settings.preview() ? null : requireMailer();
        settings.validateDelivery();
        Prepared result = transactions.execute(status -> prepare(dni, reset));
        if (transport == null) {
            return new Delivery("VISTA_PREVIA", result.expiry(), settings.activationUrl(result.token()), null);
        }
        return deliver(result.id(), transport);
    }

    public Delivery retry(String dni) {
        UUID id = data.latestMail(dni).orElseThrow(() ->
                new RuleViolation(CONFLICT, "CORREO_NO_PENDIENTE", "Emite una invitación para enviar un correo."));
        InvitationMailer transport = requireMailer();
        settings.validateDelivery();
        return deliver(id, transport);
    }

    private InvitationMailer requireMailer() {
        InvitationMailer transport = mailer.orElseThrow(() ->
                new RuleViolation(CONFLICT, "ACTIVACION_NO_CONFIGURADA", "Configura el envío de invitaciones."));
        transport.validateConfiguration();
        return transport;
    }

    private Prepared prepare(String dni, boolean reset) {
        workers.lock(dni);
        Worker worker = people.worker(dni);
        if (!worker.activa() || worker.correo() == null) {
            throw new RuleViolation(INVALID, "INVITACION_INVALIDA", "Se requiere una ficha activa con correo.");
        }
        if (worker.activada() != reset) {
            throw new RuleViolation(CONFLICT, "INVITACION_INVALIDA",
                    reset ? "La cuenta todavía debe activarse." : "La cuenta está activa. Usa Restablecer clave.");
        }
        Card card = reset ? null : people.issueCard(dni, false);
        Instant now = clock.instant();
        Instant expiry = now.plus(Duration.ofHours(24));
        String token = OpaqueTokens.create();
        UUID id = UUID.randomUUID();
        data.revokeInvitations(dni, now);
        data.invite(id, dni, worker.correo(), OpaqueTokens.digest(token), reset, now, expiry,
                card == null ? null : card.id(), settings.preview() ? null : settings.seal(token),
                settings.preview() ? "VISTA_PREVIA" : "EN_COLA");
        return new Prepared(id, token, expiry);
    }

    private Delivery deliver(UUID id, InvitationMailer transport) {
        return transactions.execute(status -> deliverLocked(id, transport));
    }

    private Delivery deliverLocked(UUID id, InvitationMailer transport) {
        var job = data.lockMail(id, clock.instant()).orElseThrow(() ->
                new RuleViolation(CONFLICT, "CORREO_NO_PENDIENTE", "No hay un correo pendiente y vigente."));
        String error = null;
        try {
            String link = settings.activationUrl(settings.open(job.tokenProtegido()));
            transport.send(new InvitationEmail(id, job.correo(), link, settings.apkReleaseUrl(), job.pdf()));
        } catch (DeliveryFailure ex) {
            error = ex.getMessage();
            log.warn("No se completó el envío de la invitación {}. Estado de {}: {}", id, transport.name(), ex.status());
        } catch (RuntimeException ex) {
            error = "No se pudo preparar el correo de activación.";
            log.warn("No se pudo preparar el correo de la invitación {}.", id);
        }
        return new Delivery(data.updateMail(id, error == null, clock.instant()), job.venceEn(), null, error);
    }

    private record Prepared(UUID id, String token, Instant expiry) {}
}
