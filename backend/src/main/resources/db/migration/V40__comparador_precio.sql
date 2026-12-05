-- V40: F3 add-comparador-precio (design D3, D5 and D11). First migration of the F3 range V40 to V59.
-- Schema: ai (created by V5). F3 is part of the ai module (roadmap D6 of define-plataforma-motoria) and the project keeps
-- one schema per module, so the reference prices and the running costs live next to ai.ai_inference, which records every
-- fair price and every recommendation (use cases PRICE_ESTIMATE and BUYER_RECOMMENDATION; use_case has no CHECK, so it
-- needs no change). No table stores estimates or recommendations apart from ai.ai_inference.
-- No FK between schemas; existing rows are not rewritten; no GRANT or RLS (no migration of the repository uses them).
-- Every new table carries created_at, created_by, updated_at and updated_by (AuditableEntity). Pure ASCII.

-- 1. Reference prices loaded by an ADMIN for the cold start of the fair price. A row is never edited: a correction
--    retires it (active = false, deactivated_at, deactivated_by) and loads a new one, so the history stays.
CREATE TABLE ai.reference_price (
    id             uuid           NOT NULL,
    country_code   varchar(2)     NOT NULL,
    brand          varchar(80)    NOT NULL,
    model          varchar(80)    NOT NULL,
    model_year     integer        NOT NULL,
    version_label  varchar(80),
    mileage_min    integer,
    mileage_max    integer,
    price          numeric(18, 2) NOT NULL,
    currency       varchar(3)     NOT NULL,
    source_name    varchar(200)   NOT NULL,
    source_date    date           NOT NULL,
    valid_from     date           NOT NULL,
    valid_until    date           NOT NULL,
    notes          varchar(500),
    active         boolean        NOT NULL,
    deactivated_at timestamptz,
    deactivated_by varchar(255),
    created_at     timestamptz    NOT NULL,
    created_by     varchar(255)   NOT NULL,
    updated_at     timestamptz    NOT NULL,
    updated_by     varchar(255)   NOT NULL,
    CONSTRAINT reference_price_pkey PRIMARY KEY (id),
    CONSTRAINT reference_price_model_year_ck CHECK (model_year BETWEEN 1950 AND 2100),
    CONSTRAINT reference_price_price_ck CHECK (price > 0),
    CONSTRAINT reference_price_currency_ck CHECK (char_length(currency) = 3),
    CONSTRAINT reference_price_mileage_ck CHECK ((mileage_min IS NULL AND mileage_max IS NULL)
        OR (mileage_min IS NOT NULL AND mileage_max IS NOT NULL AND mileage_min >= 0 AND mileage_max >= mileage_min)),
    CONSTRAINT reference_price_validity_ck CHECK (valid_until >= valid_from),
    CONSTRAINT reference_price_deactivation_ck CHECK (active = (deactivated_at IS NULL))
);

-- Lookup of the fair price (ReferencePriceRepository.listInForce): country_code = :country AND lower(brand) = :brand
-- AND lower(model) = :model AND model_year BETWEEN :yearFrom AND :yearTo AND active = true AND ... The predicate of the
-- partial index is only "active", which the literal active = true of the query implies (no bound parameter in it).
CREATE INDEX ix_reference_price_lookup
    ON ai.reference_price (country_code, lower(brand), lower(model), model_year)
    WHERE active;

-- Backoffice list (ReferencePriceRepository.page): country_code = :country, ordered by active, brand, model and year.
CREATE INDEX ix_reference_price_country ON ai.reference_price (country_code, active, brand, model);

-- 2. Consumption (km per liter) and yearly maintenance cost by brand, model and range of years, loaded by an ADMIN with
--    its declared source. The comparator shows them only when a row covers the vehicle; otherwise "sin dato".
CREATE TABLE ai.running_cost (
    id                   uuid           NOT NULL,
    country_code         varchar(2)     NOT NULL,
    brand                varchar(80)    NOT NULL,
    model                varchar(80)    NOT NULL,
    year_from            integer        NOT NULL,
    year_to              integer        NOT NULL,
    km_per_liter         numeric(6, 2),
    maintenance_per_year numeric(18, 2),
    currency             varchar(3),
    source_name          varchar(200)   NOT NULL,
    source_date          date           NOT NULL,
    notes                varchar(500),
    active               boolean        NOT NULL,
    deactivated_at       timestamptz,
    deactivated_by       varchar(255),
    created_at           timestamptz    NOT NULL,
    created_by           varchar(255)   NOT NULL,
    updated_at           timestamptz    NOT NULL,
    updated_by           varchar(255)   NOT NULL,
    CONSTRAINT running_cost_pkey PRIMARY KEY (id),
    CONSTRAINT running_cost_years_ck CHECK (year_from BETWEEN 1950 AND 2100 AND year_to BETWEEN 1950 AND 2100
        AND year_to >= year_from),
    CONSTRAINT running_cost_data_ck CHECK (km_per_liter IS NOT NULL OR maintenance_per_year IS NOT NULL),
    CONSTRAINT running_cost_km_per_liter_ck CHECK (km_per_liter IS NULL OR km_per_liter > 0),
    CONSTRAINT running_cost_maintenance_ck CHECK (maintenance_per_year IS NULL
        OR (maintenance_per_year > 0 AND currency IS NOT NULL AND char_length(currency) = 3)),
    CONSTRAINT running_cost_deactivation_ck CHECK (active = (deactivated_at IS NULL))
);

-- Lookup of the comparator (RunningCostRepository.findFor): same pattern and same reasoning as the reference prices.
CREATE INDEX ix_running_cost_lookup
    ON ai.running_cost (country_code, lower(brand), lower(model), year_from)
    WHERE active;

CREATE INDEX ix_running_cost_country ON ai.running_cost (country_code, active, brand, model);

-- 3. Sold listings as comparables of the fair price (ListingMarketSql.sold): status = 'SOLD' literal, lower(brand) =
--    :brand AND lower(model) = :model AND model_year between bounds. The published comparables use the V13 index
--    ix_listing_published_brand_model (WHERE status = 'PUBLISHED'), also with the literal in the query.
CREATE INDEX ix_listing_sold_brand_model
    ON listing.listing (lower(brand), lower(model), model_year)
    WHERE status = 'SOLD';
