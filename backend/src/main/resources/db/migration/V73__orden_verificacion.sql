-- add-orden-verificacion: «Verificar otro carro» as a paid order. The service starts only once the charge is paid
-- (payment purpose VERIFICATION_ORDER); the delivered report is shared through a link whose token is stored hashed.

ALTER TABLE payment.charge DROP CONSTRAINT IF EXISTS charge_purpose_ck;
ALTER TABLE payment.charge ADD CONSTRAINT charge_purpose_ck
    CHECK (purpose IN ('REGISTRY_REQUEST', 'INSPECTION', 'PROMOTION', 'LISTING_PUBLICATION', 'VERIFICATION_ORDER'));

ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck;
ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck CHECK (type IN ('AVAILABILITY_CHECK',
    'LISTING_PAUSED', 'SAVED_SEARCH_MATCH', 'PRICE_DROP', 'REFERRAL_REWARD', 'FEATURED_GRANTED',
    'CREDIT_APPLICATION_RECEIVED', 'CREDIT_DECISION', 'LISTING_REGISTRY_CHECKED', 'LISTING_RETURNED',
    'TRUST_SEAL_EXPIRED', 'VERIFICATION_ORDER'));

CREATE SCHEMA IF NOT EXISTS verification;

CREATE TABLE verification.verification_order (
    id                  uuid           NOT NULL,
    code                varchar(9)     NOT NULL,
    requester_id        uuid           NOT NULL,
    country_code        varchar(2)     NOT NULL,
    plate               varchar(12)    NOT NULL,
    listing_url         varchar(500),
    level               varchar(10)    NOT NULL,
    amount              numeric(12, 2) NOT NULL,
    currency            varchar(3)     NOT NULL,
    contact_name        varchar(120)   NOT NULL,
    contact_phone       varchar(30)    NOT NULL,
    contact_email       varchar(254),
    owner_consent       boolean        NOT NULL DEFAULT false,
    consent_version     varchar(20)    NOT NULL,
    status              varchar(20)    NOT NULL,
    charge_id           uuid,
    paid_at             timestamptz,
    assigned_to         varchar(255),
    partner_id          uuid,
    vehicle_id          uuid,
    registry_answer     varchar(20),
    registry_checked_at timestamptz,
    inspection_id       uuid,
    ai_summary          varchar(2000),
    mechanical_summary  varchar(2000),
    conclusion          varchar(2000),
    verdict             varchar(20),
    delivered_at        timestamptz,
    closed_at           timestamptz,
    close_reason        varchar(300),
    report_token_hash   varchar(64),
    report_expires_at   timestamptz,
    version             bigint         NOT NULL DEFAULT 0,
    created_at          timestamptz    NOT NULL,
    created_by          varchar(255)   NOT NULL,
    updated_at          timestamptz    NOT NULL,
    updated_by          varchar(255)   NOT NULL,
    CONSTRAINT verification_order_pkey PRIMARY KEY (id),
    CONSTRAINT verification_order_code_uk UNIQUE (code),
    CONSTRAINT verification_order_code_ck CHECK (code ~ '^VER-[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{5}$'),
    CONSTRAINT verification_order_plate_ck CHECK (plate ~ '^[A-Z0-9-]{3,12}$'),
    CONSTRAINT verification_order_link_ck CHECK (listing_url IS NULL OR listing_url ~* '^https?://'),
    CONSTRAINT verification_order_level_ck CHECK (level IN ('BASIC', 'FULL')),
    CONSTRAINT verification_order_amount_ck CHECK (amount > 0),
    CONSTRAINT verification_order_currency_ck CHECK (currency IN ('CRC', 'USD')),
    CONSTRAINT verification_order_consent_ck CHECK (level <> 'FULL' OR owner_consent),
    CONSTRAINT verification_order_status_ck CHECK (status IN ('PENDING_PAYMENT', 'PAID', 'IN_PROGRESS',
        'WAITING_OWNER', 'DELIVERED', 'CANCELLED', 'REFUNDED')),
    CONSTRAINT verification_order_paid_ck CHECK (status IN ('PENDING_PAYMENT', 'CANCELLED') OR paid_at IS NOT NULL),
    CONSTRAINT verification_order_waiting_ck CHECK (status <> 'WAITING_OWNER' OR (level = 'FULL' AND partner_id IS NOT NULL)),
    CONSTRAINT verification_order_verdict_ck CHECK (verdict IS NULL OR verdict IN ('NO_FINDINGS', 'OBSERVATIONS', 'CRITICAL')),
    CONSTRAINT verification_order_delivered_ck CHECK (status <> 'DELIVERED' OR (delivered_at IS NOT NULL
        AND registry_answer IS NOT NULL AND ai_summary IS NOT NULL AND conclusion IS NOT NULL AND verdict IS NOT NULL
        AND (level = 'BASIC' OR (partner_id IS NOT NULL AND mechanical_summary IS NOT NULL)))),
    CONSTRAINT verification_order_token_ck CHECK (report_token_hash IS NULL
        OR (status = 'DELIVERED' AND report_expires_at IS NOT NULL)),
    CONSTRAINT verification_order_close_ck CHECK (status NOT IN ('CANCELLED', 'REFUNDED')
        OR (closed_at IS NOT NULL AND close_reason IS NOT NULL))
);

CREATE INDEX verification_order_requester_ix ON verification.verification_order (requester_id, created_at DESC);
CREATE INDEX verification_order_status_ix ON verification.verification_order (status, created_at);
CREATE UNIQUE INDEX verification_order_token_uk ON verification.verification_order (report_token_hash)
    WHERE report_token_hash IS NOT NULL;
-- One live charge per order is already guaranteed by payment.charge (one open charge per reference).
