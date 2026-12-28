-- add-lectura-tive-dekra: TIVE card of DEKRA (Revisión Técnica Vehicular of Costa Rica) uploaded by the seller of a
-- listing. Only the seller uploads it (when publishing and later from «Mis anuncios»); the workshop only sees it during
-- the inspection. The original photo or PDF is kept as private evidence (storage_key, built from ids). extracted is
-- what Motoria read (rules for the text of a PDF, AI for a photo or a scanned PDF) and confirmed what the backoffice
-- analyst confirmed, both JSON of the card data. Only a CONFIRMED card counts: a newer confirmed card supersedes it.
-- The columns of the confirmed data (outcome, dates, odometer) serve the queries. No owner data is stored: the card
-- does not carry it, and inspector codes and observations are not read.
CREATE TABLE inspection.tive_card (
    id                    uuid          NOT NULL,
    listing_id            uuid          NOT NULL,
    vehicle_id            uuid,
    seller_id             uuid          NOT NULL,
    status                varchar(16)   NOT NULL,
    storage_key           varchar(200)  NOT NULL,
    file_name             varchar(200),
    content_type          varchar(60)   NOT NULL,
    size_bytes            integer       NOT NULL,
    sha256                varchar(64)   NOT NULL,
    source                varchar(8)    NOT NULL,
    ai_inference_id       uuid,
    extracted             text          NOT NULL,
    confirmed             text,
    outcome               varchar(16),
    worst_rating          varchar(10),
    inspection_date       date,
    valid_until           date,
    reinspection_deadline date,
    odometer_km           integer,
    reviewed_by           varchar(120),
    reviewed_at           timestamptz,
    review_note           varchar(500),
    created_at            timestamptz   NOT NULL,
    created_by            varchar(255)  NOT NULL,
    updated_at            timestamptz   NOT NULL,
    updated_by            varchar(255)  NOT NULL,
    CONSTRAINT tive_card_pkey PRIMARY KEY (id),
    CONSTRAINT tive_card_status_ck CHECK (status IN ('PENDING_REVIEW', 'CONFIRMED', 'REJECTED', 'SUPERSEDED')),
    CONSTRAINT tive_card_source_ck CHECK (source IN ('RULES', 'AI')),
    CONSTRAINT tive_card_outcome_ck CHECK (outcome IS NULL OR outcome IN ('FAVORABLE', 'FAVORABLE_MINOR', 'UNFAVORABLE', 'DANGEROUS')),
    CONSTRAINT tive_card_rating_ck CHECK (worst_rating IS NULL OR worst_rating IN ('LEVE', 'GRAVE', 'MUY_GRAVE')),
    CONSTRAINT tive_card_confirmed_ck CHECK (status <> 'CONFIRMED' OR (confirmed IS NOT NULL AND outcome IS NOT NULL AND reviewed_at IS NOT NULL)),
    CONSTRAINT tive_card_rejected_ck CHECK (status <> 'REJECTED' OR review_note IS NOT NULL),
    CONSTRAINT tive_card_size_ck CHECK (size_bytes > 0),
    CONSTRAINT tive_card_odometer_ck CHECK (odometer_km IS NULL OR odometer_km >= 0)
);

-- At most one confirmed card and one pending card per listing.
CREATE UNIQUE INDEX tive_card_confirmed_ux ON inspection.tive_card (listing_id) WHERE status = 'CONFIRMED';
CREATE UNIQUE INDEX tive_card_pending_ux ON inspection.tive_card (listing_id) WHERE status = 'PENDING_REVIEW';
CREATE INDEX tive_card_listing_ix ON inspection.tive_card (listing_id, created_at DESC);
-- The review queue of the backoffice, oldest first.
CREATE INDEX tive_card_status_ix ON inspection.tive_card (status, created_at);
