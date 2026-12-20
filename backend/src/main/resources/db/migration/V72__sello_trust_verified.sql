-- add-sello-trust-verified: evidence of the three reviews of the «Motoria Trust Verified» seal on each listing.
-- Whether the badge is shown is computed at read time from the *_until dates; the job refreshes the evidence and
-- uses seal_granted_until to notify the seller once when the seal stops being active.
ALTER TABLE listing.listing
    ADD COLUMN IF NOT EXISTS seal_registry_at       timestamptz,
    ADD COLUMN IF NOT EXISTS seal_registry_until    timestamptz,
    ADD COLUMN IF NOT EXISTS seal_ai_at             timestamptz,
    ADD COLUMN IF NOT EXISTS seal_ai_until          timestamptz,
    ADD COLUMN IF NOT EXISTS seal_mechanical_at     timestamptz,
    ADD COLUMN IF NOT EXISTS seal_mechanical_until  timestamptz,
    ADD COLUMN IF NOT EXISTS seal_critical          varchar(1000),
    ADD COLUMN IF NOT EXISTS seal_observations      varchar(1000),
    ADD COLUMN IF NOT EXISTS seal_evaluated_at      timestamptz,
    ADD COLUMN IF NOT EXISTS seal_granted_until     timestamptz;

ALTER TABLE listing.listing
    ADD CONSTRAINT listing_seal_registry_ck CHECK (seal_registry_at IS NULL OR seal_registry_until > seal_registry_at),
    ADD CONSTRAINT listing_seal_ai_ck CHECK (seal_ai_at IS NULL OR seal_ai_until > seal_ai_at),
    ADD CONSTRAINT listing_seal_mechanical_ck CHECK (seal_mechanical_at IS NULL OR seal_mechanical_until > seal_mechanical_at);

-- Candidates of the refresh job: published listings with a certificate or with seal evidence.
CREATE INDEX IF NOT EXISTS listing_trust_seal_candidates_ix ON listing.listing (id)
    WHERE status = 'PUBLISHED' AND (certification_id IS NOT NULL OR seal_evaluated_at IS NOT NULL
                                    OR seal_granted_until IS NOT NULL);

ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck;
ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck CHECK (type IN ('AVAILABILITY_CHECK',
    'LISTING_PAUSED', 'SAVED_SEARCH_MATCH', 'PRICE_DROP', 'REFERRAL_REWARD', 'FEATURED_GRANTED',
    'CREDIT_APPLICATION_RECEIVED', 'CREDIT_DECISION', 'LISTING_REGISTRY_CHECKED', 'LISTING_RETURNED',
    'TRUST_SEAL_EXPIRED'));
