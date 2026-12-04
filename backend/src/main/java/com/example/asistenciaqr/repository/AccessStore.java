package com.example.asistenciaqr.repository;

import com.example.asistenciaqr.model.legacy.AccessModels.Account;
import com.example.asistenciaqr.model.legacy.AccessModels.Person;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AccessStore {
    boolean administratorExists();
    boolean createAdministrator(Account account);
    void createPerson(Account account);
    Optional<Account> findAccount(String dni);
    List<Person> listPeople();
    Optional<Person> setPersonActive(String dni, boolean active);
    boolean saveSession(String tokenHash, String dni, Instant expiresAt);
    Optional<Account> findSessionAccount(String tokenHash, Instant now);
    void deleteSession(String tokenHash);
    void deletePersonSessions(String dni);
    void deleteExpiredSessions(Instant now);
}
