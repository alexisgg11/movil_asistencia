CREATE TABLE asistencia_qr.prefijo_telefonico (
    prefijo varchar(6) PRIMARY KEY CHECK (prefijo ~ '^[+][0-9]{1,5}$'),
    pais varchar(80) NOT NULL,
    orden integer NOT NULL DEFAULT 100
);
INSERT INTO asistencia_qr.prefijo_telefonico (prefijo,pais,orden) VALUES
    ('+51','Perú',1), ('+54','Argentina',100), ('+591','Bolivia',100), ('+55','Brasil',100),
    ('+56','Chile',100), ('+57','Colombia',100), ('+593','Ecuador',100), ('+34','España',100),
    ('+1','Estados Unidos y Canadá',100), ('+52','México',100), ('+595','Paraguay',100),
    ('+598','Uruguay',100), ('+58','Venezuela',100);

