-- V66: paid publication (add-publicacion-pagada). The seller declares brand, model, year and fuel, pays the publication
-- fee and only then is the registry (Credid) queried once to confirm the data and the ownership. The registry never
-- blocks the publication: a seller who is not the owner publishes with low trust and is told to finish the transfer.

ALTER TABLE listing.listing
    ADD COLUMN publication_charge_id   uuid,
    ADD COLUMN publication_paid_at     timestamptz,
    ADD COLUMN registry_check_status   varchar(20) NOT NULL DEFAULT 'NOT_REQUESTED',
    ADD COLUMN registry_check_attempts integer     NOT NULL DEFAULT 0,
    ADD COLUMN registry_checked_at     timestamptz,
    ADD COLUMN seller_ownership        varchar(10),
    ADD COLUMN registry_corrections    varchar(60),
    ADD CONSTRAINT listing_registry_check_status_ck
        CHECK (registry_check_status IN ('NOT_REQUESTED', 'PENDING', 'DONE', 'UNAVAILABLE')),
    ADD CONSTRAINT listing_seller_ownership_ck
        CHECK (seller_ownership IS NULL OR seller_ownership IN ('MATCH', 'MISMATCH', 'UNKNOWN'));

-- Listings already in review or published were checked under the former rule (registry verified and owner).
UPDATE listing.listing
SET registry_check_status = 'DONE',
    seller_ownership      = 'MATCH'
WHERE status IN ('PENDING_REVIEW', 'PUBLISHED', 'PAUSED', 'SOLD', 'EXPIRED')
  AND trust_level = 'REGISTRY_VERIFIED';

CREATE INDEX ix_listing_registry_check_pending ON listing.listing (updated_at)
    WHERE registry_check_status = 'PENDING';

ALTER TABLE payment.charge DROP CONSTRAINT charge_purpose_ck;
ALTER TABLE payment.charge ADD CONSTRAINT charge_purpose_ck
    CHECK (purpose IN ('REGISTRY_REQUEST', 'INSPECTION', 'PROMOTION', 'LISTING_PUBLICATION'));

ALTER TABLE vehicle.registry_lookup DROP CONSTRAINT registry_lookup_purpose_ck;
ALTER TABLE vehicle.registry_lookup ADD CONSTRAINT registry_lookup_purpose_ck
    CHECK (purpose IN ('SELLER_LOOKUP', 'TRANSFER_BEFORE', 'TRANSFER_AFTER', 'ANALYST', 'LISTING_PAID'));

ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck;
ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck CHECK (type IN ('AVAILABILITY_CHECK',
    'LISTING_PAUSED', 'SAVED_SEARCH_MATCH', 'PRICE_DROP', 'REFERRAL_REWARD', 'FEATURED_GRANTED',
    'CREDIT_APPLICATION_RECEIVED', 'CREDIT_DECISION', 'LISTING_REGISTRY_CHECKED'));
