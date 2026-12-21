-- add-sello-trust-verified (design D7): suspension of the «Motoria Trust Verified» seal. A VIN mismatch, a critical
-- mechanical risk, a registry impediment, a new damage after the last review or another critical alert suspends the
-- seal and sends the case to the «Sellos suspendidos» queue of the backoffice. It comes back when a review clears the
-- reason or when the backoffice lifts it with a note (the lifted codes stay visible as observations).
ALTER TABLE listing.listing
    ADD COLUMN IF NOT EXISTS seal_suspended_at         timestamptz,
    ADD COLUMN IF NOT EXISTS seal_suspension_reasons   varchar(200),
    ADD COLUMN IF NOT EXISTS seal_waived               varchar(1000),
    ADD COLUMN IF NOT EXISTS seal_lifted_at            timestamptz,
    ADD COLUMN IF NOT EXISTS seal_lifted_by            varchar(120),
    ADD COLUMN IF NOT EXISTS seal_lift_note            varchar(500),
    ADD COLUMN IF NOT EXISTS seal_damage_reported_at   timestamptz,
    ADD COLUMN IF NOT EXISTS seal_damage_reported_by   varchar(120),
    ADD COLUMN IF NOT EXISTS seal_damage_report_note   varchar(500);

ALTER TABLE listing.listing
    ADD CONSTRAINT listing_seal_suspension_ck CHECK ((seal_suspended_at IS NULL) = (seal_suspension_reasons IS NULL)),
    ADD CONSTRAINT listing_seal_lift_ck CHECK (seal_lifted_at IS NULL OR seal_lift_note IS NOT NULL),
    ADD CONSTRAINT listing_seal_damage_report_ck CHECK (seal_damage_reported_at IS NULL OR seal_damage_report_note IS NOT NULL);

-- The professional review queue of the backoffice.
CREATE INDEX IF NOT EXISTS listing_seal_suspended_ix ON listing.listing (seal_suspended_at, id)
    WHERE seal_suspended_at IS NOT NULL;
