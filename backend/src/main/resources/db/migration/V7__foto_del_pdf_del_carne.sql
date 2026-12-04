ALTER TABLE asistencia_qr.carne
    ADD COLUMN foto_pdf_id uuid,
    ADD FOREIGN KEY (dni, foto_pdf_id) REFERENCES asistencia_qr.foto_perfil(dni, id);

UPDATE asistencia_qr.carne SET foto_pdf_id = foto_id;
