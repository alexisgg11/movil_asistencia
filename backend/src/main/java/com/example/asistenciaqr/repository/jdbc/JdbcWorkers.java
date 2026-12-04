package com.example.asistenciaqr.repository.jdbc;

import com.example.asistenciaqr.model.labor.PeopleModels.CatalogItem;
import com.example.asistenciaqr.model.labor.PeopleModels.District;
import com.example.asistenciaqr.model.labor.PeopleModels.Draft;
import com.example.asistenciaqr.model.labor.PeopleModels.PhonePrefix;
import com.example.asistenciaqr.model.labor.PeopleModels.Worker;
import com.example.asistenciaqr.model.labor.PeopleModels.WorkerPage;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import static com.example.asistenciaqr.repository.jdbc.JdbcTime.utc;

@Repository
public class JdbcWorkers {
    private static final String WORKERS = """
            FROM asistencia_qr.trabajador t JOIN asistencia_qr.cuenta c USING (dni)
            LEFT JOIN asistencia_qr.area a ON a.id=t.area_id LEFT JOIN asistencia_qr.cargo g ON g.id=t.cargo_id
            """;
    private static final String SELECT = """
            SELECT t.*, c.nombre, c.activa, a.nombre AS area, g.nombre AS cargo,
              EXISTS(SELECT 1 FROM asistencia_qr.carne x WHERE x.dni=t.dni AND x.revocado_en IS NULL) AS carne_vigente,
              EXISTS(SELECT 1 FROM asistencia_qr.cuenta_rol r WHERE r.dni=t.dni AND r.rol='PORTERO') AS lector
            """ + WORKERS;
    private static final String PHONE_PREFIXES = """
            SELECT prefijo, pais, regiones, longitudes, patron_nacional, ayuda
            FROM asistencia_qr.prefijo_telefonico
            """;
    private final JdbcTemplate jdbc;

    public JdbcWorkers(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<String> permissions(String dni) {
        return jdbc.queryForList("""
                SELECT DISTINCT p.permiso FROM asistencia_qr.cuenta_rol r
                JOIN asistencia_qr.rol_permiso p ON p.rol=r.rol WHERE r.dni=? ORDER BY p.permiso
                """, String.class, dni);
    }

    public Optional<Worker> find(String dni) {
        return jdbc.query(SELECT + " WHERE t.dni=?", JdbcWorkers::worker, dni).stream().findFirst();
    }

    public void lock(String dni) {
        jdbc.queryForList("SELECT dni FROM asistencia_qr.cuenta WHERE dni=? FOR UPDATE", String.class, dni);
    }

    public WorkerPage page(String filter, int page, int size) {
        String where = """
                 WHERE strpos(lower(c.nombre), lower(?)) > 0 OR strpos(t.dni, ?) > 0
                """;
        long total = jdbc.queryForObject("SELECT count(*) " + WORKERS + where, Long.class, filter, filter);
        List<Worker> rows = jdbc.query(SELECT + where + " ORDER BY c.activa DESC, lower(c.nombre), t.dni LIMIT ? OFFSET ?",
                JdbcWorkers::worker, filter, filter, size, (long) (page - 1) * size);
        return new WorkerPage(rows, total, page, size);
    }

    public void create(Draft draft) {
        jdbc.update("""
                INSERT INTO asistencia_qr.cuenta(dni,nombre,clave_hash,rol)
                VALUES (?,?,'PENDIENTE','PERSONA')
                """, draft.dni(), draft.fullName());
        jdbc.update("""
                INSERT INTO asistencia_qr.cuenta_rol(dni,rol) VALUES (?,'PERSONA')
                """, draft.dni());
        jdbc.update("INSERT INTO asistencia_qr.trabajador(dni) VALUES (?)", draft.dni());
        update(draft);
    }

    public void update(Draft draft) {
        jdbc.update("UPDATE asistencia_qr.cuenta SET nombre=? WHERE dni=?", draft.fullName(), draft.dni());
        jdbc.update("""
                UPDATE asistencia_qr.trabajador SET nombres=?, apellidos=?,
                  correo=?, area_id=?, cargo_id=?, prefijo=?, telefono=?, distrito=?, direccion=?, distrito_id=?
                WHERE dni=?
                """, draft.nombres(), draft.apellidos(), draft.correo(), draft.areaId(), draft.cargoId(),
                draft.prefijo(), draft.telefono(), draft.distrito(), draft.direccion(), draft.distritoId(), draft.dni());
    }

    public void setActive(String dni, boolean active) {
        jdbc.update("UPDATE asistencia_qr.cuenta SET activa=? WHERE dni=?", active, dni);
    }

    public void grantReader(String dni, boolean permitted) {
        if (permitted) {
            jdbc.update("""
                    INSERT INTO asistencia_qr.cuenta_rol(dni,rol) VALUES (?,'PORTERO') ON CONFLICT DO NOTHING
                    """, dni);
        } else {
            jdbc.update("DELETE FROM asistencia_qr.cuenta_rol WHERE dni=? AND rol='PORTERO'", dni);
        }
    }

    public void activatePin(String dni, String hash) {
        jdbc.update("UPDATE asistencia_qr.cuenta SET clave_hash=? WHERE dni=?", hash, dni);
        jdbc.update("UPDATE asistencia_qr.trabajador SET pin_activado=true WHERE dni=?", dni);
    }

    public List<CatalogItem> areas() {
        return jdbc.query("SELECT id,nombre FROM asistencia_qr.area ORDER BY nombre",
                (row, index) -> new CatalogItem(row.getLong(1), row.getString(2)));
    }

    public List<PhonePrefix> phonePrefixes() {
        return jdbc.query(PHONE_PREFIXES + " ORDER BY orden,pais", JdbcWorkers::phonePrefix);
    }

    public Optional<PhonePrefix> phonePrefix(String prefix) {
        return jdbc.query(PHONE_PREFIXES + " WHERE prefijo=?", JdbcWorkers::phonePrefix, prefix).stream().findFirst();
    }

    private static PhonePrefix phonePrefix(ResultSet row, int at) throws SQLException {
        return new PhonePrefix(row.getString("prefijo"), row.getString("pais"),
                List.of((String[]) row.getArray("regiones").getArray()),
                List.of((Integer[]) row.getArray("longitudes").getArray()),
                row.getString("patron_nacional"), row.getString("ayuda"));
    }

    public Optional<String> districtName(String id) {
        return jdbc.queryForList("SELECT nombre FROM asistencia_qr.ubigeo_distrito WHERE id=?",
                String.class, id).stream().findFirst();
    }

    public List<District> districts(String search) {
        return jdbc.query("""
                SELECT d.id, d.nombre, p.nombre, r.nombre
                FROM asistencia_qr.ubigeo_distrito d
                JOIN asistencia_qr.ubigeo_provincia p ON p.id=d.provincia_id
                JOIN asistencia_qr.ubigeo_region r ON r.id=p.region_id
                WHERE strpos(translate(lower(concat_ws(' ',d.nombre,p.nombre,r.nombre)),
                            'áéíóúüñ','aeiouun'), translate(lower(?),'áéíóúüñ','aeiouun')) > 0
                ORDER BY d.nombre, p.nombre, d.id LIMIT 40
                """, (row, index) -> new District(row.getString(1), row.getString(2), row.getString(3), row.getString(4)),
                search);
    }

    public List<CatalogItem> jobs(long area) {
        return jdbc.query("SELECT id,nombre FROM asistencia_qr.cargo WHERE area_id=? ORDER BY nombre",
                (row, index) -> new CatalogItem(row.getLong(1), row.getString(2)), area);
    }

    public CatalogItem addArea(String name) {
        return jdbc.queryForObject("""
                INSERT INTO asistencia_qr.area(nombre) VALUES (?) RETURNING id,nombre
                """, (row, at) -> new CatalogItem(row.getLong(1), row.getString(2)), name);
    }

    public CatalogItem addJob(long area, String name) {
        return jdbc.queryForObject("""
                INSERT INTO asistencia_qr.cargo(area_id,nombre) VALUES (?,?) RETURNING id,nombre
                """, (row, at) -> new CatalogItem(row.getLong(1), row.getString(2)), area, name);
    }

    public void savePhoto(String dni, UUID photo, Instant now, boolean official, byte[] jpeg) {
        jdbc.update("INSERT INTO asistencia_qr.foto_perfil(id,dni,creada_en,aprobada,jpeg) VALUES (?,?,?,?,?)",
                photo, dni, utc(now), official, jpeg);
        jdbc.update("""
                UPDATE asistencia_qr.trabajador
                SET foto_id=?, foto_oficial_id=CASE WHEN ? THEN ? ELSE foto_oficial_id END WHERE dni=?
                """, photo, official, photo, dni);
    }

    public void approvePhoto(String dni, UUID photo) {
        jdbc.update("UPDATE asistencia_qr.foto_perfil SET aprobada=true WHERE dni=? AND id=?", dni, photo);
        jdbc.update("UPDATE asistencia_qr.trabajador SET foto_oficial_id=? WHERE dni=?", photo, dni);
    }

    public boolean ownsPhoto(String dni, UUID photo) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM asistencia_qr.foto_perfil WHERE dni=? AND id=?)
                """, Boolean.class, dni, photo));
    }

    public Optional<byte[]> photoBytes(UUID photo) {
        return jdbc.query("""
                SELECT jpeg FROM asistencia_qr.foto_perfil WHERE id=? AND jpeg IS NOT NULL
                """, (row, index) -> row.getBytes(1), photo).stream().findFirst();
    }

    public List<UUID> legacyPhotoIds() {
        return jdbc.queryForList("SELECT id FROM asistencia_qr.foto_perfil WHERE jpeg IS NULL ORDER BY id", UUID.class);
    }

    public int backfillPhoto(UUID id, byte[] jpeg) {
        return jdbc.update("UPDATE asistencia_qr.foto_perfil SET jpeg=? WHERE id=? AND jpeg IS NULL", jpeg, id);
    }

    private static Worker worker(ResultSet row, int at) throws SQLException {
        return new Worker(row.getString("dni"), row.getString("nombre"), row.getString("codigo"), row.getString("correo"),
                row.getString("nombres"), row.getString("apellidos"), row.getObject("area_id", Long.class),
                row.getObject("cargo_id", Long.class), row.getString("area"), row.getString("cargo"),
                row.getString("prefijo"), row.getString("telefono"), row.getString("distrito"), row.getString("direccion"),
                row.getBoolean("activa"), row.getBoolean("pin_activado"), row.getObject("foto_id", UUID.class),
                row.getObject("foto_oficial_id", UUID.class), row.getBoolean("carne_vigente"), row.getBoolean("lector"),
                row.getString("distrito_id"));
    }
}
