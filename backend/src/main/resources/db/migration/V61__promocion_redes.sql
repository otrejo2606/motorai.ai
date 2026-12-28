-- add-promocion-redes: featured placement paid by the seller and posts for Motoria's social networks.
-- The featured placement lives on the listing as a date (featured_until): visibility depends only on that date, so a
-- missed expiry run can never keep a listing featured. Posts keep only what the listing already publishes.

ALTER TABLE listing.listing ADD COLUMN featured_until timestamptz;
CREATE INDEX ix_listing_featured ON listing.listing (featured_until) WHERE featured_until IS NOT NULL;

ALTER TABLE payment.charge DROP CONSTRAINT charge_purpose_ck;
ALTER TABLE payment.charge ADD CONSTRAINT charge_purpose_ck CHECK (purpose IN ('REGISTRY_REQUEST', 'INSPECTION', 'PROMOTION'));

CREATE SCHEMA IF NOT EXISTS promotion;

CREATE TABLE promotion.listing_promotion (
    id            uuid           NOT NULL,
    listing_id    uuid           NOT NULL,
    seller_id     uuid           NOT NULL,
    plan          varchar(20)    NOT NULL,
    days          integer        NOT NULL,
    fee           numeric(12, 2) NOT NULL,
    currency      varchar(3)     NOT NULL,
    status        varchar(20)    NOT NULL,
    charge_id     uuid,
    starts_at     timestamptz,
    ends_at       timestamptz,
    version       bigint         NOT NULL DEFAULT 0,
    created_at    timestamptz    NOT NULL,
    created_by    varchar(255)   NOT NULL,
    updated_at    timestamptz    NOT NULL,
    updated_by    varchar(255)   NOT NULL,
    CONSTRAINT listing_promotion_pkey PRIMARY KEY (id),
    CONSTRAINT listing_promotion_listing_fk FOREIGN KEY (listing_id) REFERENCES listing.listing (id),
    CONSTRAINT listing_promotion_plan_ck CHECK (plan IN ('FEATURED_7', 'FEATURED_15')),
    CONSTRAINT listing_promotion_days_ck CHECK (days > 0),
    CONSTRAINT listing_promotion_fee_ck CHECK (fee > 0),
    CONSTRAINT listing_promotion_currency_ck CHECK (currency IN ('CRC', 'USD')),
    CONSTRAINT listing_promotion_status_ck CHECK (status IN ('AWAITING_PAYMENT', 'ACTIVE', 'EXPIRED', 'CANCELLED')),
    CONSTRAINT listing_promotion_dates_ck CHECK (status NOT IN ('ACTIVE', 'EXPIRED')
        OR (starts_at IS NOT NULL AND ends_at IS NOT NULL AND ends_at > starts_at))
);

-- One promotion waiting for payment per listing: a second checkout is refused.
CREATE UNIQUE INDEX ux_listing_promotion_awaiting ON promotion.listing_promotion (listing_id) WHERE status = 'AWAITING_PAYMENT';
CREATE INDEX ix_listing_promotion_listing ON promotion.listing_promotion (listing_id, created_at);
CREATE INDEX ix_listing_promotion_active ON promotion.listing_promotion (status, ends_at);

CREATE TABLE promotion.social_post (
    id                uuid          NOT NULL,
    listing_id        uuid          NOT NULL,
    promotion_id      uuid,
    network           varchar(20)   NOT NULL,
    status            varchar(20)   NOT NULL,
    caption           varchar(2200) NOT NULL,
    image_urls        text,
    external_id       varchar(200),
    external_url      varchar(500),
    error             varchar(500),
    rejection_reason  varchar(300),
    reviewed_by       varchar(255),
    reviewed_at       timestamptz,
    published_by      varchar(255),
    published_at      timestamptz,
    version           bigint        NOT NULL DEFAULT 0,
    created_at        timestamptz   NOT NULL,
    created_by        varchar(255)  NOT NULL,
    updated_at        timestamptz   NOT NULL,
    updated_by        varchar(255)  NOT NULL,
    CONSTRAINT social_post_pkey PRIMARY KEY (id),
    CONSTRAINT social_post_listing_fk FOREIGN KEY (listing_id) REFERENCES listing.listing (id),
    CONSTRAINT social_post_promotion_fk FOREIGN KEY (promotion_id) REFERENCES promotion.listing_promotion (id),
    CONSTRAINT social_post_network_ck CHECK (network IN ('INSTAGRAM', 'FACEBOOK', 'TIKTOK')),
    CONSTRAINT social_post_status_ck CHECK (status IN ('PENDING_RENDER', 'DRAFT', 'APPROVED', 'PUBLISHED', 'REJECTED', 'FAILED')),
    CONSTRAINT social_post_published_ck CHECK (status <> 'PUBLISHED' OR published_at IS NOT NULL),
    CONSTRAINT social_post_rejected_ck CHECK (status <> 'REJECTED' OR rejection_reason IS NOT NULL),
    CONSTRAINT social_post_approved_ck CHECK (status NOT IN ('APPROVED', 'PUBLISHED') OR reviewed_by IS NOT NULL)
);

-- One post per promotion and network: a retried payment event never duplicates the drafts.
CREATE UNIQUE INDEX ux_social_post_promotion_network ON promotion.social_post (promotion_id, network) WHERE promotion_id IS NOT NULL;
CREATE INDEX ix_social_post_status ON promotion.social_post (status, created_at);
CREATE INDEX ix_social_post_listing ON promotion.social_post (listing_id);
