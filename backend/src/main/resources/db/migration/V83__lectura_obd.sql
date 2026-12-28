-- add-lectura-obd: reading of the workshop's OBD scanner report, catalog of trouble codes by make and OBD print-out.
--
-- 1. catalog.dtc_code: description in Spanish of each trouble code, by protocol (OBD_I or OBD_II; OBD_II includes
--    EOBD and JOBD) and by make of the vehicle catalog (FK to catalog.make). Only the generic OBD-II codes of the
--    standard have no make. year_from / year_to are optional (a make may change its OBD-I codes between years). The
--    severity is optional: without it, Motoria's own rules decide (DtcSeverityPolicy). Lookup for a vehicle: the
--    make's entry covering the year, then the generic one (OBD-II only).
--    The full SAE J2012-DA list and the manufacturer lists are loaded later with the backoffice importer; this
--    migration seeds 46 frequent generic OBD-II codes and a few illustrative make codes whose descriptions
--    were written by Motoria for the demo, not copied from the standard nor from manufacturer tables.
-- 2. catalog.obd_make_setting: first model year with OBD-II of a make, when it differs from the general cut
--    (motoria.inspection.obd.obd2-from-year, 1996). A side table, so catalog.make is not altered.
-- 3. inspection.obd_report: the scanner report of any scanner (CSV, TXT, PDF, photo or pasted text) imported into an
--    inspection, kept as private evidence, with whether the AI reading was used (photo, scanned PDF, unreadable text).
-- 4. inspection.obd_code: protocol, state, failure byte, resolved severity/system/catalog description, origin (MANUAL,
--    RULES or AI) and report. description keeps the scanner's (or the workshop's) own text as written.
-- The catalog tables live in the catalog schema (FK to catalog.make inside the schema); the inspection module reads
-- them through DtcCatalogPort, never by SQL.

CREATE TABLE catalog.dtc_code (
    id             uuid          NOT NULL,
    protocol       varchar(8)    NOT NULL,
    make_code      varchar(40),
    year_from      integer,
    year_to        integer,
    code           varchar(5)    NOT NULL,
    system         varchar(12),
    description_es varchar(300)  NOT NULL,
    severity       varchar(10),
    source         varchar(120)  NOT NULL,
    active         boolean       NOT NULL,
    created_at     timestamptz   NOT NULL,
    created_by     varchar(255)  NOT NULL,
    updated_at     timestamptz   NOT NULL,
    updated_by     varchar(255)  NOT NULL,
    CONSTRAINT dtc_code_pkey PRIMARY KEY (id),
    CONSTRAINT dtc_code_make_fk FOREIGN KEY (make_code) REFERENCES catalog.make (code),
    CONSTRAINT dtc_code_protocol_ck CHECK (protocol IN ('OBD_I', 'OBD_II')),
    CONSTRAINT dtc_code_code_ck CHECK (
        (protocol = 'OBD_II' AND code ~ '^[PBCU][0-3][0-9A-F]{3}$')
        OR (protocol = 'OBD_I' AND code ~ '^[0-9]{2,4}$')),
    CONSTRAINT dtc_code_make_ck CHECK (make_code IS NOT NULL OR protocol = 'OBD_II'),
    CONSTRAINT dtc_code_years_ck CHECK ((year_from IS NULL OR year_from BETWEEN 1950 AND 2100)
        AND (year_to IS NULL OR year_to BETWEEN 1950 AND 2100)
        AND (year_from IS NULL OR year_to IS NULL OR year_from <= year_to)),
    CONSTRAINT dtc_code_system_ck CHECK (system IS NULL OR system IN ('POWERTRAIN', 'CHASSIS', 'BODY', 'NETWORK')),
    CONSTRAINT dtc_code_severity_ck CHECK (severity IS NULL OR severity IN ('CRITICAL', 'HIGH', 'MEDIUM', 'LOW', 'INFO'))
);

-- One entry per protocol, make, code and range of years (the generic entry has no make).
CREATE UNIQUE INDEX ux_catalog_dtc_code_key ON catalog.dtc_code
    (protocol, COALESCE(make_code, ''), code, COALESCE(year_from, 0), COALESCE(year_to, 0));
-- Lookup of a report's codes (CatalogDtcCodeRepository.listActiveFor) and the codes of a make (backoffice filter).
CREATE INDEX ix_catalog_dtc_code_code ON catalog.dtc_code (code, protocol) WHERE active;
CREATE INDEX ix_catalog_dtc_code_make ON catalog.dtc_code (make_code, protocol);
CREATE INDEX ix_catalog_dtc_code_source ON catalog.dtc_code (source);

CREATE TABLE catalog.obd_make_setting (
    make_code      varchar(40)   NOT NULL,
    obd2_from_year integer       NOT NULL,
    created_at     timestamptz   NOT NULL,
    created_by     varchar(255)  NOT NULL,
    updated_at     timestamptz   NOT NULL,
    updated_by     varchar(255)  NOT NULL,
    CONSTRAINT obd_make_setting_pkey PRIMARY KEY (make_code),
    CONSTRAINT obd_make_setting_make_fk FOREIGN KEY (make_code) REFERENCES catalog.make (code),
    CONSTRAINT obd_make_setting_year_ck CHECK (obd2_from_year BETWEEN 1980 AND 2030)
);

CREATE TABLE inspection.obd_report (
    id            uuid          NOT NULL,
    inspection_id uuid          NOT NULL,
    storage_key   varchar(200)  NOT NULL,
    file_name     varchar(200),
    content_type  varchar(60)   NOT NULL,
    size_bytes    integer       NOT NULL,
    sha256        varchar(64)   NOT NULL,
    protocol      varchar(8)    NOT NULL,
    detected_vin  varchar(17),
    detected_km   integer,
    ai_used       boolean       NOT NULL,
    ai_inference_id uuid,
    code_count    integer       NOT NULL,
    no_codes      boolean       NOT NULL,
    uploaded_by   uuid          NOT NULL,
    created_at    timestamptz   NOT NULL,
    created_by    varchar(255)  NOT NULL,
    updated_at    timestamptz   NOT NULL,
    updated_by    varchar(255)  NOT NULL,
    CONSTRAINT obd_report_pkey PRIMARY KEY (id),
    CONSTRAINT obd_report_inspection_fk FOREIGN KEY (inspection_id) REFERENCES inspection.inspection (id),
    CONSTRAINT obd_report_storage_key_uk UNIQUE (storage_key),
    CONSTRAINT obd_report_protocol_ck CHECK (protocol IN ('OBD_I', 'OBD_II')),
    CONSTRAINT obd_report_counts_ck CHECK (code_count >= 0 AND size_bytes >= 0 AND no_codes = (code_count = 0))
);

CREATE INDEX ix_obd_report_inspection ON inspection.obd_report (inspection_id, created_at);

ALTER TABLE inspection.obd_code
    ADD COLUMN protocol            varchar(8)   NOT NULL DEFAULT 'OBD_II',
    ADD COLUMN status              varchar(12)  NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN fault_byte          varchar(2),
    ADD COLUMN severity            varchar(10),
    ADD COLUMN system              varchar(12),
    ADD COLUMN catalog_description varchar(300),
    ADD COLUMN catalog_source      varchar(120),
    ADD COLUMN severity_rule       varchar(20),
    ADD COLUMN origin              varchar(16)  NOT NULL DEFAULT 'MANUAL',
    ADD COLUMN report_id           uuid;

ALTER TABLE inspection.obd_code
    ADD CONSTRAINT obd_code_protocol_ck CHECK (protocol IN ('OBD_I', 'OBD_II')),
    ADD CONSTRAINT obd_code_status_ck CHECK (status IN ('ACTIVE', 'PERMANENT', 'PENDING', 'HISTORY', 'UNKNOWN')),
    ADD CONSTRAINT obd_code_severity_ck CHECK (severity IS NULL OR severity IN ('CRITICAL', 'HIGH', 'MEDIUM', 'LOW', 'INFO')),
    ADD CONSTRAINT obd_code_system_ck CHECK (system IS NULL OR system IN ('POWERTRAIN', 'CHASSIS', 'BODY', 'NETWORK')),
    ADD CONSTRAINT obd_code_origin_ck CHECK (origin IN ('MANUAL', 'RULES', 'AI')),
    ADD CONSTRAINT obd_code_fault_byte_ck CHECK (fault_byte IS NULL OR fault_byte ~ '^[0-9A-F]{2}$'),
    ADD CONSTRAINT obd_code_report_fk FOREIGN KEY (report_id) REFERENCES inspection.obd_report (id);

-- Generic OBD-II codes, descriptions written by Motoria for the demo.
INSERT INTO catalog.dtc_code (id, protocol, make_code, year_from, year_to, code, system, description_es, severity, source, active, created_at, created_by, updated_at, updated_by)
VALUES
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0010', 'POWERTRAIN', 'Circuito del actuador de posición del árbol de levas (banco 1)', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0011', 'POWERTRAIN', 'Avance del árbol de levas fuera de lo esperado (banco 1)', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0087', 'POWERTRAIN', 'Presión del riel de combustible demasiado baja', 'HIGH', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0101', 'POWERTRAIN', 'Lectura del sensor de flujo de aire (MAF) fuera de rango', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0113', 'POWERTRAIN', 'Sensor de temperatura del aire de admisión con señal alta', 'LOW', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0117', 'POWERTRAIN', 'Sensor de temperatura del refrigerante con señal baja', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0118', 'POWERTRAIN', 'Sensor de temperatura del refrigerante con señal alta', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0128', 'POWERTRAIN', 'El motor tarda en llegar a la temperatura de trabajo (posible termostato)', 'LOW', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0130', 'POWERTRAIN', 'Falla en el circuito del sensor de oxígeno, banco 1 sensor 1', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0133', 'POWERTRAIN', 'Respuesta lenta del sensor de oxígeno, banco 1 sensor 1', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0171', 'POWERTRAIN', 'Mezcla de combustible demasiado pobre (banco 1)', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0172', 'POWERTRAIN', 'Mezcla de combustible demasiado rica (banco 1)', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0174', 'POWERTRAIN', 'Mezcla de combustible demasiado pobre (banco 2)', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0217', 'POWERTRAIN', 'Sobrecalentamiento del motor', 'CRITICAL', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0300', 'POWERTRAIN', 'Falla de encendido en varios cilindros', 'HIGH', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0301', 'POWERTRAIN', 'Falla de encendido en el cilindro 1', 'HIGH', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0302', 'POWERTRAIN', 'Falla de encendido en el cilindro 2', 'HIGH', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0303', 'POWERTRAIN', 'Falla de encendido en el cilindro 3', 'HIGH', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0304', 'POWERTRAIN', 'Falla de encendido en el cilindro 4', 'HIGH', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0325', 'POWERTRAIN', 'Falla en el circuito del sensor de detonación (banco 1)', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0335', 'POWERTRAIN', 'Sin señal correcta del sensor de posición del cigüeñal', 'HIGH', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0340', 'POWERTRAIN', 'Falla en el circuito del sensor de posición del árbol de levas', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0401', 'POWERTRAIN', 'Flujo insuficiente de recirculación de gases de escape (EGR)', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0420', 'POWERTRAIN', 'Eficiencia del catalizador por debajo del mínimo (banco 1)', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0430', 'POWERTRAIN', 'Eficiencia del catalizador por debajo del mínimo (banco 2)', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0440', 'POWERTRAIN', 'Falla en el control de vapores de combustible (EVAP)', 'LOW', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0442', 'POWERTRAIN', 'Fuga pequeña en el sistema de vapores de combustible (EVAP)', 'LOW', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0455', 'POWERTRAIN', 'Fuga grande en el sistema de vapores de combustible (EVAP)', 'LOW', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0456', 'POWERTRAIN', 'Fuga muy pequeña en el sistema de vapores de combustible (EVAP)', 'LOW', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0500', 'POWERTRAIN', 'Falla del sensor de velocidad del vehículo', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0505', 'POWERTRAIN', 'Falla del control de la marcha mínima', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0524', 'POWERTRAIN', 'Presión de aceite del motor demasiado baja', 'CRITICAL', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0562', 'POWERTRAIN', 'Voltaje del sistema eléctrico bajo', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0700', 'POWERTRAIN', 'La transmisión reporta una falla (revise el módulo de la transmisión)', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0715', 'POWERTRAIN', 'Falla del sensor de velocidad de entrada de la transmisión', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'P0741', 'POWERTRAIN', 'El embrague del convertidor de par no acopla como se espera', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'C0035', 'CHASSIS', 'Falla del sensor de velocidad de la rueda delantera izquierda', 'HIGH', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'C0040', 'CHASSIS', 'Falla del sensor de velocidad de la rueda delantera derecha', 'HIGH', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'C0110', 'CHASSIS', 'Falla en el circuito de la bomba del sistema ABS', 'HIGH', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'B0001', 'BODY', 'Falla en el circuito de activación de la bolsa de aire del conductor', 'CRITICAL', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'B0010', 'BODY', 'Falla en el circuito de activación de la bolsa de aire del acompañante', 'CRITICAL', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'U0001', 'NETWORK', 'Falla en la red de comunicación de alta velocidad (CAN)', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'U0100', 'NETWORK', 'Sin comunicación con el módulo de control del motor', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'U0101', 'NETWORK', 'Sin comunicación con el módulo de la transmisión', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'U0121', 'NETWORK', 'Sin comunicación con el módulo del ABS', 'MEDIUM', 'Motoria (demo)', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'OBD_II', NULL, NULL, NULL, 'U0151', 'NETWORK', 'Sin comunicación con el módulo de las bolsas de aire', 'HIGH', 'Motoria (demo)', true, now(), 'system', now(), 'system')
ON CONFLICT DO NOTHING;

-- Illustrative make codes (OBD-II of the manufacturer and OBD-I), only when the make exists in the catalog.
INSERT INTO catalog.dtc_code (id, protocol, make_code, year_from, year_to, code, system, description_es, severity, source, active, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'OBD_II', m.code, NULL, NULL, 'P1100', 'POWERTRAIN', 'Código propio de la marca: falla en un sensor del sistema de admisión (ejemplo ilustrativo)', 'MEDIUM', 'Motoria (demo) — ilustrativo, no oficial', true, now(), 'system', now(), 'system'
FROM catalog.make m WHERE m.code = 'MITSUBISHI'
ON CONFLICT DO NOTHING;
INSERT INTO catalog.dtc_code (id, protocol, make_code, year_from, year_to, code, system, description_es, severity, source, active, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'OBD_II', m.code, NULL, NULL, 'P1500', 'POWERTRAIN', 'Código propio de la marca: falla en el circuito de carga del alternador (ejemplo ilustrativo)', 'LOW', 'Motoria (demo) — ilustrativo, no oficial', true, now(), 'system', now(), 'system'
FROM catalog.make m WHERE m.code = 'MITSUBISHI'
ON CONFLICT DO NOTHING;
INSERT INTO catalog.dtc_code (id, protocol, make_code, year_from, year_to, code, system, description_es, severity, source, active, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'OBD_II', m.code, NULL, NULL, 'P1300', 'POWERTRAIN', 'Código propio de la marca: falla en el circuito de encendido (ejemplo ilustrativo)', 'HIGH', 'Motoria (demo) — ilustrativo, no oficial', true, now(), 'system', now(), 'system'
FROM catalog.make m WHERE m.code = 'TOYOTA'
ON CONFLICT DO NOTHING;
INSERT INTO catalog.dtc_code (id, protocol, make_code, year_from, year_to, code, system, description_es, severity, source, active, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'OBD_II', m.code, NULL, NULL, 'B1000', 'BODY', 'Código propio de la marca: falla interna del módulo de bolsas de aire (ejemplo ilustrativo)', 'CRITICAL', 'Motoria (demo) — ilustrativo, no oficial', true, now(), 'system', now(), 'system'
FROM catalog.make m WHERE m.code = 'NISSAN'
ON CONFLICT DO NOTHING;
INSERT INTO catalog.dtc_code (id, protocol, make_code, year_from, year_to, code, system, description_es, severity, source, active, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'OBD_I', m.code, 1987, 1995, '12', NULL, 'Falla en el sensor de flujo de aire (ejemplo ilustrativo)', 'MEDIUM', 'Motoria (demo) — ilustrativo, no oficial', true, now(), 'system', now(), 'system'
FROM catalog.make m WHERE m.code = 'NISSAN'
ON CONFLICT DO NOTHING;
INSERT INTO catalog.dtc_code (id, protocol, make_code, year_from, year_to, code, system, description_es, severity, source, active, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'OBD_I', m.code, 1987, 1995, '21', NULL, 'Falla en la señal de encendido (ejemplo ilustrativo)', 'HIGH', 'Motoria (demo) — ilustrativo, no oficial', true, now(), 'system', now(), 'system'
FROM catalog.make m WHERE m.code = 'NISSAN'
ON CONFLICT DO NOTHING;
INSERT INTO catalog.dtc_code (id, protocol, make_code, year_from, year_to, code, system, description_es, severity, source, active, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'OBD_I', m.code, 1987, 1995, '55', NULL, 'El módulo no detecta fallas (ejemplo ilustrativo)', 'INFO', 'Motoria (demo) — ilustrativo, no oficial', true, now(), 'system', now(), 'system'
FROM catalog.make m WHERE m.code = 'NISSAN'
ON CONFLICT DO NOTHING;
INSERT INTO catalog.dtc_code (id, protocol, make_code, year_from, year_to, code, system, description_es, severity, source, active, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'OBD_I', m.code, 1988, 1995, '12', NULL, 'Sin señal de revoluciones del motor (ejemplo ilustrativo)', 'HIGH', 'Motoria (demo) — ilustrativo, no oficial', true, now(), 'system', now(), 'system'
FROM catalog.make m WHERE m.code = 'TOYOTA'
ON CONFLICT DO NOTHING;
INSERT INTO catalog.dtc_code (id, protocol, make_code, year_from, year_to, code, system, description_es, severity, source, active, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'OBD_I', m.code, 1988, 1995, '13', NULL, 'Señal de revoluciones irregular (ejemplo ilustrativo)', 'MEDIUM', 'Motoria (demo) — ilustrativo, no oficial', true, now(), 'system', now(), 'system'
FROM catalog.make m WHERE m.code = 'TOYOTA'
ON CONFLICT DO NOTHING;
INSERT INTO catalog.dtc_code (id, protocol, make_code, year_from, year_to, code, system, description_es, severity, source, active, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'OBD_I', m.code, 1988, 1995, '31', NULL, 'Falla en el sensor de presión o flujo de aire de admisión (ejemplo ilustrativo)', 'MEDIUM', 'Motoria (demo) — ilustrativo, no oficial', true, now(), 'system', now(), 'system'
FROM catalog.make m WHERE m.code = 'TOYOTA'
ON CONFLICT DO NOTHING;
