ALTER TABLE asistencia_qr.foto_perfil
    ADD COLUMN jpeg bytea,
    ADD CONSTRAINT foto_perfil_jpeg_tamano CHECK (jpeg IS NULL OR octet_length(jpeg) BETWEEN 4 AND 2097152);
