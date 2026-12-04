package com.example.asistenciaqr.service;

import com.example.asistenciaqr.error.RuleViolation;
import com.example.asistenciaqr.model.legacy.AccessModels.Account;
import com.example.asistenciaqr.model.legacy.AccessModels.Person;
import com.example.asistenciaqr.model.legacy.AccessModels.Role;
import com.example.asistenciaqr.model.legacy.AccessModels.Session;
import com.example.asistenciaqr.repository.AccessStore;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.example.asistenciaqr.error.RuleViolation.Kind.CONFLICT;
import static com.example.asistenciaqr.error.RuleViolation.Kind.FORBIDDEN;
import static com.example.asistenciaqr.error.RuleViolation.Kind.INVALID;
import static com.example.asistenciaqr.error.RuleViolation.Kind.NOT_FOUND;
import static com.example.asistenciaqr.error.RuleViolation.Kind.UNAUTHENTICATED;

@Service
public class AccessService {
    private static final String BEARER = "Bearer ";
    private static final Duration SESSION_DURATION = Duration.ofHours(12);
    private final SecureRandom random = new SecureRandom();
    private final AccessStore store;
    private final Clock clock;

    public AccessService(AccessStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    public void bootstrap(String dni, String name, String password) {
        if (store.administratorExists() || (dni.isBlank() && name.isBlank() && password.isBlank())) {
            return;
        }
        Account account = newAccount(dni, name, password, Role.ADMINISTRADOR);
        if (!store.createAdministrator(account) && !store.administratorExists()) {
            throw new IllegalStateException("El DNI configurado para el administrador está ocupado.");
        }
    }

    public Session login(String dni, String password) {
        Account account = store.findAccount(dni).orElse(null);
        String hash = account == null ? null : account.passwordHash();
        if (!PasswordHash.matches(password, hash) || account == null || !account.activa()) {
            throw invalidCredentials();
        }
        return createSession(account);
    }

    Session createSession(Account account) {
        String token = OpaqueTokens.create();
        Instant expiresAt = clock.instant().plus(SESSION_DURATION);
        if (!store.saveSession(OpaqueTokens.digest(token), account.dni(), expiresAt)) {
            throw invalidCredentials();
        }
        return new Session(account.dni(), account.nombre(), account.rol(), token, expiresAt);
    }

    public Account require(String authorization, Role role) {
        return requireAccount(tokenHash(authorization), role);
    }

    public Account current(String authorization) {
        return store.findSessionAccount(tokenHash(authorization), clock.instant())
                .orElseThrow(AccessService::invalidSession);
    }

    public String requireSessionHash(String authorization, Role role) {
        String hash = tokenHash(authorization);
        requireAccount(hash, role);
        return hash;
    }

    private Account requireAccount(String hash, Role role) {
        Account account = store.findSessionAccount(hash, clock.instant())
                .orElseThrow(AccessService::invalidSession);
        if (account.rol() != role) {
            throw new RuleViolation(FORBIDDEN, "ROL_REQUERIDO", "Tu cuenta no tiene acceso a esta acción.");
        }
        return account;
    }

    public void logout(String authorization) {
        store.deleteSession(tokenHash(authorization));
    }

    public List<Person> people() {
        return store.listPeople();
    }

    @Transactional
    public Person createPerson(String dni, String name, String password) {
        Account account = newAccount(dni, name, password, Role.PERSONA);
        try {
            store.createPerson(account);
        } catch (DuplicateKeyException ex) {
            throw new RuleViolation(CONFLICT, "DNI_EXISTENTE", "Ya existe una cuenta con ese DNI.");
        }
        return account.person();
    }

    @Transactional
    public Person setActive(String dni, boolean active) {
        Person person = store.setPersonActive(dni, active).orElseThrow(() ->
                new RuleViolation(NOT_FOUND, "PERSONA_NO_ENCONTRADA", "No se encontró la cuenta de la persona."));
        if (!active) {
            store.deletePersonSessions(dni);
        }
        return person;
    }

    public void cleanExpiredSessions() {
        store.deleteExpiredSessions(clock.instant());
    }

    private Account newAccount(String dni, String name, String password, Role role) {
        String normalizedName = name.strip();
        if (!dni.matches("[0-9]{8}") || normalizedName.isEmpty() || normalizedName.length() > 120
                || password.isBlank() || password.length() < 12 || password.length() > 128) {
            throw new RuleViolation(INVALID, "CUENTA_INVALIDA",
                    "Indica un DNI de 8 dígitos, un nombre y una contraseña de 12 a 128 caracteres.");
        }
        return new Account(dni, normalizedName, PasswordHash.create(password, random), role, true);
    }

    static String tokenHash(String authorization) {
        if (authorization == null || !authorization.startsWith(BEARER)) {
            throw invalidSession();
        }
        String token = authorization.substring(BEARER.length());
        if (!OpaqueTokens.isValid(token)) {
            throw invalidSession();
        }
        return OpaqueTokens.digest(token);
    }

    private static RuleViolation invalidCredentials() {
        return new RuleViolation(UNAUTHENTICATED, "CREDENCIALES_INVALIDAS", "Revisa tu DNI y contraseña.");
    }

    private static RuleViolation invalidSession() {
        return new RuleViolation(UNAUTHENTICATED, "SESION_INVALIDA", "Vuelve a iniciar sesión.");
    }
}
