-- V23: module inspection (F2 design D3 and D6). Listing, vehicle, seller, partner, appointment, media and inference
-- references are plain UUIDs (no cross-schema FK). Details never hold personal data.

CREATE SCHEMA IF NOT EXISTS inspection;

CREATE TABLE inspection.inspection (
    id                  uuid           NOT NULL,
    listing_id          uuid           NOT NULL,
    vehicle_id          uuid           NOT NULL,
    seller_id           uuid           NOT NULL,
    country_code        varchar(2)     NOT NULL,
    plate               varchar(20)    NOT NULL,
    mode                varchar(20)    NOT NULL,
    status              varchar(30)    NOT NULL,
    declared_mileage    integer,
    accepted_fee        numeric(12, 2),
    currency            varchar(3),
    partner_id          uuid,
    appointment_id      uuid,
    scheduled_at        timestamptz,
    checked_in_by       uuid,
    capture_started_at  timestamptz,
    submitted_at        timestamptz,
    partner_seal        boolean        NOT NULL,
    ai_inference_id     uuid,
    ai_provider         varchar(60),
    ai_model            varchar(120),
    ai_prompt_version   varchar(40),
    ai_confidence       numeric(5, 4),
    analyzed_at         timestamptz,
    odometer_km         integer,
    odometer_confidence numeric(5, 4),
    odometer_source     varchar(20),
    vin_observed        varchar(40),
    vin_confidence      numeric(5, 4),
    vin_match           varchar(20),
    plate_observed      varchar(20),
    plate_confidence    numeric(5, 4),
    plate_match         varchar(20),
    color_observed      varchar(40),
    color_confidence    numeric(5, 4),
    color_match         varchar(20),
    proposed_level      varchar(30),
    max_level           varchar(30),
    review_reasons      jsonb          NOT NULL,
    final_level         varchar(30),
    reviewer            varchar(255),
    decided_at          timestamptz,
    decision_notes      varchar(1000),
    rejection_reason    varchar(500),
    created_at          timestamptz    NOT NULL,
    created_by          varchar(255)   NOT NULL,
    updated_at          timestamptz    NOT NULL,
    updated_by          varchar(255)   NOT NULL,
    CONSTRAINT inspection_pkey PRIMARY KEY (id),
    CONSTRAINT inspection_mode_check CHECK (mode IN ('REMOTE', 'PARTNER')),
    CONSTRAINT inspection_status_check CHECK (status IN ('AWAITING_APPOINTMENT', 'SCHEDULED', 'CAPTURING', 'ANALYZING',
        'IN_REVIEW', 'COMPLETED', 'REJECTED', 'CANCELLED'))
);

CREATE INDEX ix_inspection_status ON inspection.inspection (status, updated_at);
CREATE INDEX ix_inspection_listing ON inspection.inspection (listing_id, created_at);
CREATE INDEX ix_inspection_seller ON inspection.inspection (seller_id, created_at);
CREATE INDEX ix_inspection_vehicle ON inspection.inspection (vehicle_id);

-- One active inspection per listing (INSPECTION_ALREADY_ACTIVE).
CREATE UNIQUE INDEX ux_inspection_active_listing
    ON inspection.inspection (listing_id)
    WHERE status IN ('AWAITING_APPOINTMENT', 'SCHEDULED', 'CAPTURING', 'ANALYZING', 'IN_REVIEW');

CREATE TABLE inspection.inspection_photo (
    id                  uuid          NOT NULL,
    inspection_id       uuid          NOT NULL,
    vehicle_id          uuid          NOT NULL,
    slot                varchar(30)   NOT NULL,
    media_id            uuid          NOT NULL,
    source              varchar(20)   NOT NULL,
    captured_by         uuid,
    capture_latitude    numeric(9, 6),
    capture_longitude   numeric(9, 6),
    capture_accuracy_m  integer,
    captured_at         timestamptz,
    distance_m          integer,
    outside_geofence    boolean       NOT NULL,
    status              varchar(20)   NOT NULL,
    rejection_reason    varchar(40),
    similar_media_id    uuid,
    similarity_distance integer,
    created_at          timestamptz   NOT NULL,
    created_by          varchar(255)  NOT NULL,
    updated_at          timestamptz   NOT NULL,
    updated_by          varchar(255)  NOT NULL,
    CONSTRAINT inspection_photo_pkey PRIMARY KEY (id),
    CONSTRAINT inspection_photo_inspection_fk FOREIGN KEY (inspection_id) REFERENCES inspection.inspection (id),
    CONSTRAINT inspection_photo_inspection_slot_key UNIQUE (inspection_id, slot)
);

CREATE INDEX ix_inspection_photo_media ON inspection.inspection_photo (media_id);

CREATE TABLE inspection.damage_finding (
    id            uuid           NOT NULL,
    inspection_id uuid           NOT NULL,
    panel         varchar(30)    NOT NULL,
    damage_type   varchar(30)    NOT NULL,
    severity      varchar(20)    NOT NULL,
    photo_slot    varchar(30),
    box_x         numeric(5, 4),
    box_y         numeric(5, 4),
    box_w         numeric(5, 4),
    box_h         numeric(5, 4),
    confidence    numeric(5, 4),
    cost_min      numeric(14, 2),
    cost_max      numeric(14, 2),
    currency      varchar(3),
    source        varchar(20)    NOT NULL,
    status        varchar(20)    NOT NULL,
    notes         varchar(500),
    created_at    timestamptz    NOT NULL,
    created_by    varchar(255)   NOT NULL,
    updated_at    timestamptz    NOT NULL,
    updated_by    varchar(255)   NOT NULL,
    CONSTRAINT damage_finding_pkey PRIMARY KEY (id),
    CONSTRAINT damage_finding_inspection_fk FOREIGN KEY (inspection_id) REFERENCES inspection.inspection (id)
);

CREATE INDEX ix_damage_finding_inspection ON inspection.damage_finding (inspection_id);

CREATE TABLE inspection.inspection_alert (
    id              uuid          NOT NULL,
    inspection_id   uuid          NOT NULL,
    code            varchar(40)   NOT NULL,
    severity        varchar(10)   NOT NULL,
    fraud_signal    boolean       NOT NULL,
    detail          varchar(500),
    status          varchar(20)   NOT NULL,
    resolved_by     varchar(255),
    resolved_at     timestamptz,
    resolution_note varchar(500),
    created_at      timestamptz   NOT NULL,
    created_by      varchar(255)  NOT NULL,
    updated_at      timestamptz   NOT NULL,
    updated_by      varchar(255)  NOT NULL,
    CONSTRAINT inspection_alert_pkey PRIMARY KEY (id),
    CONSTRAINT inspection_alert_inspection_fk FOREIGN KEY (inspection_id) REFERENCES inspection.inspection (id)
);

CREATE INDEX ix_inspection_alert_inspection ON inspection.inspection_alert (inspection_id, status);
CREATE INDEX ix_inspection_alert_fraud ON inspection.inspection_alert (code, created_at) WHERE fraud_signal;

-- Odometer history per plate (own readings of Motoria; RTV is deferred, design D11).
CREATE TABLE inspection.odometer_reading (
    id            uuid          NOT NULL,
    country_code  varchar(2)    NOT NULL,
    plate         varchar(20)   NOT NULL,
    vehicle_id    uuid          NOT NULL,
    inspection_id uuid          NOT NULL,
    reading_km    integer       NOT NULL,
    source        varchar(20)   NOT NULL,
    confirmed     boolean       NOT NULL,
    observed_at   timestamptz   NOT NULL,
    created_at    timestamptz   NOT NULL,
    created_by    varchar(255)  NOT NULL,
    updated_at    timestamptz   NOT NULL,
    updated_by    varchar(255)  NOT NULL,
    CONSTRAINT odometer_reading_pkey PRIMARY KEY (id),
    CONSTRAINT odometer_reading_inspection_fk FOREIGN KEY (inspection_id) REFERENCES inspection.inspection (id),
    CONSTRAINT odometer_reading_inspection_source_key UNIQUE (inspection_id, source)
);

CREATE INDEX ix_odometer_reading_plate ON inspection.odometer_reading (country_code, plate, observed_at);

CREATE TABLE inspection.checklist_item (
    id            uuid          NOT NULL,
    country_code  varchar(2)    NOT NULL,
    code          varchar(40)   NOT NULL,
    category      varchar(20)   NOT NULL,
    required      boolean       NOT NULL,
    display_order integer       NOT NULL,
    label_key     varchar(120)  NOT NULL,
    fail_effect   varchar(20)   NOT NULL,
    active        boolean       NOT NULL,
    created_at    timestamptz   NOT NULL,
    created_by    varchar(255)  NOT NULL,
    updated_at    timestamptz   NOT NULL,
    updated_by    varchar(255)  NOT NULL,
    CONSTRAINT checklist_item_pkey PRIMARY KEY (id),
    CONSTRAINT checklist_item_country_code_key UNIQUE (country_code, code)
);

CREATE TABLE inspection.checklist_result (
    id            uuid          NOT NULL,
    inspection_id uuid          NOT NULL,
    item_code     varchar(40)   NOT NULL,
    result        varchar(20)   NOT NULL,
    notes         varchar(500),
    created_at    timestamptz   NOT NULL,
    created_by    varchar(255)  NOT NULL,
    updated_at    timestamptz   NOT NULL,
    updated_by    varchar(255)  NOT NULL,
    CONSTRAINT checklist_result_pkey PRIMARY KEY (id),
    CONSTRAINT checklist_result_inspection_fk FOREIGN KEY (inspection_id) REFERENCES inspection.inspection (id),
    CONSTRAINT checklist_result_inspection_item_key UNIQUE (inspection_id, item_code)
);

CREATE TABLE inspection.obd_code (
    id            uuid          NOT NULL,
    inspection_id uuid          NOT NULL,
    code          varchar(10)   NOT NULL,
    description   varchar(300),
    created_at    timestamptz   NOT NULL,
    created_by    varchar(255)  NOT NULL,
    updated_at    timestamptz   NOT NULL,
    updated_by    varchar(255)  NOT NULL,
    CONSTRAINT obd_code_pkey PRIMARY KEY (id),
    CONSTRAINT obd_code_inspection_fk FOREIGN KEY (inspection_id) REFERENCES inspection.inspection (id)
);

CREATE INDEX ix_obd_code_inspection ON inspection.obd_code (inspection_id);

-- Costa Rica mechanical checklist seed (red-aliados "Revision fisica complementaria"). Editable later by ADMIN.
INSERT INTO inspection.checklist_item (id, country_code, code, category, required, display_order, label_key, fail_effect, active, created_at, created_by, updated_at, updated_by)
VALUES
    (gen_random_uuid(), 'CR', 'ENGINE_LEAKS',          'ENGINE',       true,  1,  'checklist.items.ENGINE_LEAKS',          'CAP_LEVEL', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'CR', 'ENGINE_NOISE',          'ENGINE',       true,  2,  'checklist.items.ENGINE_NOISE',          'CAP_LEVEL', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'CR', 'TRANSMISSION_SHIFTING', 'TRANSMISSION', true,  3,  'checklist.items.TRANSMISSION_SHIFTING', 'CAP_LEVEL', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'CR', 'CLUTCH',                'TRANSMISSION', false, 4,  'checklist.items.CLUTCH',                'NONE',      true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'CR', 'BRAKES',                'BRAKES',       true,  5,  'checklist.items.BRAKES',                'CAP_LEVEL', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'CR', 'SUSPENSION',            'SUSPENSION',   true,  6,  'checklist.items.SUSPENSION',            'CAP_LEVEL', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'CR', 'STEERING',              'SUSPENSION',   true,  7,  'checklist.items.STEERING',              'CAP_LEVEL', true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'CR', 'TIRES_TREAD',           'TIRES',        true,  8,  'checklist.items.TIRES_TREAD',           'NONE',      true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'CR', 'BATTERY',               'ELECTRICAL',   false, 9,  'checklist.items.BATTERY',               'NONE',      true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'CR', 'LIGHTS',                'ELECTRICAL',   true,  10, 'checklist.items.LIGHTS',                'NONE',      true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'CR', 'AIR_CONDITIONING',      'COMFORT',      false, 11, 'checklist.items.AIR_CONDITIONING',      'NONE',      true, now(), 'system', now(), 'system'),
    (gen_random_uuid(), 'CR', 'OBD_SCAN',              'OBD',          true,  12, 'checklist.items.OBD_SCAN',              'CAP_LEVEL', true, now(), 'system', now(), 'system')
ON CONFLICT (country_code, code) DO NOTHING;
