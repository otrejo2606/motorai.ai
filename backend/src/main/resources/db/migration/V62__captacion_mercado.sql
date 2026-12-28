-- add-captacion-mercado: vigencia hasta la venta, notificaciones, favoritos, alertas, vistas, referidos, destacados
-- gratis y resúmenes para redes.

-- D1 Vigencia: nuevo estado PAUSED (oculto, no borrado) y datos del ciclo de confirmación.
ALTER TABLE listing.listing DROP CONSTRAINT listing_status_check;
ALTER TABLE listing.listing ADD CONSTRAINT listing_status_check
    CHECK (status IN ('DRAFT', 'PENDING_REVIEW', 'PUBLISHED', 'PAUSED', 'SOLD', 'EXPIRED', 'REJECTED'));
ALTER TABLE listing.listing
    ADD COLUMN availability_confirmed_at timestamptz,
    ADD COLUMN availability_reminders    integer     NOT NULL DEFAULT 0,
    ADD COLUMN availability_reminded_at  timestamptz,
    ADD COLUMN paused_at                 timestamptz,
    ADD COLUMN sold_at                   timestamptz,
    ADD COLUMN sold_via                  varchar(20),
    ADD COLUMN previous_price            numeric(14, 2),
    ADD COLUMN price_dropped_at          timestamptz,
    ADD CONSTRAINT listing_sold_via_ck CHECK (sold_via IS NULL OR sold_via IN ('MOTORIA', 'ELSEWHERE', 'NOT_SAYING')),
    ADD CONSTRAINT listing_reminders_ck CHECK (availability_reminders >= 0),
    ADD CONSTRAINT listing_paused_ck CHECK (status <> 'PAUSED' OR paused_at IS NOT NULL);
CREATE INDEX ix_listing_availability ON listing.listing (status, availability_confirmed_at)
    WHERE status IN ('PUBLISHED', 'PAUSED');

-- D3 Favoritos y vistas.
CREATE TABLE listing.favorite (
    user_id    uuid        NOT NULL,
    listing_id uuid        NOT NULL REFERENCES listing.listing (id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, listing_id)
);
CREATE INDEX ix_favorite_listing ON listing.favorite (listing_id);

CREATE TABLE listing.listing_view_daily (
    listing_id uuid    NOT NULL REFERENCES listing.listing (id) ON DELETE CASCADE,
    day        date    NOT NULL,
    views      integer NOT NULL DEFAULT 0,
    PRIMARY KEY (listing_id, day),
    CONSTRAINT listing_view_daily_views_ck CHECK (views >= 0)
);

-- D4 Alertas de búsqueda.
CREATE TABLE listing.saved_search (
    id              uuid         PRIMARY KEY,
    user_id         uuid         NOT NULL,
    name            varchar(80)  NOT NULL,
    params          text         NOT NULL,
    active          boolean      NOT NULL DEFAULT true,
    last_checked_at timestamptz  NOT NULL,
    created_at      timestamptz  NOT NULL,
    created_by      varchar(255),
    updated_at      timestamptz,
    updated_by      varchar(255),
    version         bigint       NOT NULL DEFAULT 0,
    CONSTRAINT saved_search_params_len_ck CHECK (length(params) <= 4000)
);
CREATE INDEX ix_saved_search_user ON listing.saved_search (user_id);
CREATE INDEX ix_saved_search_active ON listing.saved_search (last_checked_at) WHERE active;

-- D2 Notificaciones.
CREATE SCHEMA IF NOT EXISTS notification;
CREATE TABLE notification.notification (
    id         uuid         PRIMARY KEY,
    user_id    uuid         NOT NULL,
    type       varchar(40)  NOT NULL,
    title      varchar(160) NOT NULL,
    body       varchar(600) NOT NULL,
    link       varchar(300),
    created_at timestamptz  NOT NULL,
    read_at    timestamptz,
    CONSTRAINT notification_type_ck CHECK (type IN ('AVAILABILITY_CHECK', 'LISTING_PAUSED', 'SAVED_SEARCH_MATCH',
        'PRICE_DROP', 'REFERRAL_REWARD', 'FEATURED_GRANTED')),
    CONSTRAINT notification_link_ck CHECK (link IS NULL OR (link LIKE '/%' AND link NOT LIKE '//%'))
);
CREATE INDEX ix_notification_user ON notification.notification (user_id, created_at DESC);
CREATE INDEX ix_notification_unread ON notification.notification (user_id) WHERE read_at IS NULL;

CREATE TABLE notification.preference (
    user_id       uuid        PRIMARY KEY,
    email_enabled boolean     NOT NULL DEFAULT true,
    updated_at    timestamptz NOT NULL DEFAULT now()
);

-- D7 Referidos.
ALTER TABLE usr.user_profile
    ADD COLUMN referral_code varchar(12),
    ADD COLUMN referred_by   uuid,
    ADD COLUMN referred_at   timestamptz,
    ADD CONSTRAINT user_profile_referral_self_ck CHECK (referred_by IS NULL OR referred_by <> id);
CREATE UNIQUE INDEX ux_user_profile_referral_code ON usr.user_profile (referral_code) WHERE referral_code IS NOT NULL;
CREATE INDEX ix_user_profile_referred_by ON usr.user_profile (referred_by) WHERE referred_by IS NOT NULL;

-- D8 Destacados gratis y créditos.
ALTER TABLE promotion.listing_promotion
    ADD COLUMN source varchar(20) NOT NULL DEFAULT 'PAID',
    ADD CONSTRAINT listing_promotion_source_ck CHECK (source IN ('PAID', 'WELCOME', 'REFERRAL', 'CERTIFICATION'));
ALTER TABLE promotion.listing_promotion DROP CONSTRAINT listing_promotion_fee_ck;
ALTER TABLE promotion.listing_promotion ADD CONSTRAINT listing_promotion_fee_ck
    CHECK ((source = 'PAID' AND fee > 0) OR (source <> 'PAID' AND fee = 0));
CREATE UNIQUE INDEX ux_listing_promotion_once ON promotion.listing_promotion (listing_id, source)
    WHERE source IN ('WELCOME', 'CERTIFICATION');

CREATE TABLE promotion.promotion_credit (
    id           uuid        PRIMARY KEY,
    user_id      uuid        NOT NULL,
    days         integer     NOT NULL,
    source       varchar(20) NOT NULL,
    reference_id uuid,
    status       varchar(20) NOT NULL,
    expires_at   timestamptz NOT NULL,
    used_at      timestamptz,
    promotion_id uuid,
    created_at   timestamptz NOT NULL,
    created_by   varchar(255),
    updated_at   timestamptz,
    updated_by   varchar(255),
    version      bigint      NOT NULL DEFAULT 0,
    CONSTRAINT promotion_credit_days_ck CHECK (days BETWEEN 1 AND 30),
    CONSTRAINT promotion_credit_source_ck CHECK (source IN ('REFERRAL', 'WELCOME', 'CERTIFICATION')),
    CONSTRAINT promotion_credit_status_ck CHECK (status IN ('AVAILABLE', 'USED', 'EXPIRED')),
    CONSTRAINT promotion_credit_used_ck CHECK (status <> 'USED' OR (used_at IS NOT NULL AND promotion_id IS NOT NULL))
);
CREATE INDEX ix_promotion_credit_user ON promotion.promotion_credit (user_id, status);
CREATE UNIQUE INDEX ux_promotion_credit_reference ON promotion.promotion_credit (source, reference_id)
    WHERE reference_id IS NOT NULL;

-- D9 Resúmenes para redes.
ALTER TABLE promotion.social_post ALTER COLUMN listing_id DROP NOT NULL;
ALTER TABLE promotion.social_post
    ADD COLUMN kind        varchar(20) NOT NULL DEFAULT 'LISTING',
    ADD COLUMN theme       varchar(30),
    ADD COLUMN listing_ids text,
    ADD CONSTRAINT social_post_kind_ck CHECK (kind IN ('LISTING', 'ROUNDUP')),
    ADD CONSTRAINT social_post_theme_ck CHECK (theme IS NULL OR theme IN ('CERTIFIED_WEEK', 'UNDER_BUDGET', 'NEW_THIS_WEEK')),
    ADD CONSTRAINT social_post_kind_shape_ck CHECK ((kind = 'LISTING' AND listing_id IS NOT NULL)
        OR (kind = 'ROUNDUP' AND theme IS NOT NULL AND listing_ids IS NOT NULL));
