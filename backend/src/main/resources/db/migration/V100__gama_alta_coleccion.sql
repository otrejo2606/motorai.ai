-- add-gama-alta-coleccion: «Gama alta y colección».
-- 1. El anuncio guarda los tres datos que el público necesita (segmento gama alta, colección aprobada y «Precio a
--    consultar»); los decide el módulo highend con reglas administrables. «premium» de la búsqueda usa high_end.
ALTER TABLE listing.listing
    ADD COLUMN high_end boolean NOT NULL DEFAULT false,
    ADD COLUMN collection boolean NOT NULL DEFAULT false,
    ADD COLUMN price_on_request boolean NOT NULL DEFAULT false;

CREATE INDEX listing_high_end_published_idx ON listing.listing (published_at DESC) WHERE high_end AND status = 'PUBLISHED';
CREATE INDEX listing_collection_published_idx ON listing.listing (published_at DESC) WHERE collection AND status = 'PUBLISHED';

CREATE SCHEMA IF NOT EXISTS highend;

-- 2. Reglas (una sola fila, la edita ADMIN). La marca premium siempre es gama alta, sin importar precio ni año; las
--    versiones deportivas o de lujo de cualquier marca también; el precio es solo una ruta adicional (₡35 M por defecto,
--    los dólares con el tipo de cambio del sistema). Clásico: 25 años o más sobre el año actual. Depósito de reserva en
--    la moneda del anuncio: ₡500 000 o US$1 000. legal_note: régimen de placas especiales y RTV de vehículos de
--    colección PENDIENTE de verificar por el dueño con una fuente oficial; vacío hasta entonces.
CREATE TABLE highend.segment_settings (
    id                       smallint      NOT NULL PRIMARY KEY CHECK (id = 1),
    premium_makes            jsonb         NOT NULL,
    model_rules              jsonb         NOT NULL,
    version_keywords         jsonb         NOT NULL,
    price_rule_enabled       boolean       NOT NULL DEFAULT true,
    price_threshold_crc      numeric(18,2) NOT NULL CHECK (price_threshold_crc > 0),
    collection_min_age_years integer       NOT NULL CHECK (collection_min_age_years BETWEEN 10 AND 100),
    deposit_amount_crc       numeric(18,2) NOT NULL CHECK (deposit_amount_crc > 0),
    deposit_amount_usd       numeric(18,2) NOT NULL CHECK (deposit_amount_usd > 0),
    reservation_days         integer       NOT NULL CHECK (reservation_days BETWEEN 1 AND 60),
    inspection_valid_days    integer       NOT NULL CHECK (inspection_valid_days BETWEEN 1 AND 730),
    legal_note               varchar(1000),
    updated_at               timestamptz   NOT NULL DEFAULT now(),
    updated_by               varchar(255)  NOT NULL DEFAULT 'migration',
    version                  bigint        NOT NULL DEFAULT 0
);

INSERT INTO highend.segment_settings (id, premium_makes, model_rules, version_keywords, price_threshold_crc,
                                      collection_min_age_years, deposit_amount_crc, deposit_amount_usd,
                                      reservation_days, inspection_valid_days)
VALUES (1,
        '["MERCEDES-BENZ", "BMW", "AUDI", "LEXUS", "PORSCHE", "LAND-ROVER", "VOLVO", "JAGUAR", "INFINITI", "ACURA",
          "GENESIS", "MASERATI", "ALFA-ROMEO", "TESLA", "MINI", "CADILLAC", "LINCOLN", "ASTON-MARTIN", "BENTLEY",
          "FERRARI", "LAMBORGHINI", "MCLAREN", "ROLLS-ROYCE"]',
        '["TOYOTA:LAND-CRUISER", "VOLKSWAGEN:TOUAREG", "NISSAN:PATROL", "CHEVROLET:CORVETTE", "JEEP:GRAND-WAGONEER"]',
        '["AMG", "M", "M Sport", "RS", "S line", "GR", "Type R", "Nismo", "Raptor", "Denali", "Platinum", "Limited",
          "TRD Pro", "SRT", "Shelby", "R-Line"]',
        35000000, 25, 500000, 1000, 7, 180)
ON CONFLICT (id) DO NOTHING;

-- 3. Segmento de cada anuncio: por qué entró (solo backoffice), decisión manual con motivo, opciones del vendedor y
--    estado de la marca de colección (la aprueba el backoffice).
CREATE TABLE highend.listing_segment (
    listing_id             uuid         NOT NULL PRIMARY KEY,
    seller_id              uuid         NOT NULL,
    high_end               boolean      NOT NULL DEFAULT false,
    reasons                jsonb        NOT NULL DEFAULT '[]',
    matched_rule           varchar(200),
    segment_override       varchar(10)  CHECK (segment_override IN ('INCLUDE', 'EXCLUDE')),
    override_reason        varchar(500),
    override_by            varchar(255),
    override_at            timestamptz,
    price_on_request       boolean      NOT NULL DEFAULT false,
    verified_buyers_only   boolean      NOT NULL DEFAULT false,
    collection_status      varchar(20)  NOT NULL DEFAULT 'NONE'
        CHECK (collection_status IN ('NONE', 'PENDING', 'APPROVED', 'REJECTED')),
    collection_note        varchar(500),
    collection_reviewed_by varchar(255),
    collection_reviewed_at timestamptz,
    evaluated_at           timestamptz,
    version                bigint       NOT NULL DEFAULT 0,
    created_at             timestamptz  NOT NULL,
    created_by             varchar(255) NOT NULL,
    updated_at             timestamptz  NOT NULL,
    updated_by             varchar(255) NOT NULL,
    CONSTRAINT listing_segment_override_reason_ck CHECK (segment_override IS NULL OR override_reason IS NOT NULL)
);
CREATE INDEX listing_segment_high_end_idx ON highend.listing_segment (updated_at DESC) WHERE high_end;
CREATE INDEX listing_segment_collection_idx ON highend.listing_segment (collection_status) WHERE collection_status <> 'NONE';

-- 4. Datos de colección declarados por el vendedor; chasis y VIN contra el Registro los marca el backoffice.
CREATE TABLE highend.collection_profile (
    listing_id             uuid         NOT NULL PRIMARY KEY REFERENCES highend.listing_segment (listing_id),
    engine_description     varchar(160),
    engine_original        boolean,
    numbers_matching       boolean,
    gearbox_description    varchar(160),
    gearbox_original       boolean,
    factory_paint          boolean,
    paint_color            varchar(80),
    restoration_level      varchar(20)  NOT NULL DEFAULT 'ORIGINAL'
        CHECK (restoration_level IN ('ORIGINAL', 'RESTORED', 'CONCOURS', 'RESTOMOD')),
    restoration_year       integer      CHECK (restoration_year BETWEEN 1900 AND 2100),
    condition_summary      varchar(500),
    owners_count           integer      CHECK (owners_count BETWEEN 1 AND 50),
    owner_story            varchar(4000),
    chassis_vin_status     varchar(20)  NOT NULL DEFAULT 'DECLARED'
        CHECK (chassis_vin_status IN ('DECLARED', 'MATCHES', 'MISMATCH')),
    chassis_vin_checked_by varchar(255),
    chassis_vin_checked_at timestamptz,
    created_at             timestamptz  NOT NULL,
    created_by             varchar(255) NOT NULL,
    updated_at             timestamptz  NOT NULL,
    updated_by             varchar(255) NOT NULL
);

CREATE TABLE highend.collection_document (
    id          uuid         NOT NULL PRIMARY KEY,
    listing_id  uuid         NOT NULL REFERENCES highend.listing_segment (listing_id),
    kind        varchar(30)  NOT NULL CHECK (kind IN ('RESTORATION_INVOICES', 'PROCESS_PHOTOS', 'MANUAL_AND_TOOLS',
                                                      'REGISTRY', 'PERIOD_DOCUMENTS', 'OTHER')),
    title       varchar(160) NOT NULL,
    detail      varchar(300),
    status      varchar(20)  NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'VERIFIED', 'INCLUDED', 'REJECTED')),
    review_note varchar(300),
    reviewed_by varchar(255),
    reviewed_at timestamptz,
    created_at  timestamptz  NOT NULL,
    created_by  varchar(255) NOT NULL,
    updated_at  timestamptz  NOT NULL,
    updated_by  varchar(255) NOT NULL,
    CONSTRAINT collection_document_rejection_ck CHECK (status <> 'REJECTED' OR review_note IS NOT NULL)
);
CREATE INDEX collection_document_listing_idx ON highend.collection_document (listing_id, created_at);
CREATE INDEX collection_document_pending_idx ON highend.collection_document (created_at) WHERE status = 'PENDING';

-- 5. «Valoración por especialista» en lugar del precio justo (los clásicos no tienen comparables suficientes).
CREATE TABLE highend.specialist_appraisal (
    id           uuid          NOT NULL PRIMARY KEY,
    listing_id   uuid          NOT NULL,
    amount       numeric(18,2) NOT NULL CHECK (amount > 0),
    range_min    numeric(18,2) NOT NULL CHECK (range_min > 0),
    range_max    numeric(18,2) NOT NULL,
    currency     varchar(3)    NOT NULL CHECK (currency IN ('CRC', 'USD')),
    appraised_on date          NOT NULL,
    partner_id   uuid,
    partner_name varchar(160)  NOT NULL,
    notes        varchar(1000),
    created_at   timestamptz   NOT NULL,
    created_by   varchar(255)  NOT NULL,
    updated_at   timestamptz   NOT NULL,
    updated_by   varchar(255)  NOT NULL,
    CONSTRAINT specialist_appraisal_range_ck CHECK (range_min <= amount AND amount <= range_max)
);
CREATE INDEX specialist_appraisal_listing_idx ON highend.specialist_appraisal (listing_id, appraised_on DESC);

-- 6. Inspección extendida (gama alta) o de especialista (colección) en taller aliado: solo una vigente muestra la
--    etiqueta «Inspección extendida». Puede citar la inspección del módulo inspection que amplía.
CREATE TABLE highend.extended_inspection (
    id             uuid         NOT NULL PRIMARY KEY,
    listing_id     uuid         NOT NULL,
    kind           varchar(20)  NOT NULL CHECK (kind IN ('EXTENDED', 'SPECIALIST')),
    partner_id     uuid,
    partner_name   varchar(160) NOT NULL,
    inspected_on   date         NOT NULL,
    points_checked integer      NOT NULL CHECK (points_checked > 0),
    summary        varchar(500),
    inspection_id  uuid,
    items          jsonb        NOT NULL DEFAULT '[]',
    created_at     timestamptz  NOT NULL,
    created_by     varchar(255) NOT NULL,
    updated_at     timestamptz  NOT NULL,
    updated_by     varchar(255) NOT NULL
);
CREATE INDEX extended_inspection_listing_idx ON highend.extended_inspection (listing_id, inspected_on DESC);

-- 7. «Hablar con asesor» y «Solicitar precio».
CREATE TABLE highend.advisor_request (
    id           uuid         NOT NULL PRIMARY KEY,
    listing_id   uuid         NOT NULL,
    buyer_id     uuid         NOT NULL,
    kind         varchar(10)  NOT NULL CHECK (kind IN ('ADVISOR', 'PRICE')),
    message      varchar(500),
    status       varchar(20)  NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CONTACTED', 'CLOSED')),
    handled_note varchar(500),
    handled_by   varchar(255),
    handled_at   timestamptz,
    created_at   timestamptz  NOT NULL,
    created_by   varchar(255) NOT NULL,
    updated_at   timestamptz  NOT NULL,
    updated_by   varchar(255) NOT NULL
);
CREATE INDEX advisor_request_status_idx ON highend.advisor_request (status, created_at DESC);
CREATE UNIQUE INDEX advisor_request_open_uq ON highend.advisor_request (listing_id, buyer_id) WHERE status = 'OPEN';

-- 8. «Reservar con depósito»: pagado en línea por el módulo de pagos en la moneda del anuncio; reservado por los días
--    configurados; el backoffice lo devuelve (el carro no coincide con el informe) o lo aplica a la compra. Una sola
--    reserva retiene el anuncio a la vez.
CREATE TABLE highend.reservation (
    id               uuid          NOT NULL PRIMARY KEY,
    listing_id       uuid          NOT NULL,
    buyer_id         uuid          NOT NULL,
    seller_id        uuid          NOT NULL,
    amount           numeric(18,2) NOT NULL CHECK (amount > 0),
    currency         varchar(3)    NOT NULL CHECK (currency IN ('CRC', 'USD')),
    reservation_days integer       NOT NULL CHECK (reservation_days > 0),
    status           varchar(20)   NOT NULL DEFAULT 'PENDING_PAYMENT'
        CHECK (status IN ('PENDING_PAYMENT', 'ACTIVE', 'EXPIRED', 'CANCELLED', 'REFUNDED', 'APPLIED')),
    charge_id        uuid,
    paid_at          timestamptz,
    reserved_until   timestamptz,
    decision_reason  varchar(500),
    decided_by       varchar(255),
    decided_at       timestamptz,
    version          bigint        NOT NULL DEFAULT 0,
    created_at       timestamptz   NOT NULL,
    created_by       varchar(255)  NOT NULL,
    updated_at       timestamptz   NOT NULL,
    updated_by       varchar(255)  NOT NULL,
    CONSTRAINT reservation_active_until_ck CHECK (status <> 'ACTIVE' OR reserved_until IS NOT NULL),
    CONSTRAINT reservation_decision_ck CHECK (status NOT IN ('REFUNDED', 'APPLIED') OR decision_reason IS NOT NULL)
);
CREATE UNIQUE INDEX reservation_holding_uq ON highend.reservation (listing_id) WHERE status IN ('PENDING_PAYMENT', 'ACTIVE');
CREATE INDEX reservation_buyer_idx ON highend.reservation (buyer_id, created_at DESC);
CREATE INDEX reservation_due_idx ON highend.reservation (reserved_until) WHERE status = 'ACTIVE';

-- 9. Cobro del depósito.
ALTER TABLE payment.charge DROP CONSTRAINT IF EXISTS charge_purpose_ck;
ALTER TABLE payment.charge ADD CONSTRAINT charge_purpose_ck CHECK (purpose IN ('REGISTRY_REQUEST', 'INSPECTION',
    'PROMOTION', 'LISTING_PUBLICATION', 'VERIFICATION_ORDER', 'INCLUDED_WARRANTY', 'ASSISTED_SALE', 'PARTS_ORDER',
    'COLLECTION_DEPOSIT'));

-- 10. Primera evaluación por marca (el job del módulo afina modelos, versiones y precio en minutos).
UPDATE listing.listing l SET high_end = true
WHERE l.category IN ('CAR', 'VAN')
  AND coalesce(nullif(l.catalog_make_code, ''), upper(regexp_replace(trim(coalesce(l.brand, '')), '[^A-Za-z0-9]+', '-', 'g')))
      IN (SELECT jsonb_array_elements_text(premium_makes) FROM highend.segment_settings WHERE id = 1);
