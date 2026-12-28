-- add-mi-garaje (Plan maestro, primeros 90 días): el propietario registra gratis su carro sin publicarlo, guarda sus
-- informes fechados, declara el vencimiento del seguro y, con permiso explícito y revocable, recibe un aviso 30 días
-- antes. Datos mínimos: placa, marca, modelo y año, apodo y kilometraje opcionales. Borrar un carro borra su historial.

ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck;
ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck CHECK (type IN ('AVAILABILITY_CHECK',
    'LISTING_PAUSED', 'SAVED_SEARCH_MATCH', 'PRICE_DROP', 'REFERRAL_REWARD', 'FEATURED_GRANTED',
    'CREDIT_APPLICATION_RECEIVED', 'CREDIT_DECISION', 'LISTING_REGISTRY_CHECKED', 'LISTING_RETURNED',
    'TRUST_SEAL_EXPIRED', 'VERIFICATION_ORDER', 'COVERAGE', 'WHATSAPP_HANDOFF', 'GARAGE_REMINDER'));

CREATE SCHEMA IF NOT EXISTS garage;

-- Un carro del garaje. «Declarado» es lo que escribió el propietario; solo el backoffice marca VERIFIED, con número de
-- póliza y fechas revisadas contra el documento emitido.
CREATE TABLE garage.car (
    id                    uuid         NOT NULL,
    owner_id              uuid         NOT NULL,
    country_code          varchar(2)   NOT NULL,
    plate                 varchar(12)  NOT NULL,
    plate_key             varchar(12)  NOT NULL,
    make_code             varchar(120),
    model_code            varchar(160),
    brand                 varchar(80),
    model                 varchar(120),
    model_year            integer,
    nickname              varchar(40),
    mileage               integer,
    insurance_expires_on  date,
    insurer               varchar(80),
    insurance_status      varchar(10),
    policy_number         varchar(60),
    policy_starts_on      date,
    insurance_verified_at timestamptz,
    insurance_verified_by varchar(255),
    version               bigint       NOT NULL DEFAULT 0,
    created_at            timestamptz  NOT NULL,
    created_by            varchar(255) NOT NULL,
    updated_at            timestamptz  NOT NULL,
    updated_by            varchar(255) NOT NULL,
    CONSTRAINT car_pkey PRIMARY KEY (id),
    CONSTRAINT car_owner_plate_uk UNIQUE (owner_id, plate_key),
    CONSTRAINT car_plate_ck CHECK (plate ~ '^[A-Z0-9-]{3,12}$' AND plate ~ '[0-9]'),
    CONSTRAINT car_plate_key_ck CHECK (plate_key ~ '^[A-Z0-9]{1,12}$'),
    CONSTRAINT car_year_ck CHECK (model_year IS NULL OR model_year BETWEEN 1950 AND 2100),
    CONSTRAINT car_mileage_ck CHECK (mileage IS NULL OR mileage BETWEEN 0 AND 2000000),
    CONSTRAINT car_model_code_ck CHECK (model_code IS NULL OR make_code IS NOT NULL),
    CONSTRAINT car_insurance_status_ck CHECK (
        (insurance_status IS NULL AND insurance_expires_on IS NULL)
        OR (insurance_status = 'DECLARED' AND insurance_expires_on IS NOT NULL AND policy_number IS NULL
            AND insurance_verified_at IS NULL)
        OR (insurance_status = 'VERIFIED' AND insurance_expires_on IS NOT NULL AND policy_number IS NOT NULL
            AND policy_starts_on IS NOT NULL AND policy_starts_on < insurance_expires_on
            AND insurance_verified_at IS NOT NULL AND insurance_verified_by IS NOT NULL))
);
CREATE INDEX ix_garage_car_owner ON garage.car (owner_id, created_at);
CREATE INDEX ix_garage_car_insurance ON garage.car (insurance_expires_on) WHERE insurance_expires_on IS NOT NULL;

-- Informes fechados: solo la referencia (el informe sigue en su módulo con sus reglas de acceso). Si el propietario lo
-- quita, la fila queda marcada para no vincularlo otra vez.
CREATE TABLE garage.report (
    id          uuid         NOT NULL,
    car_id      uuid         NOT NULL,
    kind        varchar(15)  NOT NULL,
    source_id   uuid         NOT NULL,
    code        varchar(20),
    level       varchar(30),
    report_date timestamptz  NOT NULL,
    saved_by    varchar(4)   NOT NULL,
    removed_at  timestamptz,
    created_at  timestamptz  NOT NULL,
    created_by  varchar(255) NOT NULL,
    updated_at  timestamptz  NOT NULL,
    updated_by  varchar(255) NOT NULL,
    CONSTRAINT report_pkey PRIMARY KEY (id),
    CONSTRAINT report_car_fk FOREIGN KEY (car_id) REFERENCES garage.car (id) ON DELETE CASCADE,
    CONSTRAINT report_car_source_uk UNIQUE (car_id, kind, source_id),
    CONSTRAINT report_kind_ck CHECK (kind IN ('VERIFICATION', 'INSPECTION')),
    CONSTRAINT report_saved_by_ck CHECK (saved_by IN ('AUTO', 'USER'))
);

-- Permiso para recordatorios (Ley 8968): una fila por persona, con la versión del texto y la fecha de aceptación.
CREATE TABLE garage.reminder_consent (
    user_id      uuid         NOT NULL,
    granted      boolean      NOT NULL,
    text_version varchar(20),
    accepted_at  timestamptz,
    withdrawn_at timestamptz,
    created_at   timestamptz  NOT NULL,
    created_by   varchar(255) NOT NULL,
    updated_at   timestamptz  NOT NULL,
    updated_by   varchar(255) NOT NULL,
    CONSTRAINT reminder_consent_pkey PRIMARY KEY (user_id),
    CONSTRAINT reminder_consent_granted_ck CHECK (NOT granted OR (text_version IS NOT NULL AND accepted_at IS NOT NULL))
);

-- Avisos enviados: uno por carro, tipo y fecha de vencimiento (idempotencia del job diario).
CREATE TABLE garage.reminder (
    id         uuid         NOT NULL,
    car_id     uuid         NOT NULL,
    owner_id   uuid         NOT NULL,
    kind       varchar(25)  NOT NULL,
    due_on     date         NOT NULL,
    sent_at    timestamptz  NOT NULL,
    whatsapp   varchar(12),
    created_at timestamptz  NOT NULL,
    created_by varchar(255) NOT NULL,
    updated_at timestamptz  NOT NULL,
    updated_by varchar(255) NOT NULL,
    CONSTRAINT reminder_pkey PRIMARY KEY (id),
    CONSTRAINT reminder_car_fk FOREIGN KEY (car_id) REFERENCES garage.car (id) ON DELETE CASCADE,
    CONSTRAINT reminder_once_uk UNIQUE (car_id, kind, due_on),
    CONSTRAINT reminder_kind_ck CHECK (kind IN ('INSURANCE_EXPIRY')),
    CONSTRAINT reminder_whatsapp_ck CHECK (whatsapp IS NULL OR whatsapp IN ('SENT', 'DISABLED', 'NO_CONSENT', 'FAILED'))
);
CREATE INDEX ix_garage_reminder_owner ON garage.reminder (owner_id);
