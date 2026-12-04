package com.example.asistenciaqr.repository.jdbc;

import com.example.asistenciaqr.model.labor.CredentialModels.Card;
import com.example.asistenciaqr.model.labor.CredentialModels.Format;
import com.example.asistenciaqr.model.labor.CredentialModels.Invitation;
import com.example.asistenciaqr.model.labor.CredentialModels.Link;
import com.example.asistenciaqr.model.labor.CredentialModels.MailJob;
import com.example.asistenciaqr.model.labor.CredentialModels.MobileCode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import static com.example.asistenciaqr.repository.jdbc.JdbcTime.instant;
import static com.example.asistenciaqr.repository.jdbc.JdbcTime.utc;

@Repository
public class JdbcCredentials {
    private final JdbcTemplate jdbc;

    public JdbcCredentials(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int attempt(String key, Instant now, Instant reset) {
        return jdbc.queryForObject("""
                INSERT INTO asistencia_qr.limite_acceso AS l (clave,intentos,reinicia_en) VALUES (?,1,?)
                ON CONFLICT (clave) DO UPDATE SET
                  intentos=CASE WHEN l.reinicia_en <= ? THEN 1 ELSE l.intentos + 1 END,
                  reinicia_en=CASE WHEN l.reinicia_en <= ? THEN EXCLUDED.reinicia_en ELSE l.reinicia_en END
                RETURNING intentos
                """, Integer.class, key, utc(reset), utc(now), utc(now));
    }

    public void clearAttempts(String key) {
        jdbc.update("DELETE FROM asistencia_qr.limite_acceso WHERE clave=?", key);
    }

    public void clean(Instant now) {
        jdbc.update("DELETE FROM asistencia_qr.limite_acceso WHERE reinicia_en <= ?", utc(now));
        jdbc.update("DELETE FROM asistencia_qr.qr_laboral WHERE vence_en <= ?", utc(now));
        jdbc.update("DELETE FROM asistencia_qr.vinculo_qr WHERE vence_en <= ?", utc(now));
        jdbc.update("DELETE FROM asistencia_qr.confirmacion_carne WHERE vence_en <= ?", utc(now));
        jdbc.update("""
                UPDATE asistencia_qr.envio_correo e SET token_protegido=NULL, estado='ERROR'
                FROM asistencia_qr.invitacion i WHERE i.id=e.id AND i.vence_en <= ? AND e.token_protegido IS NOT NULL
                """, utc(now));
    }

    public void remember(String hash, String dni, Instant expiry, String ip) {
        jdbc.update("INSERT INTO asistencia_qr.vinculo_qr VALUES (?,?,?,?)", hash, dni, utc(expiry), ip);
    }

    public Optional<Link> link(String hash, Instant now) {
        return jdbc.query("""
                SELECT v.dni,v.vence_en,v.ip_acceso FROM asistencia_qr.vinculo_qr v
                JOIN asistencia_qr.cuenta c USING(dni) JOIN asistencia_qr.trabajador t USING(dni)
                WHERE v.token_hash=? AND v.vence_en>? AND c.activa AND t.pin_activado
                FOR SHARE OF v,c
                """, (r, i) -> new Link(r.getString("dni"), instant(r, "vence_en"), r.getString("ip_acceso")),
                hash, utc(now)).stream().findFirst();
    }

    public void revokeLink(String hash, String dni) {
        jdbc.update("DELETE FROM asistencia_qr.vinculo_qr WHERE token_hash=? AND dni=?", hash, dni);
    }

    public void revokeAllLinks(String dni) {
        jdbc.update("DELETE FROM asistencia_qr.vinculo_qr WHERE dni=?", dni);
    }

    public void mobileCode(String hash, String link, Instant expiry, String ip) {
        jdbc.update("""
                INSERT INTO asistencia_qr.qr_laboral(token_hash,vinculo_hash,vence_en,ip_emision)
                VALUES (?,?,?,?)
                """, hash, link, utc(expiry), ip);
    }

    public Optional<MobileCode> mobileCode(String hash, Instant now) {
        return jdbc.query("""
                SELECT v.dni,q.vence_en,q.usado_en,coalesce(q.ip_emision,v.ip_acceso) AS ip
                FROM asistencia_qr.qr_laboral q JOIN asistencia_qr.vinculo_qr v ON v.token_hash=q.vinculo_hash
                WHERE q.token_hash=? AND q.vence_en>? AND v.vence_en>?
                """, (r, i) -> new MobileCode(r.getString("dni"), instant(r, "vence_en"),
                instant(r, "usado_en"), r.getString("ip")), hash, utc(now), utc(now)).stream().findFirst();
    }

    public boolean consumeMobileCode(String hash, Instant now) {
        return jdbc.update("""
                UPDATE asistencia_qr.qr_laboral SET usado_en=? WHERE token_hash=? AND usado_en IS NULL AND vence_en>?
                """, utc(now), hash, utc(now)) == 1;
    }

    public Format format() {
        return jdbc.queryForObject("""
                SELECT id,ancho_mm,alto_mm,marca FROM asistencia_qr.formato_carne
                WHERE activo ORDER BY id DESC LIMIT 1
                """, (r, i) -> new Format(r.getShort(1), r.getFloat(2), r.getFloat(3), r.getString(4)));
    }

    public Optional<Card> activeCard(String dni) {
        return jdbc.query("""
                SELECT id,dni,foto_id,COALESCE(foto_pdf_id,foto_id) AS foto_pdf_id,pdf,revocado_en
                FROM asistencia_qr.carne WHERE dni=? AND revocado_en IS NULL
                """, JdbcCredentials::card, dni).stream().findFirst();
    }

    public Optional<Card> readCard(String hash) {
        return jdbc.query("""
                SELECT id,dni,foto_id,COALESCE(foto_pdf_id,foto_id) AS foto_pdf_id,NULL::bytea AS pdf,revocado_en
                FROM asistencia_qr.carne WHERE token_hash=? AND revocado_en IS NULL
                """, JdbcCredentials::card, hash).stream().findFirst();
    }

    public Optional<Card> inspectCard(UUID id) {
        return jdbc.query("""
                SELECT id,dni,foto_id,COALESCE(foto_pdf_id,foto_id) AS foto_pdf_id,NULL::bytea AS pdf,revocado_en
                FROM asistencia_qr.carne WHERE id=?
                """, JdbcCredentials::card, id).stream().findFirst();
    }

    public void saveCard(Card card, short template, String hash, Instant now) {
        jdbc.update("""
                INSERT INTO asistencia_qr.carne (id,dni,formato_id,foto_id,foto_pdf_id,token_hash,pdf,emitido_en)
                VALUES (?,?,?,?,?,?,?,?)
                """, card.id(), card.dni(), template, card.foto(), card.fotoPdf(), hash, card.pdf(), utc(now));
    }

    public void updateCardPhoto(Card card) {
        jdbc.update("""
                UPDATE asistencia_qr.carne SET foto_id=?,foto_pdf_id=?,pdf=? WHERE id=? AND revocado_en IS NULL
                """, card.foto(), card.fotoPdf(), card.pdf(), card.id());
    }

    public void revokeCard(String dni, Instant now) {
        jdbc.update("UPDATE asistencia_qr.carne SET revocado_en=? WHERE dni=? AND revocado_en IS NULL", utc(now), dni);
    }

    public void revokeInvitations(String dni, Instant now) {
        jdbc.update("""
                WITH revoked AS (
                  UPDATE asistencia_qr.invitacion SET revocada_en=?
                  WHERE dni=? AND utilizada_en IS NULL AND revocada_en IS NULL RETURNING id
                )
                UPDATE asistencia_qr.envio_correo e SET token_protegido=NULL, actualizado_en=?
                FROM revoked r WHERE e.id=r.id
                """, utc(now), dni, utc(now));
    }

    public void invite(UUID id, String dni, String email, String hash, boolean reset, Instant now,
                       Instant expiry, UUID card, byte[] envelope, String status) {
        jdbc.update("""
                INSERT INTO asistencia_qr.invitacion
                    (id,dni,correo,token_hash,emitida_en,vence_en,es_restablecimiento)
                VALUES (?,?,?,?,?,?,?)
                """, id, dni, email, hash, utc(now), utc(expiry), reset);
        jdbc.update("""
                INSERT INTO asistencia_qr.envio_correo(id,carne_id,token_protegido,estado,actualizado_en)
                VALUES (?,?,?,?,?)
                """, id, card, envelope, status, utc(now));
    }

    public Optional<Invitation> invitation(String hash) {
        return jdbc.query("""
                SELECT * FROM asistencia_qr.invitacion WHERE token_hash=?
                """, JdbcCredentials::invitation, hash).stream().findFirst();
    }

    public boolean useInvitation(UUID id, Instant now) {
        int changed = jdbc.update("""
                UPDATE asistencia_qr.invitacion SET utilizada_en=?
                WHERE id=? AND utilizada_en IS NULL AND revocada_en IS NULL AND vence_en>?
                """, utc(now), id, utc(now));
        if (changed == 1) {
            jdbc.update("UPDATE asistencia_qr.envio_correo SET token_protegido=NULL WHERE id=?", id);
        }
        return changed == 1;
    }

    public Optional<MailJob> lockMail(UUID id, Instant now) {
        return jdbc.query("""
                SELECT e.id,i.correo,e.token_protegido,c.pdf,i.vence_en
                FROM asistencia_qr.envio_correo e JOIN asistencia_qr.invitacion i ON e.id=i.id
                LEFT JOIN asistencia_qr.carne c ON c.id=e.carne_id
                WHERE e.id=? AND e.token_protegido IS NOT NULL AND i.revocada_en IS NULL
                  AND i.utilizada_en IS NULL AND i.vence_en>? AND (c.id IS NULL OR c.revocado_en IS NULL)
                FOR UPDATE OF e
                """, (r, at) -> new MailJob(id, r.getString("correo"), r.getBytes("token_protegido"),
                r.getBytes("pdf"), instant(r, "vence_en")), id, utc(now)).stream().findFirst();
    }

    public String updateMail(UUID id, boolean sent, Instant when) {
        String status = sent ? "ENVIADO" : "ERROR";
        jdbc.update("""
                UPDATE asistencia_qr.envio_correo SET estado=?, intentos=intentos+1, actualizado_en=?,
                  token_protegido=CASE WHEN ? THEN NULL ELSE token_protegido END
                WHERE id=? AND token_protegido IS NOT NULL
                """, status, utc(when), sent, id);
        return status;
    }

    public Optional<UUID> latestMail(String dni) {
        return jdbc.query("""
                SELECT e.id FROM asistencia_qr.envio_correo e JOIN asistencia_qr.invitacion i ON e.id=i.id
                WHERE i.dni=? AND i.revocada_en IS NULL ORDER BY i.emitida_en DESC LIMIT 1
                """, (r, at) -> r.getObject("id", UUID.class), dni).stream().findFirst();
    }

    private static Card card(ResultSet row, int at) throws SQLException {
        return new Card(row.getObject("id", UUID.class), row.getString("dni"), row.getObject("foto_id", UUID.class),
                row.getObject("foto_pdf_id", UUID.class), row.getBytes("pdf"), instant(row, "revocado_en"));
    }

    private static Invitation invitation(ResultSet row, int at) throws SQLException {
        return new Invitation(row.getObject("id", UUID.class), row.getString("dni"), row.getString("correo"),
                instant(row, "vence_en"), instant(row, "utilizada_en"), instant(row, "revocada_en"),
                row.getBoolean("es_restablecimiento"));
    }
}
