-- V22: module partner (F2 design D3 and D7). Inspection, seller and vehicle references are plain UUIDs (no
-- cross-schema FK). Times of day are the partner's local time (motoria.partner.zone).
-- partner.appointment is the inspection appointment with an allied workshop; it is not the buyer and seller meeting at
-- a safe point of V14 (schema appointment): separate tables, constraint and index names prefixed partner_appointment.

CREATE SCHEMA IF NOT EXISTS partner;

CREATE TABLE partner.partner (
    id                  uuid          NOT NULL,
    legal_name          varchar(200)  NOT NULL,
    legal_id            varchar(40)   NOT NULL,
    kind                varchar(20)   NOT NULL,
    country_code        varchar(2)    NOT NULL,
    province            varchar(40)   NOT NULL,
    address             varchar(300)  NOT NULL,
    latitude            numeric(9, 6) NOT NULL,
    longitude           numeric(9, 6) NOT NULL,
    geofence_radius_m   integer       NOT NULL,
    phone               varchar(30)   NOT NULL,
    email               varchar(200)  NOT NULL,
    services            jsonb         NOT NULL,
    daily_capacity      integer       NOT NULL,
    bays                integer       NOT NULL,
    slot_minutes        integer       NOT NULL,
    opening_time        time          NOT NULL,
    closing_time        time          NOT NULL,
    working_days        jsonb         NOT NULL,
    status              varchar(20)   NOT NULL,
    documents_verified  boolean       NOT NULL,
    protocol_trained_at timestamptz,
    approved_by         varchar(255),
    approved_at         timestamptz,
    suspension_reason   varchar(500),
    quality_alert       boolean       NOT NULL,
    quality_alert_at    timestamptz,
    applicant_id        uuid          NOT NULL,
    created_at          timestamptz   NOT NULL,
    created_by          varchar(255)  NOT NULL,
    updated_at          timestamptz   NOT NULL,
    updated_by          varchar(255)  NOT NULL,
    CONSTRAINT partner_pkey PRIMARY KEY (id),
    CONSTRAINT partner_status_check CHECK (status IN ('PENDING', 'ACTIVE', 'SUSPENDED')),
    CONSTRAINT partner_capacity_check CHECK (daily_capacity > 0 AND bays > 0 AND slot_minutes BETWEEN 15 AND 480)
);

CREATE INDEX ix_partner_status ON partner.partner (status, province);
CREATE INDEX ix_partner_applicant ON partner.partner (applicant_id);

CREATE TABLE partner.partner_operator (
    id         uuid         NOT NULL,
    partner_id uuid         NOT NULL,
    user_id    uuid         NOT NULL,
    active     boolean      NOT NULL,
    created_at timestamptz  NOT NULL,
    created_by varchar(255) NOT NULL,
    updated_at timestamptz  NOT NULL,
    updated_by varchar(255) NOT NULL,
    CONSTRAINT partner_operator_pkey PRIMARY KEY (id),
    CONSTRAINT partner_operator_partner_fk FOREIGN KEY (partner_id) REFERENCES partner.partner (id),
    CONSTRAINT partner_operator_partner_user_key UNIQUE (partner_id, user_id)
);

CREATE INDEX ix_partner_operator_user ON partner.partner_operator (user_id, active);

CREATE TABLE partner.appointment (
    id              uuid         NOT NULL,
    partner_id      uuid         NOT NULL,
    inspection_id   uuid         NOT NULL,
    seller_id       uuid         NOT NULL,
    vehicle_id      uuid         NOT NULL,
    starts_at       timestamptz  NOT NULL,
    ends_at         timestamptz  NOT NULL,
    service         varchar(30)  NOT NULL,
    status          varchar(20)  NOT NULL,
    checked_in_at   timestamptz,
    checked_in_by   uuid,
    completed_at    timestamptz,
    photos_total    integer,
    photos_rejected integer,
    capture_alert   boolean,
    cancel_reason   varchar(200),
    created_at      timestamptz  NOT NULL,
    created_by      varchar(255) NOT NULL,
    updated_at      timestamptz  NOT NULL,
    updated_by      varchar(255) NOT NULL,
    CONSTRAINT partner_appointment_pkey PRIMARY KEY (id),
    CONSTRAINT partner_appointment_partner_fk FOREIGN KEY (partner_id) REFERENCES partner.partner (id),
    CONSTRAINT partner_appointment_status_check
        CHECK (status IN ('BOOKED', 'CHECKED_IN', 'COMPLETED', 'CANCELLED', 'NO_SHOW'))
);

CREATE INDEX ix_partner_appointment_partner_start ON partner.appointment (partner_id, starts_at);
CREATE INDEX ix_partner_appointment_inspection ON partner.appointment (inspection_id);

-- One active appointment per inspection (closes the double-booking window; PARTNER_APPOINTMENT_CONFLICT).
CREATE UNIQUE INDEX ux_partner_appointment_active_inspection
    ON partner.appointment (inspection_id)
    WHERE status IN ('BOOKED', 'CHECKED_IN');
