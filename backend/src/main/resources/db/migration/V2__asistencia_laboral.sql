ALTER TABLE asistencia_qr.cuenta DROP CONSTRAINT IF EXISTS cuenta_rol_check;
ALTER TABLE asistencia_qr.cuenta ADD CONSTRAINT cuenta_rol_check CHECK (rol IN ('ADMINISTRADOR', 'PERSONA', 'PORTERO'));
DROP INDEX IF EXISTS asistencia_qr.cuenta_admin_unico;

CREATE TABLE asistencia_qr.rol (
    id varchar(20) PRIMARY KEY
);
CREATE TABLE asistencia_qr.permiso (
    id varchar(30) PRIMARY KEY
);
CREATE TABLE asistencia_qr.rol_permiso (
    rol varchar(20) REFERENCES asistencia_qr.rol(id),
    permiso varchar(30) REFERENCES asistencia_qr.permiso(id),
    PRIMARY KEY (rol, permiso)
);
CREATE TABLE asistencia_qr.cuenta_rol (
    dni varchar(8) REFERENCES asistencia_qr.cuenta(dni) ON DELETE CASCADE,
    rol varchar(20) REFERENCES asistencia_qr.rol(id),
    PRIMARY KEY (dni, rol)
);
INSERT INTO asistencia_qr.rol VALUES ('ADMINISTRADOR'), ('PERSONA'), ('PORTERO');
INSERT INTO asistencia_qr.permiso VALUES ('PERSONAS'), ('MARCACION'), ('MIS_ASISTENCIAS'), ('REPORTES');
INSERT INTO asistencia_qr.rol_permiso VALUES
    ('ADMINISTRADOR', 'PERSONAS'), ('ADMINISTRADOR', 'MARCACION'), ('ADMINISTRADOR', 'REPORTES'),
    ('PERSONA', 'MIS_ASISTENCIAS'), ('PORTERO', 'MARCACION');
INSERT INTO asistencia_qr.cuenta_rol (dni, rol) SELECT dni, rol FROM asistencia_qr.cuenta;

CREATE TABLE asistencia_qr.area (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre varchar(100) NOT NULL UNIQUE
);
CREATE TABLE asistencia_qr.cargo (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    area_id bigint NOT NULL REFERENCES asistencia_qr.area(id),
    nombre varchar(100) NOT NULL,
    UNIQUE (area_id, nombre),
    UNIQUE (area_id, id)
);
CREATE SEQUENCE asistencia_qr.trabajador_codigo;
CREATE TABLE asistencia_qr.trabajador (
    dni varchar(8) PRIMARY KEY REFERENCES asistencia_qr.cuenta(dni),
    codigo varchar(40) NOT NULL UNIQUE DEFAULT ('TR-' || nextval('asistencia_qr.trabajador_codigo')),
    correo varchar(254),
    nombres varchar(70),
    apellidos varchar(70),
    area_id bigint REFERENCES asistencia_qr.area(id),
    cargo_id bigint,
    prefijo varchar(6),
    telefono varchar(18),
    distrito varchar(120),
    direccion varchar(200),
    pin_activado boolean NOT NULL DEFAULT false,
    FOREIGN KEY (area_id, cargo_id) REFERENCES asistencia_qr.cargo(area_id, id),
    CHECK (cargo_id IS NULL OR area_id IS NOT NULL)
);
INSERT INTO asistencia_qr.trabajador (dni) SELECT dni FROM asistencia_qr.cuenta WHERE rol = 'PERSONA';

CREATE TABLE asistencia_qr.foto_perfil (
    id uuid PRIMARY KEY,
    dni varchar(8) NOT NULL REFERENCES asistencia_qr.trabajador(dni),
    creada_en timestamptz NOT NULL,
    aprobada boolean NOT NULL,
    UNIQUE (dni, id)
);
ALTER TABLE asistencia_qr.trabajador ADD COLUMN foto_id uuid;
ALTER TABLE asistencia_qr.trabajador ADD COLUMN foto_oficial_id uuid;
ALTER TABLE asistencia_qr.trabajador ADD FOREIGN KEY (dni, foto_id) REFERENCES asistencia_qr.foto_perfil(dni, id);
ALTER TABLE asistencia_qr.trabajador ADD FOREIGN KEY (dni, foto_oficial_id) REFERENCES asistencia_qr.foto_perfil(dni, id);

CREATE TABLE asistencia_qr.formato_carne (
    id smallint PRIMARY KEY,
    ancho_mm numeric(5,2) NOT NULL CHECK (ancho_mm > 0),
    alto_mm numeric(5,2) NOT NULL CHECK (alto_mm > 0),
    marca varchar(70) NOT NULL,
    activo boolean NOT NULL DEFAULT true
);
INSERT INTO asistencia_qr.formato_carne (id, ancho_mm, alto_mm, marca) VALUES (1, 54, 86, 'Asistencia QR');

CREATE TABLE asistencia_qr.carne (
    id uuid PRIMARY KEY,
    dni varchar(8) NOT NULL REFERENCES asistencia_qr.trabajador(dni),
    formato_id smallint NOT NULL REFERENCES asistencia_qr.formato_carne(id),
    foto_id uuid NOT NULL,
    token_hash char(64) NOT NULL UNIQUE,
    pdf bytea NOT NULL,
    emitido_en timestamptz NOT NULL,
    revocado_en timestamptz,
    FOREIGN KEY (dni, foto_id) REFERENCES asistencia_qr.foto_perfil(dni, id)
);
CREATE UNIQUE INDEX laboral_carne_actual ON asistencia_qr.carne (dni) WHERE revocado_en IS NULL;

CREATE TABLE asistencia_qr.invitacion (
    id uuid PRIMARY KEY,
    dni varchar(8) NOT NULL REFERENCES asistencia_qr.trabajador(dni),
    token_hash char(64) NOT NULL UNIQUE,
    correo varchar(254) NOT NULL,
    emitida_en timestamptz NOT NULL,
    vence_en timestamptz NOT NULL CHECK (vence_en > emitida_en),
    utilizada_en timestamptz,
    revocada_en timestamptz,
    es_restablecimiento boolean NOT NULL
);
CREATE INDEX laboral_invitacion_dni ON asistencia_qr.invitacion (dni, emitida_en DESC);

CREATE TABLE asistencia_qr.envio_correo (
    id uuid PRIMARY KEY REFERENCES asistencia_qr.invitacion(id),
    carne_id uuid REFERENCES asistencia_qr.carne(id),
    token_protegido bytea,
    estado varchar(14) NOT NULL CHECK (estado IN ('EN_COLA','ENVIADO','ERROR','VISTA_PREVIA')),
    intentos integer NOT NULL DEFAULT 0,
    actualizado_en timestamptz NOT NULL
);

CREATE TABLE asistencia_qr.limite_acceso (
    clave char(64) PRIMARY KEY,
    intentos integer NOT NULL,
    reinicia_en timestamptz NOT NULL
);
CREATE INDEX laboral_limite_vigencia ON asistencia_qr.limite_acceso (reinicia_en);

CREATE TABLE asistencia_qr.vinculo_qr (
    token_hash char(64) PRIMARY KEY,
    dni varchar(8) NOT NULL REFERENCES asistencia_qr.trabajador(dni),
    vence_en timestamptz NOT NULL,
    ip_acceso varchar(64)
);
CREATE INDEX laboral_vinculo_dni ON asistencia_qr.vinculo_qr (dni);
CREATE TABLE asistencia_qr.qr_laboral (
    token_hash char(64) PRIMARY KEY,
    vinculo_hash char(64) NOT NULL REFERENCES asistencia_qr.vinculo_qr(token_hash) ON DELETE CASCADE,
    vence_en timestamptz NOT NULL,
    usado_en timestamptz,
    ip_emision varchar(64)
);
CREATE INDEX laboral_qr_vence ON asistencia_qr.qr_laboral (vence_en);

CREATE TABLE asistencia_qr.politica_asistencia (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    desde timestamptz NOT NULL,
    sede varchar(120) NOT NULL,
    zona varchar(50) NOT NULL,
    latitud double precision NOT NULL CHECK (latitud BETWEEN -90 AND 90),
    longitud double precision NOT NULL CHECK (longitud BETWEEN -180 AND 180),
    radio_m integer NOT NULL CHECK (radio_m BETWEEN 1 AND 10000),
    inicio time NOT NULL,
    fin time NOT NULL,
    anticipacion_min integer NOT NULL CHECK (anticipacion_min BETWEEN 0 AND 240),
    tolerancia_min integer NOT NULL CHECK (tolerancia_min BETWEEN 0 AND 240)
);
CREATE TABLE asistencia_qr.horario (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    dni varchar(8) NOT NULL REFERENCES asistencia_qr.trabajador(dni),
    vigente_desde date NOT NULL
);
CREATE INDEX laboral_horario_vigente ON asistencia_qr.horario (dni, vigente_desde DESC, id DESC);
CREATE TABLE asistencia_qr.horario_dia (
    horario_id bigint REFERENCES asistencia_qr.horario(id) ON DELETE CASCADE,
    dia smallint CHECK (dia BETWEEN 1 AND 7),
    entrada time NOT NULL,
    salida time NOT NULL,
    pausa_inicio time,
    pausa_fin time,
    PRIMARY KEY (horario_id, dia),
    CHECK (entrada <> salida),
    CHECK ((pausa_inicio IS NULL) = (pausa_fin IS NULL))
);

CREATE TABLE asistencia_qr.confirmacion_carne (
    token_hash char(64) PRIMARY KEY,
    operador varchar(8) NOT NULL REFERENCES asistencia_qr.cuenta(dni),
    carne_id uuid NOT NULL REFERENCES asistencia_qr.carne(id),
    fecha date NOT NULL,
    tipo varchar(8) NOT NULL CHECK (tipo IN ('ENTRADA','SALIDA')),
    vence_en timestamptz NOT NULL
);
CREATE INDEX laboral_confirmacion_vence ON asistencia_qr.confirmacion_carne (vence_en);

CREATE TABLE asistencia_qr.asistencia_laboral (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    dni varchar(8) NOT NULL REFERENCES asistencia_qr.trabajador(dni),
    fecha date NOT NULL,
    tipo varchar(8) NOT NULL CHECK (tipo IN ('ENTRADA','SALIDA')),
    registrada_en timestamptz NOT NULL,
    minutos_tarde integer NOT NULL CHECK (minutos_tarde >= 0),
    origen varchar(8) NOT NULL CHECK (origen IN ('CARNE','CELULAR')),
    carne_id uuid REFERENCES asistencia_qr.carne(id),
    operador varchar(8) NOT NULL REFERENCES asistencia_qr.cuenta(dni),
    solicitud uuid NOT NULL,
    politica_id bigint NOT NULL REFERENCES asistencia_qr.politica_asistencia(id),
    horario_id bigint NOT NULL REFERENCES asistencia_qr.horario(id),
    ip_puesto varchar(64),
    ip_trabajador varchar(64),
    latitud double precision NOT NULL,
    longitud double precision NOT NULL,
    precision_m double precision NOT NULL,
    UNIQUE (dni, fecha, tipo),
    UNIQUE (operador, solicitud),
    CHECK ((origen = 'CARNE') = (carne_id IS NOT NULL))
);
CREATE INDEX laboral_asistencia_fecha ON asistencia_qr.asistencia_laboral (fecha, dni);
REVOKE ALL ON SCHEMA asistencia_qr FROM PUBLIC;
