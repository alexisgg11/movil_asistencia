package com.example.asistenciaqr.repository.jdbc;

import com.example.asistenciaqr.model.labor.AttendanceModels.Location;
import com.example.asistenciaqr.model.labor.AttendanceModels.Mark;
import com.example.asistenciaqr.model.labor.AttendanceModels.MarkType;
import com.example.asistenciaqr.model.labor.AttendanceModels.Source;
import com.example.asistenciaqr.model.labor.AttendanceModels.CardCheck;
import com.example.asistenciaqr.model.labor.ScheduleModels.Day;
import com.example.asistenciaqr.model.labor.ScheduleModels.Policy;
import com.example.asistenciaqr.model.labor.ScheduleModels.Schedule;
import com.example.asistenciaqr.model.labor.ScheduleModels.Shift;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import static com.example.asistenciaqr.repository.jdbc.JdbcTime.instant;
import static com.example.asistenciaqr.repository.jdbc.JdbcTime.utc;

@Repository
public class JdbcLaborLedger {
    private static final String MARK = """
            SELECT m.*,c.nombre,g.nombre AS cargo,a.nombre AS area FROM asistencia_qr.asistencia_laboral m
            JOIN asistencia_qr.cuenta c USING(dni)
            JOIN asistencia_qr.trabajador t USING(dni)
            LEFT JOIN asistencia_qr.cargo g ON g.id=t.cargo_id
            LEFT JOIN asistencia_qr.area a ON a.id=t.area_id
            """;
    private final JdbcTemplate jdbc;

    public JdbcLaborLedger(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Policy> policy() {
        return jdbc.query("SELECT * FROM asistencia_qr.politica_asistencia ORDER BY id DESC LIMIT 1",
                JdbcLaborLedger::mapPolicy).stream().findFirst();
    }

    public Policy savePolicy(Policy policy, Instant now) {
        return jdbc.queryForObject("""
                INSERT INTO asistencia_qr.politica_asistencia
                    (desde,sede,zona,latitud,longitud,radio_m,inicio,fin,anticipacion_min,tolerancia_min)
                VALUES (?,?,?,?,?,?,?,?,?,?) RETURNING *
                """, JdbcLaborLedger::mapPolicy, utc(now), policy.sede(), policy.zona(), policy.latitud(), policy.longitud(),
                policy.radio(), policy.inicio(), policy.fin(), policy.anticipacion(), policy.tolerancia());
    }

    public Optional<Schedule> schedule(String worker, LocalDate date) {
        return jdbc.query("""
                SELECT id,vigente_desde FROM asistencia_qr.horario WHERE dni=? AND vigente_desde<=?
                ORDER BY vigente_desde DESC,id DESC LIMIT 1
                """, (row, at) -> new Schedule(row.getLong("id"), row.getObject("vigente_desde", LocalDate.class), List.of()),
                worker, date).stream().findFirst().map(header -> new Schedule(header.id(), header.vigenteDesde(),
                jdbc.query("SELECT * FROM asistencia_qr.horario_dia WHERE horario_id=? ORDER BY dia",
                        JdbcLaborLedger::day, header.id())));
    }

    public Optional<Shift> shift(String worker, LocalDate date) {
        return jdbc.query("""
                SELECT h.id,d.entrada,d.salida FROM (
                  SELECT id FROM asistencia_qr.horario WHERE dni=? AND vigente_desde<=?
                  ORDER BY vigente_desde DESC,id DESC LIMIT 1
                ) h JOIN asistencia_qr.horario_dia d ON d.horario_id=h.id AND d.dia=?
                """, (r, at) -> new Shift(r.getLong("id"), date, r.getObject("entrada", LocalTime.class),
                        r.getObject("salida", LocalTime.class)), worker, date, date.getDayOfWeek().getValue())
                .stream().findFirst();
    }

    public Schedule saveSchedule(String dni, LocalDate date, List<Day> days) {
        long id = jdbc.queryForObject("""
                INSERT INTO asistencia_qr.horario (dni,vigente_desde) VALUES (?,?) RETURNING id
                """, Long.class, dni, date);
        for (Day entry : days) {
            jdbc.update("""
                    INSERT INTO asistencia_qr.horario_dia(horario_id,dia,entrada,salida,pausa_inicio,pausa_fin)
                    VALUES (?,?,?,?,?,?)
                    """, id, entry.dia(), entry.entrada(), entry.salida(), entry.pausaInicio(), entry.pausaFin());
        }
        return new Schedule(id, date, days);
    }

    public Optional<Mark> mark(String dni, LocalDate date, MarkType type) {
        return jdbc.query(MARK + " WHERE m.dni=? AND m.fecha=? AND m.tipo=?",
                JdbcLaborLedger::mark, dni, date, type.name()).stream().findFirst();
    }

    public Optional<Mark> byRequest(String operator, UUID request) {
        return jdbc.query(MARK + " WHERE m.operador=? AND m.solicitud=?",
                JdbcLaborLedger::mark, operator, request).stream().findFirst();
    }

    public Mark record(String dni, LocalDate date, MarkType type, Instant now, int late, Source source,
                       UUID card, String operator, UUID request, long policy, long schedule,
                       String stationIp, String workerIp, Location location) {
        long id = jdbc.queryForObject("""
                INSERT INTO asistencia_qr.asistencia_laboral
                    (dni,fecha,tipo,registrada_en,minutos_tarde,origen,carne_id,operador,solicitud,politica_id,
                     horario_id,ip_puesto,ip_trabajador,latitud,longitud,precision_m)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) RETURNING id
                """, Long.class, dni, date, type.name(), utc(now), late, source.name(), card, operator, request,
                policy, schedule, stationIp, workerIp, location.latitud(), location.longitud(), location.precision());
        return jdbc.queryForObject(MARK + " WHERE m.id=?", JdbcLaborLedger::mark, id);
    }

    public void pending(String hash, String operator, UUID card, LocalDate date, MarkType type, Instant expiry) {
        jdbc.update("INSERT INTO asistencia_qr.confirmacion_carne VALUES (?,?,?,?,?,?)",
                hash, operator, card, date, type.name(), utc(expiry));
    }

    public Optional<CardCheck> pending(String hash, String operator, Instant now) {
        return jdbc.query("""
                SELECT a.*,c.dni FROM asistencia_qr.confirmacion_carne a
                JOIN asistencia_qr.carne c ON c.id=a.carne_id
                WHERE a.token_hash=? AND a.operador=? AND a.vence_en>? AND c.revocado_en IS NULL
                """, (r, i) -> new CardCheck(r.getString("dni"), r.getObject("carne_id", UUID.class),
                        r.getString("operador"), r.getObject("fecha", LocalDate.class),
                        MarkType.valueOf(r.getString("tipo")), instant(r, "vence_en")),
                hash, operator, utc(now)).stream().findFirst();
    }

    public void consumePending(String hash) {
        jdbc.update("DELETE FROM asistencia_qr.confirmacion_carne WHERE token_hash=?", hash);
    }

    public List<DayHistory> history(String dni, LocalDate start, LocalDate end, Long area, Long cargo) {
        return jdbc.query("""
                SELECT f.fecha,t.dni,c.nombre,a.nombre AS area,g.nombre AS cargo, h.id AS horario_id,
                  d.entrada AS programada,d.salida AS programada_salida,
                  en.id AS en_id,en.registrada_en AS en_hora,en.minutos_tarde AS en_tarde,en.origen AS en_origen,
                  en.ip_puesto AS en_ip_puesto,en.ip_trabajador AS en_ip_trabajador,
                  sa.id AS sa_id,sa.registrada_en AS sa_hora,sa.minutos_tarde AS sa_tarde,sa.origen AS sa_origen,
                  sa.ip_puesto AS sa_ip_puesto,sa.ip_trabajador AS sa_ip_trabajador
                FROM (SELECT CAST(fecha AS date) AS fecha FROM generate_series(CAST(? AS date),CAST(? AS date),interval '1 day') AS fecha) f
                CROSS JOIN asistencia_qr.trabajador t JOIN asistencia_qr.cuenta c USING(dni)
                LEFT JOIN asistencia_qr.area a ON a.id=t.area_id LEFT JOIN asistencia_qr.cargo g ON g.id=t.cargo_id
                LEFT JOIN LATERAL (SELECT id FROM asistencia_qr.horario WHERE dni=t.dni AND vigente_desde<=f.fecha
                  ORDER BY vigente_desde DESC,id DESC LIMIT 1) h ON true
                LEFT JOIN asistencia_qr.horario_dia d ON d.horario_id=h.id AND d.dia=extract(isodow FROM f.fecha)
                LEFT JOIN asistencia_qr.asistencia_laboral en ON en.dni=t.dni AND en.fecha=f.fecha AND en.tipo='ENTRADA'
                LEFT JOIN asistencia_qr.asistencia_laboral sa ON sa.dni=t.dni AND sa.fecha=f.fecha AND sa.tipo='SALIDA'
                WHERE (t.dni=? OR ?='') AND coalesce(CAST(? AS bigint),t.area_id,0)=coalesce(t.area_id,0)
                  AND coalesce(CAST(? AS bigint),t.cargo_id,0)=coalesce(t.cargo_id,0)
                  AND ((c.activa AND d.dia IS NOT NULL) OR en.id IS NOT NULL OR sa.id IS NOT NULL)
                ORDER BY f.fecha DESC,lower(c.nombre),t.dni
                """, JdbcLaborLedger::dayHistory, start, end, dni, dni, area, cargo);
    }

    private static Policy mapPolicy(ResultSet row, int at) throws SQLException {
        return new Policy(row.getLong("id"), row.getString("sede"), row.getString("zona"), row.getDouble("latitud"),
                row.getDouble("longitud"), row.getInt("radio_m"), row.getObject("inicio", LocalTime.class),
                row.getObject("fin", LocalTime.class), row.getInt("anticipacion_min"), row.getInt("tolerancia_min"));
    }

    private static Day day(ResultSet row, int at) throws SQLException {
        return new Day(row.getInt("dia"), row.getObject("entrada", LocalTime.class), row.getObject("salida", LocalTime.class),
                row.getObject("pausa_inicio", LocalTime.class), row.getObject("pausa_fin", LocalTime.class));
    }

    private static Mark mark(ResultSet row, int at) throws SQLException {
        return new Mark(row.getLong("id"), row.getString("dni"), row.getString("nombre"),
                row.getObject("fecha", LocalDate.class), MarkType.valueOf(row.getString("tipo")),
                instant(row, "registrada_en"), row.getInt("minutos_tarde"), Source.valueOf(row.getString("origen")),
                row.getString("ip_puesto"), row.getString("ip_trabajador"), row.getString("cargo"), row.getString("area"));
    }

    private static DayHistory dayHistory(ResultSet row, int at) throws SQLException {
        LocalDate date = row.getObject("fecha", LocalDate.class);
        LocalTime start = row.getObject("programada", LocalTime.class);
        Shift shift = start == null ? null : new Shift(row.getLong("horario_id"), date,
                start, row.getObject("programada_salida", LocalTime.class));
        return new DayHistory(date, row.getString("dni"), row.getString("nombre"), row.getString("area"),
                row.getString("cargo"), shift,
                historyMark(row, date, MarkType.ENTRADA, "en_"), historyMark(row, date, MarkType.SALIDA, "sa_"));
    }

    private static Mark historyMark(ResultSet row, LocalDate date, MarkType type, String prefix) throws SQLException {
        long id = row.getLong(prefix + "id");
        if (row.wasNull()) return null;
        return new Mark(id, row.getString("dni"), row.getString("nombre"), date, type,
                instant(row, prefix + "hora"), row.getInt(prefix + "tarde"), Source.valueOf(row.getString(prefix + "origen")),
                row.getString(prefix + "ip_puesto"), row.getString(prefix + "ip_trabajador"),
                row.getString("cargo"), row.getString("area"));
    }

    public record DayHistory(LocalDate fecha, String dni, String nombre, String area, String cargo, Shift shift,
                             Mark entrada, Mark salida) {}
}
