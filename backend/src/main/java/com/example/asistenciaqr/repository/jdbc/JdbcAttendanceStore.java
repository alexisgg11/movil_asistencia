package com.example.asistenciaqr.repository.jdbc;

import com.example.asistenciaqr.model.legacy.AttendanceModels.DayStats;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Entry;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Jornada;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Participant;
import com.example.asistenciaqr.model.legacy.AttendanceModels.PersonalQrGrant;
import com.example.asistenciaqr.model.legacy.AttendanceModels.ReportRow;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Summary;
import com.example.asistenciaqr.repository.AttendanceStore;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import static com.example.asistenciaqr.repository.jdbc.JdbcTime.instant;
import static com.example.asistenciaqr.repository.jdbc.JdbcTime.utc;

@Repository
public class JdbcAttendanceStore implements AttendanceStore {
    private static final String ROSTER_JOIN = """
            FROM asistencia_qr.jornada j
            LEFT JOIN asistencia_qr.convocatoria c ON c.jornada_id = j.id
            LEFT JOIN asistencia_qr.marcacion m ON m.jornada_id = c.jornada_id AND m.dni = c.dni
            """;
    private static final String SUMMARY = """
            SELECT j.id, j.nombre, j.fecha, j.abierta_en, j.termina_en, j.cerrada_en,
                   count(c.dni) AS esperadas, count(m.dni) AS registradas
            """ + ROSTER_JOIN;
    private static final String JORNADA_BY_ID = """
            SELECT id, nombre, fecha, abierta_en, termina_en, cerrada_en
            FROM asistencia_qr.jornada WHERE id = ?
            """;
    private static final String PERSONAL_QR_BY_HASH = """
            SELECT a.dni, q.vence_en, q.jornada_usada FROM asistencia_qr.codigo_personal q
            JOIN asistencia_qr.acceso a ON a.token_hash = q.sesion_hash
            WHERE q.token_hash = ?
            """;
    private final JdbcTemplate jdbc;

    public JdbcAttendanceStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Jornada> createJornada(String name, LocalDate date, Instant start, Instant end) {
        return jdbc.query("""
                INSERT INTO asistencia_qr.jornada (nombre, fecha, abierta_en, termina_en) VALUES (?, ?, ?, ?)
                ON CONFLICT ((1)) WHERE cerrada_en IS NULL DO NOTHING
                RETURNING id, nombre, fecha, abierta_en, termina_en, cerrada_en
                """, JdbcAttendanceStore::jornada, name, date, utc(start), utc(end)).stream().findFirst();
    }

    @Override
    public int snapshotRoster(long jornadaId) {
        return jdbc.update("""
                INSERT INTO asistencia_qr.convocatoria (jornada_id, dni, nombre)
                SELECT ?, dni, nombre FROM asistencia_qr.cuenta WHERE rol = 'PERSONA' AND activa
                """, jornadaId);
    }

    @Override
    public Optional<Summary> activeJornada(Instant now) {
        return jdbc.query(SUMMARY + """
                WHERE j.cerrada_en IS NULL AND j.termina_en > ? GROUP BY j.id
                """, JdbcAttendanceStore::summary, utc(now)).stream().findFirst();
    }

    @Override
    public Optional<Jornada> lockJornadaForMark(long id) {
        return jdbc.query(JORNADA_BY_ID + "FOR SHARE", JdbcAttendanceStore::jornada, id).stream().findFirst();
    }

    @Override
    public Optional<Jornada> lockJornadaForClose(long id) {
        return jdbc.query(JORNADA_BY_ID + "FOR UPDATE", JdbcAttendanceStore::jornada, id).stream().findFirst();
    }

    @Override
    public Optional<Long> expiredJornadaId(Instant now) {
        return jdbc.queryForList("""
                SELECT id FROM asistencia_qr.jornada WHERE cerrada_en IS NULL AND termina_en <= ?
                """, Long.class, utc(now)).stream().findFirst();
    }

    @Override
    public void closeJornada(long id, Instant closedAt, byte[] report) {
        jdbc.update("UPDATE asistencia_qr.jornada SET cerrada_en = ?, reporte = ? WHERE id = ?",
                utc(closedAt), report, id);
    }

    @Override
    public Optional<Instant> savePersonalQr(String tokenHash, String sessionHash, Instant now, Instant expiresAt) {
        return jdbc.query("""
                INSERT INTO asistencia_qr.codigo_personal (token_hash, sesion_hash, vence_en)
                SELECT ?, a.token_hash, LEAST(a.vence_en, ?) FROM asistencia_qr.acceso a
                JOIN asistencia_qr.cuenta p ON p.dni = a.dni
                WHERE a.token_hash = ? AND a.vence_en > ? AND p.rol = 'PERSONA' AND p.activa
                FOR KEY SHARE OF a RETURNING vence_en
                """, (row, index) -> instant(row, "vence_en"), tokenHash, utc(expiresAt), sessionHash, utc(now))
                .stream().findFirst();
    }

    @Override
    public Optional<PersonalQrGrant> findPersonalQr(String tokenHash) {
        return jdbc.query(PERSONAL_QR_BY_HASH, JdbcAttendanceStore::personalQr, tokenHash).stream().findFirst();
    }

    @Override
    public Optional<PersonalQrGrant> lockPersonalQr(String tokenHash) {
        return jdbc.query(PERSONAL_QR_BY_HASH + "FOR UPDATE OF q", JdbcAttendanceStore::personalQr, tokenHash)
                .stream().findFirst();
    }

    @Override
    public void usePersonalQr(String tokenHash, long jornadaId) {
        jdbc.update("UPDATE asistencia_qr.codigo_personal SET jornada_usada = ? WHERE token_hash = ?", jornadaId, tokenHash);
    }

    @Override
    public void deleteExpiredQr(Instant now) {
        jdbc.update("DELETE FROM asistencia_qr.codigo_personal WHERE vence_en <= ?", utc(now));
    }

    @Override
    public Optional<Participant> lockEligiblePerson(long jornadaId, String dni) {
        return jdbc.query("""
                SELECT c.dni, c.nombre FROM asistencia_qr.convocatoria c
                JOIN asistencia_qr.cuenta p ON p.dni = c.dni
                WHERE c.jornada_id = ? AND c.dni = ? AND p.rol = 'PERSONA' AND p.activa
                FOR SHARE OF p
                """, (row, index) -> new Participant(row.getString("dni"), row.getString("nombre")),
                jornadaId, dni).stream().findFirst();
    }

    private static PersonalQrGrant personalQr(ResultSet row, int index) throws SQLException {
        return new PersonalQrGrant(row.getString("dni"), instant(row, "vence_en"), row.getObject("jornada_usada", Long.class));
    }

    @Override
    public boolean insertMark(long jornadaId, String dni, Instant now) {
        return jdbc.update("""
                INSERT INTO asistencia_qr.marcacion (jornada_id, dni, registrada_en) VALUES (?, ?, ?)
                ON CONFLICT (jornada_id, dni) DO NOTHING
                """, jornadaId, dni, utc(now)) == 1;
    }

    @Override
    public Instant markedAt(long jornadaId, String dni) {
        return jdbc.queryForObject("""
                SELECT registrada_en FROM asistencia_qr.marcacion WHERE jornada_id = ? AND dni = ?
                """, (row, index) -> instant(row, "registrada_en"), jornadaId, dni);
    }

    @Override
    public List<Entry> personalHistory(String dni) {
        return jdbc.query("""
                SELECT j.id, j.nombre, j.fecha, m.registrada_en FROM asistencia_qr.marcacion m
                JOIN asistencia_qr.jornada j ON j.id = m.jornada_id
                WHERE m.dni = ? ORDER BY m.registrada_en DESC, j.id DESC LIMIT 50
                """, (row, index) -> new Entry(row.getLong("id"), row.getString("nombre"),
                row.getObject("fecha", LocalDate.class), instant(row, "registrada_en")), dni);
    }

    @Override
    public List<Summary> summaries(LocalDate date) {
        return jdbc.query(SUMMARY + """
                WHERE j.fecha = ? GROUP BY j.id ORDER BY j.abierta_en DESC, j.id DESC
                """, JdbcAttendanceStore::summary, date);
    }

    @Override
    public List<DayStats> dailyStats(LocalDate start, LocalDate end) {
        return jdbc.query("""
                SELECT j.fecha, count(c.dni) AS esperadas, count(m.dni) AS registradas
                """ + ROSTER_JOIN + "WHERE j.fecha BETWEEN ? AND ? GROUP BY j.fecha",
                (row, index) -> new DayStats(row.getObject("fecha", LocalDate.class),
                        row.getInt("esperadas"), row.getInt("registradas")), start, end);
    }

    @Override
    public int countActivePeople() {
        return jdbc.queryForObject("""
                SELECT count(*) FROM asistencia_qr.cuenta WHERE rol = 'PERSONA' AND activa
                """, Integer.class);
    }

    @Override
    public List<ReportRow> reportRows(long jornadaId) {
        return jdbc.query("""
                SELECT c.dni, c.nombre, m.registrada_en FROM asistencia_qr.convocatoria c
                LEFT JOIN asistencia_qr.marcacion m ON m.jornada_id = c.jornada_id AND m.dni = c.dni
                WHERE c.jornada_id = ? ORDER BY c.nombre, c.dni
                """, (row, index) -> new ReportRow(row.getString("dni"), row.getString("nombre"),
                instant(row, "registrada_en")), jornadaId);
    }

    @Override
    public Optional<byte[]> findReport(long jornadaId) {
        return jdbc.query("SELECT reporte FROM asistencia_qr.jornada WHERE id = ? AND reporte IS NOT NULL",
                (row, index) -> row.getBytes("reporte"), jornadaId).stream().findFirst();
    }

    private static Jornada jornada(ResultSet row, int index) throws SQLException {
        return new Jornada(row.getLong("id"), row.getString("nombre"), row.getObject("fecha", LocalDate.class),
                instant(row, "abierta_en"), instant(row, "termina_en"), instant(row, "cerrada_en"));
    }

    private static Summary summary(ResultSet row, int index) throws SQLException {
        return new Summary(jornada(row, index), row.getInt("esperadas"), row.getInt("registradas"));
    }
}
