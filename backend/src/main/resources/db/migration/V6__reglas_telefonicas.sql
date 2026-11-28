ALTER TABLE asistencia_qr.prefijo_telefonico
    ADD COLUMN regiones text[] NOT NULL DEFAULT '{}',
    ADD COLUMN longitudes integer[] NOT NULL DEFAULT ARRAY[5,6,7,8,9,10,11,12,13,14],
    ADD COLUMN patron_nacional text,
    ADD COLUMN ayuda text,
    ADD CONSTRAINT prefijo_longitudes_validas CHECK (
        cardinality(longitudes) > 0 AND longitudes <@ ARRAY[5,6,7,8,9,10,11,12,13,14]
    );

UPDATE asistencia_qr.prefijo_telefonico AS prefijo
SET regiones = reglas.regiones, longitudes = reglas.longitudes,
    patron_nacional = reglas.patron_nacional, ayuda = reglas.ayuda
FROM (VALUES
    ('+51', ARRAY['PE'], ARRAY[8,9], '9[0-9]{8}|[1-8][0-9]{7}',
        'En Perú usa 9 dígitos para un móvil o 8 para un fijo con código de área.'),
    ('+54', ARRAY['AR'], ARRAY[10,11], NULL, NULL),
    ('+591', ARRAY['BO'], ARRAY[8], NULL, NULL),
    ('+55', ARRAY['BR'], ARRAY[10,11], NULL, NULL),
    ('+56', ARRAY['CL'], ARRAY[9], NULL, NULL),
    ('+57', ARRAY['CO'], ARRAY[8,10], NULL, NULL),
    ('+593', ARRAY['EC'], ARRAY[8,9], NULL, NULL),
    ('+34', ARRAY['ES'], ARRAY[9], NULL, NULL),
    ('+1', ARRAY['US','CA'], ARRAY[10], NULL, NULL),
    ('+52', ARRAY['MX'], ARRAY[10], NULL, NULL),
    ('+595', ARRAY['PY'], ARRAY[7,8,9], NULL, NULL),
    ('+598', ARRAY['UY'], ARRAY[8], NULL, NULL),
    ('+58', ARRAY['VE'], ARRAY[10], NULL, NULL)
) AS reglas(prefijo, regiones, longitudes, patron_nacional, ayuda)
WHERE prefijo.prefijo = reglas.prefijo;

CREATE FUNCTION asistencia_qr.validar_telefono_trabajador() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    regla asistencia_qr.prefijo_telefonico%ROWTYPE;
BEGIN
    IF NEW.telefono IS NULL OR (TG_OP = 'UPDATE' AND
        (NEW.prefijo, NEW.telefono) IS NOT DISTINCT FROM (OLD.prefijo, OLD.telefono)) THEN
        RETURN NEW;
    END IF;

    SELECT * INTO regla FROM asistencia_qr.prefijo_telefonico WHERE prefijo = NEW.prefijo;
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE = '23514', CONSTRAINT = 'trabajador_telefono_valido',
            MESSAGE = 'Selecciona el código de país del teléfono.';
    END IF;

    IF NEW.telefono !~ '^[0-9]+$'
        OR NOT (length(NEW.telefono) = ANY(regla.longitudes))
        OR length(regla.prefijo) - 1 + length(NEW.telefono) > 15
        OR (regla.patron_nacional IS NOT NULL AND NEW.telefono !~ ('^(' || regla.patron_nacional || ')$')) THEN
        RAISE EXCEPTION USING ERRCODE = '23514', CONSTRAINT = 'trabajador_telefono_valido',
            MESSAGE = coalesce(regla.ayuda, 'Revisa la longitud del teléfono y su código de país.');
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trabajador_telefono_valido
BEFORE INSERT OR UPDATE OF prefijo, telefono ON asistencia_qr.trabajador
FOR EACH ROW EXECUTE FUNCTION asistencia_qr.validar_telefono_trabajador();
