-- add-bluebook: «Guía de precios» de Motoria (Blue Book). Se construye SOLO con datos del propio sistema y acumula
-- historia desde el día en que se activa: no se recolectan anuncios de otros portales.

CREATE SCHEMA IF NOT EXISTS bluebook;

-- 1. Instantánea diaria del mercado por marca + modelo + año + categoría (zona America/Costa_Rica). Una fila por grupo
--    y día; model_year = 0 es el resumen de TODOS los años del modelo. Los precios van en colones: los anuncios en
--    dólares se convierten con el tipo de cambio vigente ese día (fx_rate, usd_count). Las cifras de vendidos cubren
--    los period_days anteriores al corte: sold_count, closing_price_median (último precio registrado del anuncio al
--    venderse) y days_listed_median (días publicados). demo = datos FICTICIOS de la semilla del demo.
--    Tabla de agregados: nunca guarda ids de anuncios, placas ni vendedores.
CREATE TABLE IF NOT EXISTS bluebook.market_snapshot (
    id                   uuid           NOT NULL,
    country_code         varchar(2)     NOT NULL,
    snapshot_date        date           NOT NULL,
    make_key             varchar(120)   NOT NULL,
    model_key            varchar(250)   NOT NULL,
    brand                varchar(120)   NOT NULL,
    model                varchar(120)   NOT NULL,
    model_year           integer        NOT NULL,
    category             varchar(20)    NOT NULL,
    active_count         integer        NOT NULL,
    priced_count         integer        NOT NULL,
    price_median         numeric(18, 2),
    price_avg            numeric(18, 2),
    price_p10            numeric(18, 2),
    price_p90            numeric(18, 2),
    mileage_median       integer,
    usd_count            integer        NOT NULL DEFAULT 0,
    fx_rate              numeric(12, 4),
    period_days          integer        NOT NULL,
    sold_count           integer        NOT NULL DEFAULT 0,
    closing_price_median numeric(18, 2),
    days_listed_median   integer,
    demo                 boolean        NOT NULL DEFAULT false,
    created_at           timestamptz    NOT NULL DEFAULT now(),
    CONSTRAINT market_snapshot_pkey PRIMARY KEY (id),
    CONSTRAINT market_snapshot_group_uk UNIQUE (country_code, make_key, model_key, model_year, category, snapshot_date),
    CONSTRAINT market_snapshot_counts_ck CHECK (active_count >= 0 AND priced_count >= 0 AND priced_count <= active_count
        AND sold_count >= 0 AND usd_count >= 0 AND period_days > 0),
    CONSTRAINT market_snapshot_year_ck CHECK (model_year = 0 OR model_year BETWEEN 1900 AND 2200)
);

CREATE INDEX IF NOT EXISTS market_snapshot_day_ix ON bluebook.market_snapshot (country_code, snapshot_date);

-- 2. Bitácora del corte diario: una fila por país y día. Es lo que hace idempotente al job (si el día ya tiene corte,
--    no se repite) y lo que deja ver en el backoffice cuándo corrió por última vez.
CREATE TABLE IF NOT EXISTS bluebook.snapshot_run (
    country_code  varchar(2)   NOT NULL,
    snapshot_date date         NOT NULL,
    run_trigger   varchar(12)  NOT NULL,
    group_count   integer      NOT NULL,
    listing_count integer      NOT NULL,
    sold_count    integer      NOT NULL,
    price_changes integer      NOT NULL,
    fx_rate       numeric(12, 4),
    finished_at   timestamptz  NOT NULL,
    CONSTRAINT snapshot_run_pkey PRIMARY KEY (country_code, snapshot_date),
    CONSTRAINT snapshot_run_trigger_ck CHECK (run_trigger IN ('SCHEDULE', 'CATCH_UP', 'MANUAL'))
);

-- 3. Trayectoria de precio de cada anuncio (no existía: el anuncio solo guarda previous_price de la última rebaja).
--    Una fila por anuncio y día en que su precio, moneda o estado cambió respecto de la última fila; la primera fila es
--    el precio con que se vio por primera vez (o el precio final de un anuncio que ya estaba vendido). La escribe el
--    corte diario comparando con el anuncio, así que recoge cualquier vía de cambio (portal, importación, backoffice).
--    Dato interno: no se expone por anuncio.
CREATE TABLE IF NOT EXISTS listing.listing_price_history (
    id          uuid           NOT NULL,
    listing_id  uuid           NOT NULL,
    observed_on date           NOT NULL,
    price       numeric(18, 2) NOT NULL,
    currency    varchar(3)     NOT NULL,
    status      varchar(20)    NOT NULL,
    created_at  timestamptz    NOT NULL DEFAULT now(),
    CONSTRAINT listing_price_history_pkey PRIMARY KEY (id),
    CONSTRAINT listing_price_history_listing_fk FOREIGN KEY (listing_id) REFERENCES listing.listing (id) ON DELETE CASCADE,
    CONSTRAINT listing_price_history_day_uk UNIQUE (listing_id, observed_on),
    CONSTRAINT listing_price_history_price_ck CHECK (price > 0)
);
