-- add-informe-vehiculo: «Informe Motoria» del vehículo. El informe COMPONE fuentes que ya existen (Registro por Credid
-- o PDF, anuncios, inspecciones, tarjeta TIVE, precio justo); aquí solo se agrega lo que faltaba guardar.

-- 1. Datos opcionales del Registro cuyo campo en la respuesta de Credid NO está confirmado (cantidad de traspasos, fecha
--    de inscripción, anotación por colisión, anotaciones): se guardan solo cuando el nombre del campo está configurado
--    (motoria.vehicle.registry.credid.*-field, vacíos por defecto) y la respuesta lo trae. Texto tal cual lo envía el
--    Registro, nunca interpretado. Una fila por vehículo y dato: la consulta más reciente reemplaza la anterior.
--    Fuente CREDID, o DEMO para los datos ficticios de la semilla del demo.
CREATE TABLE IF NOT EXISTS vehicle.registry_extra (
    vehicle_id  uuid          NOT NULL,
    extra_key   varchar(30)   NOT NULL,
    extra_value varchar(1000) NOT NULL,
    source      varchar(10)   NOT NULL,
    observed_at timestamptz   NOT NULL,
    created_at  timestamptz   NOT NULL,
    created_by  varchar(255)  NOT NULL,
    updated_at  timestamptz   NOT NULL,
    updated_by  varchar(255)  NOT NULL,
    CONSTRAINT registry_extra_pkey PRIMARY KEY (vehicle_id, extra_key),
    CONSTRAINT registry_extra_vehicle_fk FOREIGN KEY (vehicle_id) REFERENCES vehicle.vehicle (id),
    CONSTRAINT registry_extra_key_ck CHECK (extra_key IN ('TRANSFER_COUNT', 'REGISTRATION_DATE',
                                                          'COLLISION_ANNOTATION', 'ANNOTATIONS')),
    CONSTRAINT registry_extra_source_ck CHECK (source IN ('CREDID', 'DEMO'))
);

-- 2. Caché de la decodificación del VIN y de los retiros de fábrica (recalls) de la NHTSA de EE. UU. (servicios
--    públicos vPIC y api.nhtsa.gov). Una fila por VIN: no se vuelve a consultar el mismo VIN hasta expires_at
--    (motoria.vehicle-report.vin.cache-days; una consulta fallida se reintenta antes). decoded y recalls guardan la
--    vista normalizada por Motoria (JSON), no la respuesta cruda. provider NHTSA o DEMO (datos de EJEMPLO de la semilla
--    o del adaptador de demostración, nunca presentados como de la NHTSA).
CREATE SCHEMA IF NOT EXISTS vehiclereport;

CREATE TABLE IF NOT EXISTS vehiclereport.vin_lookup (
    vin             varchar(17)  NOT NULL,
    provider        varchar(10)  NOT NULL,
    decode_outcome  varchar(12)  NOT NULL,
    decoded         text,
    recalls_outcome varchar(12)  NOT NULL,
    recalls         text,
    fetched_at      timestamptz  NOT NULL,
    expires_at      timestamptz  NOT NULL,
    created_at      timestamptz  NOT NULL,
    created_by      varchar(255) NOT NULL,
    updated_at      timestamptz  NOT NULL,
    updated_by      varchar(255) NOT NULL,
    CONSTRAINT vin_lookup_pkey PRIMARY KEY (vin),
    CONSTRAINT vin_lookup_provider_ck CHECK (provider IN ('NHTSA', 'DEMO')),
    CONSTRAINT vin_lookup_decode_ck CHECK (decode_outcome IN ('DECODED', 'NO_DATA', 'FAILED')),
    CONSTRAINT vin_lookup_recalls_ck CHECK (recalls_outcome IN ('FOUND', 'NO_DATA', 'FAILED', 'NOT_ASKED'))
);

CREATE INDEX IF NOT EXISTS vin_lookup_fetched_ix ON vehiclereport.vin_lookup (fetched_at DESC);
