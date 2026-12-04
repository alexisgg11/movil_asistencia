package com.example.asistenciaqr.repository.jdbc;

import com.example.asistenciaqr.model.legacy.AccessModels.Account;
import com.example.asistenciaqr.model.legacy.AccessModels.Person;
import com.example.asistenciaqr.model.legacy.AccessModels.Role;
import com.example.asistenciaqr.repository.AccessStore;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import static com.example.asistenciaqr.repository.jdbc.JdbcTime.utc;

@Repository
public class JdbcAccessStore implements AccessStore {
    private final JdbcTemplate jdbc;

    public JdbcAccessStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean administratorExists() {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM asistencia_qr.cuenta WHERE rol = 'ADMINISTRADOR')
                """, Boolean.class));
    }

    @Override
    public boolean createAdministrator(Account account) {
        return jdbc.update("""
                WITH creada AS (
                INSERT INTO asistencia_qr.cuenta (dni, nombre, clave_hash, rol)
                SELECT ?, ?, ?, 'ADMINISTRADOR'
                WHERE NOT EXISTS (SELECT 1 FROM asistencia_qr.cuenta WHERE rol = 'ADMINISTRADOR')
                ON CONFLICT DO NOTHING RETURNING dni
                )
                INSERT INTO asistencia_qr.cuenta_rol (dni, rol) SELECT dni, 'ADMINISTRADOR' FROM creada
                """, account.dni(), account.nombre(), account.passwordHash()) == 1;
    }

    @Override
    public void createPerson(Account account) {
        jdbc.update("""
                WITH creada AS (
                INSERT INTO asistencia_qr.cuenta (dni, nombre, clave_hash, rol)
                VALUES (?, ?, ?, 'PERSONA') RETURNING dni
                )
                INSERT INTO asistencia_qr.cuenta_rol (dni, rol) SELECT dni, 'PERSONA' FROM creada
                """, account.dni(), account.nombre(), account.passwordHash());
        jdbc.update("INSERT INTO asistencia_qr.trabajador (dni) VALUES (?)", account.dni());
    }

    @Override
    public Optional<Account> findAccount(String dni) {
        return jdbc.query("""
                SELECT dni, nombre, clave_hash, rol, activa FROM asistencia_qr.cuenta WHERE dni = ?
                """, JdbcAccessStore::account, dni).stream().findFirst();
    }

    @Override
    public List<Person> listPeople() {
        return jdbc.query("""
                SELECT dni, nombre, activa FROM asistencia_qr.cuenta WHERE rol = 'PERSONA'
                ORDER BY activa DESC, nombre, dni
                """, JdbcAccessStore::person);
    }

    @Override
    public Optional<Person> setPersonActive(String dni, boolean active) {
        return jdbc.query("""
                UPDATE asistencia_qr.cuenta SET activa = ? WHERE dni = ? AND rol = 'PERSONA'
                RETURNING dni, nombre, activa
                """, JdbcAccessStore::person, active, dni).stream().findFirst();
    }

    @Override
    public boolean saveSession(String tokenHash, String dni, Instant expiresAt) {
        return jdbc.update("""
                INSERT INTO asistencia_qr.acceso (token_hash, dni, vence_en)
                SELECT ?, dni, ? FROM asistencia_qr.cuenta WHERE dni = ? AND activa FOR SHARE
                """, tokenHash, utc(expiresAt), dni) == 1;
    }

    @Override
    public Optional<Account> findSessionAccount(String tokenHash, Instant now) {
        return jdbc.query("""
                SELECT c.dni, c.nombre, c.clave_hash, c.rol, c.activa
                FROM asistencia_qr.acceso a JOIN asistencia_qr.cuenta c ON c.dni = a.dni
                WHERE a.token_hash = ? AND a.vence_en > ? AND c.activa
                """, JdbcAccessStore::account, tokenHash, utc(now)).stream().findFirst();
    }

    @Override
    public void deleteSession(String tokenHash) {
        jdbc.update("DELETE FROM asistencia_qr.acceso WHERE token_hash = ?", tokenHash);
    }

    @Override
    public void deletePersonSessions(String dni) {
        jdbc.update("DELETE FROM asistencia_qr.acceso WHERE dni = ?", dni);
    }

    @Override
    public void deleteExpiredSessions(Instant now) {
        jdbc.update("DELETE FROM asistencia_qr.acceso WHERE vence_en <= ?", utc(now));
    }

    private static Account account(ResultSet row, int index) throws SQLException {
        return new Account(row.getString("dni"), row.getString("nombre"), row.getString("clave_hash"),
                Role.valueOf(row.getString("rol")), row.getBoolean("activa"));
    }

    private static Person person(ResultSet row, int index) throws SQLException {
        return new Person(row.getString("dni"), row.getString("nombre"), row.getBoolean("activa"));
    }
}
