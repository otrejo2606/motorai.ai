-- add-respaldo-aliados D14 (diciembre de 2026): el seguro se cotiza en línea. El cliente llena vehículo, conductor y
-- coberturas, ve las opciones por aseguradora y elige una; las cotizaciones viajan a Broker Nexus (el broker de
-- OmniaBrain) y GSI, correduría registrada en SUGESE, asesora y formaliza la contratación. Una cotización nunca es una
-- póliza: la póliza solo se muestra vigente con número, fechas verificadas y documento (regla de D13).

CREATE TABLE coverage.insurance_quote (
    id                     uuid          NOT NULL,
    code                   varchar(11)   NOT NULL,
    client_id              uuid          NOT NULL,
    status                 varchar(15)   NOT NULL,
    adapter                varchar(15)   NOT NULL,
    origin                 varchar(25),
    listing_id             uuid,
    verification_order_id  uuid,
    vehicle_key            varchar(120)  NOT NULL,
    -- Vehículo
    vehicle_plate          varchar(12)   NOT NULL,
    vehicle_brand          varchar(80)   NOT NULL,
    vehicle_model          varchar(80)   NOT NULL,
    vehicle_year           integer       NOT NULL,
    vehicle_type           varchar(15)   NOT NULL,
    vehicle_use            varchar(15)   NOT NULL,
    insured_value          numeric(14, 2) NOT NULL,
    currency               varchar(3)    NOT NULL,
    -- Tomador y conductor habitual (lo mínimo para cotizar; la identificación se reduce al vencer)
    holder_name            varchar(160)  NOT NULL,
    holder_id_type         varchar(10)   NOT NULL,
    holder_id_number       varchar(20)   NOT NULL,
    holder_birth_date      date,
    holder_province        varchar(15)   NOT NULL,
    holder_phone           varchar(20)   NOT NULL,
    holder_email           varchar(160)  NOT NULL,
    -- Coberturas deseadas y deducible preferido
    coverages              varchar(120)  NOT NULL,
    deductible_preference  varchar(10)   NOT NULL,
    -- Consentimiento para enviar los datos a Broker Nexus y a GSI (Ley 8968)
    consent_version        varchar(20)   NOT NULL,
    consented_at           timestamptz   NOT NULL,
    -- Seguimiento
    external_reference     varchar(80),
    requested_at           timestamptz   NOT NULL,
    quoted_at              timestamptz,
    valid_until            timestamptz,
    chosen_option_id       uuid,
    chosen_at              timestamptz,
    partner_request_id     uuid          REFERENCES coverage.partner_request (id),
    failure_reason         varchar(500),
    closed_at              timestamptz,
    data_reduced_at        timestamptz,
    version                bigint        NOT NULL DEFAULT 0,
    created_at             timestamptz   NOT NULL,
    created_by             varchar(255)  NOT NULL,
    updated_at             timestamptz   NOT NULL,
    updated_by             varchar(255)  NOT NULL,
    CONSTRAINT insurance_quote_pkey PRIMARY KEY (id),
    CONSTRAINT insurance_quote_code_uk UNIQUE (code),
    CONSTRAINT insurance_quote_status_ck CHECK (status IN ('QUOTING', 'QUOTED', 'CHOSEN', 'EXPIRED', 'FAILED')),
    CONSTRAINT insurance_quote_adapter_ck CHECK (adapter IN ('SIMULATOR', 'BROKERNEXUS', 'MANUAL')),
    CONSTRAINT insurance_quote_origin_ck CHECK (origin IS NULL
        OR origin IN ('LISTING', 'VERIFICATION_REPORT', 'SHARED_REPORT', 'CERTIFICATION_REPORT', 'MI_GARAJE')),
    CONSTRAINT insurance_quote_type_ck CHECK (vehicle_type IN ('CAR', 'MOTORCYCLE', 'MOTORHOME')),
    CONSTRAINT insurance_quote_use_ck CHECK (vehicle_use IN ('PRIVATE', 'COMMERCIAL', 'PLATFORM')),
    CONSTRAINT insurance_quote_value_ck CHECK (insured_value > 0 AND currency IN ('CRC', 'USD')),
    CONSTRAINT insurance_quote_year_ck CHECK (vehicle_year BETWEEN 1950 AND 2100),
    CONSTRAINT insurance_quote_id_type_ck CHECK (holder_id_type IN ('CEDULA', 'DIMEX')),
    CONSTRAINT insurance_quote_deductible_ck CHECK (deductible_preference IN ('LOW', 'MEDIUM', 'HIGH')),
    CONSTRAINT insurance_quote_chosen_ck CHECK (status <> 'CHOSEN' OR (chosen_option_id IS NOT NULL AND chosen_at IS NOT NULL)),
    CONSTRAINT insurance_quote_failed_ck CHECK (status <> 'FAILED' OR failure_reason IS NOT NULL)
);
CREATE INDEX insurance_quote_client_ix ON coverage.insurance_quote (client_id, created_at DESC);
CREATE INDEX insurance_quote_tray_ix ON coverage.insurance_quote (status, requested_at DESC);
CREATE INDEX insurance_quote_expiry_ix ON coverage.insurance_quote (status, valid_until)
    WHERE status IN ('QUOTING', 'QUOTED');
-- Una sola cotización en curso por cliente y vehículo.
CREATE UNIQUE INDEX insurance_quote_quoting_uk ON coverage.insurance_quote (client_id, vehicle_key)
    WHERE status = 'QUOTING';

-- Opciones por aseguradora: prima anual y mensual, coberturas, deducible, vigencia y condiciones resumidas.
CREATE TABLE coverage.insurance_quote_option (
    id                  uuid           NOT NULL,
    quote_id            uuid           NOT NULL REFERENCES coverage.insurance_quote (id) ON DELETE CASCADE,
    position            integer        NOT NULL,
    insurer_name        varchar(120)   NOT NULL,
    product_name        varchar(120),
    annual_premium      numeric(14, 2) NOT NULL,
    monthly_premium     numeric(14, 2) NOT NULL,
    currency            varchar(3)     NOT NULL,
    coverages           varchar(120)   NOT NULL,
    deductible          varchar(200)   NOT NULL,
    conditions          varchar(1000),
    valid_until         timestamptz    NOT NULL,
    external_option_id  varchar(80),
    created_at          timestamptz    NOT NULL,
    created_by          varchar(255)   NOT NULL,
    updated_at          timestamptz    NOT NULL,
    updated_by          varchar(255)   NOT NULL,
    CONSTRAINT insurance_quote_option_pkey PRIMARY KEY (id),
    CONSTRAINT insurance_quote_option_premium_ck CHECK (annual_premium > 0 AND monthly_premium > 0
        AND currency IN ('CRC', 'USD'))
);
CREATE INDEX insurance_quote_option_quote_ix ON coverage.insurance_quote_option (quote_id, position);

ALTER TABLE coverage.insurance_quote ADD CONSTRAINT insurance_quote_chosen_fk
    FOREIGN KEY (chosen_option_id) REFERENCES coverage.insurance_quote_option (id);

-- La línea de tiempo y la bitácora de envíos (Ley 8968) también registran las cotizaciones.
ALTER TABLE coverage.event_log DROP CONSTRAINT event_log_subject_ck;
ALTER TABLE coverage.event_log ADD CONSTRAINT event_log_subject_ck
    CHECK (subject_type IN ('REQUEST', 'CLAIM', 'INCLUDED_WARRANTY', 'QUOTE'));
