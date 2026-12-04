package com.example.asistenciaqr.service;

import com.example.asistenciaqr.error.RuleViolation;
import com.example.asistenciaqr.model.labor.CredentialModels.Invitation;
import com.example.asistenciaqr.model.labor.CredentialModels.Login;
import com.example.asistenciaqr.model.labor.PeopleModels.Worker;
import com.example.asistenciaqr.model.legacy.AccessModels.Account;
import com.example.asistenciaqr.model.legacy.AccessModels.Session;
import com.example.asistenciaqr.repository.AccessStore;
import com.example.asistenciaqr.repository.jdbc.JdbcCredentials;
import com.example.asistenciaqr.repository.jdbc.JdbcWorkers;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.example.asistenciaqr.error.RuleViolation.Kind.CONFLICT;
import static com.example.asistenciaqr.error.RuleViolation.Kind.FORBIDDEN;
import static com.example.asistenciaqr.error.RuleViolation.Kind.INVALID;
import static com.example.asistenciaqr.error.RuleViolation.Kind.UNAUTHENTICATED;

@Service
public class LaborAccess {
    public static final String CELULAR = "asistencia-qr:movil:v3:";
    public static final String CARNE = "asistencia-qr:carne:v1:";
    public static final String PEOPLE = "PERSONAS";
    public static final String SCANNER = "MARCACION";
    public static final String PERSONAL = "MIS_ASISTENCIAS";
    public static final String REPORTS = "REPORTES";

    private final AccessService access;
    private final AccessStore accounts;
    private final JdbcWorkers workers;
    private final JdbcCredentials data;
    private final LaborSettings settings;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final AtomicReference<Instant> nextCleanup = new AtomicReference<>(Instant.EPOCH);

    public LaborAccess(AccessService access, AccessStore accounts, JdbcWorkers workers, JdbcCredentials data,
                       LaborSettings settings, Clock clock) {
        this.access = access;
        this.accounts = accounts;
        this.workers = workers;
        this.data = data;
        this.settings = settings;
        this.clock = clock;
    }

    @Transactional(noRollbackFor = RuleViolation.class)
    public Login login(String dni, String supplied, String previous, String ip) {
        Instant now = clock.instant();
        String accountLimit = OpaqueTokens.digest("account:" + dni);
        Instant reset = now.plus(Duration.ofMinutes(15));
        if (data.attempt(OpaqueTokens.digest("network:" + ip), now, reset) > 100
                || data.attempt(accountLimit, now, reset) > 8) {
            throw new RuleViolation(CONFLICT, "LIMITE_DE_ACCESO", "Demasiados intentos. Vuelve a intentar en unos minutos.");
        }
        workers.lock(dni);
        Account account = accounts.findAccount(dni).orElse(null);
        Worker worker = workers.find(dni).orElse(null);
        boolean activated = worker != null && worker.activada();
        if (activated && !supplied.matches("[0-9]{6}")) throw invalidLogin();
        String password = activated ? settings.protectPin(supplied) : supplied;
        if (!PasswordHash.matches(password, account == null ? null : account.passwordHash())
                || account == null || !account.activa()) throw invalidLogin();
        if (worker != null && !activated) {
            throw new RuleViolation(CONFLICT, "ACTIVACION_PENDIENTE", "Activa tu cuenta con la invitación de administración.");
        }
        List<String> permissions = workers.permissions(dni);
        Session session = access.createSession(account);
        String binding = null;
        if (activated && permissions.contains(PERSONAL)) {
            if (previous != null && OpaqueTokens.isValid(previous)) data.revokeLink(OpaqueTokens.digest(previous), dni);
            binding = OpaqueTokens.create();
            data.remember(OpaqueTokens.digest(binding), dni, now.plus(Duration.ofDays(30)), ip);
        }
        data.clearAttempts(accountLimit);
        return new Login(session.dni(), session.nombre(), session.rol().name(), session.token(),
                session.venceEn(), permissions, binding);
    }

    public Account require(String authorization, String permission) {
        Account account = access.current(authorization);
        if (!workers.permissions(account.dni()).contains(permission)) {
            throw new RuleViolation(FORBIDDEN, "PERMISO_REQUERIDO", "Tu cuenta no tiene acceso a esta acción.");
        }
        return account;
    }

    @Transactional
    public void requireWorkerAccess(String authorization, String dni) {
        try {
            if (require(authorization, PERSONAL).dni().equals(dni)) return;
        } catch (RuleViolation ex) {
            if (ex.kind() != FORBIDDEN) throw ex;
        }
        require(authorization, PEOPLE);
    }

    public void logout(String authorization, String binding) {
        Account account = access.current(authorization);
        if (binding != null && OpaqueTokens.isValid(binding)) {
            data.revokeLink(OpaqueTokens.digest(binding), account.dni());
        }
        access.logout(authorization);
    }

    @Transactional
    public PersonalCode issue(String authorization, String ip) {
        Instant now = clock.instant();
        String link = AccessService.tokenHash(authorization);
        Instant cleanup = nextCleanup.get();
        if (!now.isBefore(cleanup) && nextCleanup.compareAndSet(cleanup, now.plus(Duration.ofMinutes(10)))) {
            data.clean(now);
            access.cleanExpiredSessions();
        }
        var binding = data.link(link, now).orElseThrow(() ->
                new RuleViolation(UNAUTHENTICATED, "VINCULO_CADUCADO", "Inicia sesión para renovar el QR."));
        Instant expiry = now.plusSeconds(30);
        if (binding.venceEn().isBefore(expiry)) expiry = binding.venceEn();
        String token = OpaqueTokens.create();
        data.mobileCode(OpaqueTokens.digest(token), link, expiry, ip);
        return new PersonalCode(CELULAR + token, Duration.between(now, expiry).toMillis(), expiry);
    }

    @Transactional
    public void activate(String token, String pin, String confirmation) {
        if (pin == null || !pin.matches("[0-9]{6}") || !pin.equals(confirmation)) {
            throw new RuleViolation(INVALID, "CLAVES_NO_COINCIDEN", "Ingresa y confirma la misma clave de seis dígitos.");
        }
        if (token == null || !OpaqueTokens.isValid(token)) throw expired();
        String hash = OpaqueTokens.digest(token);
        Invitation first = data.invitation(hash).orElseThrow(LaborAccess::expired);
        workers.lock(first.dni());
        Invitation latest = data.invitation(hash).orElseThrow(LaborAccess::expired);
        Worker worker = workers.find(latest.dni()).orElseThrow(LaborAccess::expired);
        Instant now = clock.instant();
        if (!worker.activa() || !latest.correo().equals(worker.correo())
                || latest.utilizadaEn() != null || latest.revocadaEn() != null || !latest.venceEn().isAfter(now)) {
            throw expired();
        }
        String pinHash = PasswordHash.create(settings.protectPin(pin), random);
        if (!data.useInvitation(latest.id(), clock.instant())) throw expired();
        workers.activatePin(worker.dni(), pinHash);
        revokeSessions(worker.dni());
    }

    void revokeSessions(String dni) {
        accounts.deletePersonSessions(dni);
        data.revokeAllLinks(dni);
    }

    private static RuleViolation invalidLogin() {
        return new RuleViolation(UNAUTHENTICATED, "CREDENCIALES_INVALIDAS", "Revisa tu DNI y clave.");
    }

    private static RuleViolation expired() {
        return new RuleViolation(CONFLICT, "INVITACION_NO_VIGENTE", "El enlace ya no está vigente. Pide otro a administración.");
    }

    public record PersonalCode(String codigo, long vigenciaMillis, Instant venceEn) {}
}
