-- add-plan-maestro-comercial (Plan maestro, secciones 2 y 4): código corto y estable de cada anuncio («MOT-2587»), el
-- WhatsApp voluntario del vendedor por anuncio, clics de salida de «Escribir al vendedor» y «Pedir verificación», la
-- ficha asociada a una conversación de WhatsApp y la venta asistida («Cierre Seguro») con su comisión.

-- 1. Código público del anuncio: «MOT-» y solo dígitos (los códigos de solicitudes a aliados, MOT-XXXXX, siempre llevan
--    al menos una letra desde esta versión). Los anuncios existentes reciben su código por orden de creación desde 1001.
CREATE SEQUENCE listing.listing_code_seq START WITH 1001 MINVALUE 1001;

ALTER TABLE listing.listing ADD COLUMN public_code varchar(14);

UPDATE listing.listing l
SET public_code = 'MOT-' || numbered.n
FROM (SELECT id, 1000 + row_number() OVER (ORDER BY created_at, id) AS n FROM listing.listing) numbered
WHERE numbered.id = l.id;

SELECT setval('listing.listing_code_seq',
              GREATEST(1001, (SELECT coalesce(max(substring(public_code FROM 5)::bigint), 1000) + 1
                              FROM listing.listing)), false);

ALTER TABLE listing.listing
    ALTER COLUMN public_code SET DEFAULT ('MOT-' || nextval('listing.listing_code_seq')),
    ALTER COLUMN public_code SET NOT NULL,
    ADD CONSTRAINT listing_public_code_uk UNIQUE (public_code),
    ADD CONSTRAINT listing_public_code_ck CHECK (public_code ~ '^MOT-[0-9]{4,10}$');

-- 2. WhatsApp del vendedor para este anuncio: solo si el vendedor lo escribe (consentimiento explícito). Nunca se
--    publica el número: el portal recibe un indicador y el clic pasa por el backend, que redirige a wa.me.
ALTER TABLE listing.listing
    ADD COLUMN contact_whatsapp varchar(15),
    ADD CONSTRAINT listing_contact_whatsapp_ck CHECK (contact_whatsapp IS NULL OR contact_whatsapp ~ '^[0-9]{8,15}$');

-- 3. Clics de salida por día (un visitante cuenta una vez por día y botón).
ALTER TABLE listing.listing_view_daily
    ADD COLUMN seller_whatsapp_clicks integer NOT NULL DEFAULT 0,
    ADD COLUMN verify_clicks          integer NOT NULL DEFAULT 0,
    ADD CONSTRAINT listing_view_daily_clicks_ck CHECK (seller_whatsapp_clicks >= 0 AND verify_clicks >= 0);

-- 4. La ficha por la que escribió la persona («Quiero verificar el … MOT-2587»).
ALTER TABLE messaging.conversation ADD COLUMN listing_id uuid;
ALTER TABLE messaging.conversation_link DROP CONSTRAINT conversation_link_kind_ck;
ALTER TABLE messaging.conversation_link ADD CONSTRAINT conversation_link_kind_ck
    CHECK (kind IN ('VERIFICATION_ORDER', 'PARTNER_REQUEST', 'CLAIM', 'LISTING'));

-- 5. Cobro de la comisión de la venta asistida.
ALTER TABLE payment.charge DROP CONSTRAINT IF EXISTS charge_purpose_ck;
ALTER TABLE payment.charge ADD CONSTRAINT charge_purpose_ck
    CHECK (purpose IN ('REGISTRY_REQUEST', 'INSPECTION', 'PROMOTION', 'LISTING_PUBLICATION', 'VERIFICATION_ORDER',
                       'INCLUDED_WARRANTY', 'ASSISTED_SALE'));

-- 6. Venta asistida («Cierre Seguro»): servicio voluntario. Las condiciones aceptadas se copian en la solicitud (tasa,
--    mínimo, máximo, plazo de atribución y crédito) con su versión y fecha, para que un cambio de configuración no
--    altere lo pactado. Solo se cobra con servicio aceptado, comprador atribuible, precio final documentado y cierre
--    confirmado por el backoffice.
CREATE SCHEMA IF NOT EXISTS assisted_sale;

CREATE TABLE assisted_sale.sale_request (
    id                uuid          NOT NULL,
    listing_id        uuid          NOT NULL,
    listing_code      varchar(14)   NOT NULL,
    listing_title     varchar(160)  NOT NULL,
    seller_id         uuid          NOT NULL,
    seller_kind       varchar(10)   NOT NULL,
    plate             varchar(20),
    status            varchar(12)   NOT NULL,
    terms_version     varchar(20)   NOT NULL,
    terms_accepted_at timestamptz   NOT NULL,
    rate              numeric(6, 4) NOT NULL,
    min_fee           numeric(12, 2) NOT NULL,
    max_fee           numeric(12, 2) NOT NULL,
    fee_currency      varchar(3)    NOT NULL,
    attribution_days  integer       NOT NULL,
    credit_amount     numeric(12, 2) NOT NULL,
    accepted_at       timestamptz,
    accepted_by       varchar(255),
    closed_at         timestamptz,
    closed_by         varchar(255),
    final_price       numeric(18, 2),
    final_currency    varchar(3),
    exchange_rate     numeric(12, 4),
    final_price_fee   numeric(18, 2),
    evidence          varchar(1000),
    buyer_lead_id     uuid,
    attributed        boolean,
    credit_applied    boolean,
    gross_fee         numeric(12, 2),
    commission        numeric(12, 2),
    charge_id         uuid,
    charge_status     varchar(15),
    charge_paid_at    timestamptz,
    cancelled_at      timestamptz,
    cancelled_by      varchar(255),
    cancel_reason     varchar(300),
    version           bigint        NOT NULL DEFAULT 0,
    created_at        timestamptz   NOT NULL,
    created_by        varchar(255)  NOT NULL,
    updated_at        timestamptz   NOT NULL,
    updated_by        varchar(255)  NOT NULL,
    CONSTRAINT sale_request_pkey PRIMARY KEY (id),
    CONSTRAINT sale_request_status_ck CHECK (status IN ('REQUESTED', 'ACTIVE', 'CLOSED', 'CANCELLED')),
    CONSTRAINT sale_request_seller_kind_ck CHECK (seller_kind IN ('PRIVATE', 'DEALER')),
    CONSTRAINT sale_request_terms_ck CHECK (rate > 0 AND rate < 1 AND min_fee >= 0 AND max_fee >= min_fee
                                            AND attribution_days > 0 AND credit_amount >= 0),
    CONSTRAINT sale_request_charge_status_ck CHECK (charge_status IS NULL
        OR charge_status IN ('NONE', 'PENDING', 'PAID', 'UNPAID', 'NO_PROVIDER')),
    CONSTRAINT sale_request_accepted_ck CHECK (status = 'REQUESTED' OR status = 'CANCELLED' OR accepted_at IS NOT NULL),
    CONSTRAINT sale_request_closed_ck CHECK (status <> 'CLOSED' OR (closed_at IS NOT NULL AND final_price IS NOT NULL
        AND final_price > 0 AND evidence IS NOT NULL AND commission IS NOT NULL AND attributed IS NOT NULL)),
    CONSTRAINT sale_request_commission_ck CHECK (commission IS NULL OR (commission >= 0
        AND (attributed OR commission = 0))),
    CONSTRAINT sale_request_cancelled_ck CHECK (status <> 'CANCELLED' OR (cancelled_at IS NOT NULL
        AND cancel_reason IS NOT NULL))
);
-- Una sola solicitud abierta por anuncio.
CREATE UNIQUE INDEX ux_sale_request_open_listing ON assisted_sale.sale_request (listing_id)
    WHERE status IN ('REQUESTED', 'ACTIVE');
CREATE INDEX ix_sale_request_seller ON assisted_sale.sale_request (seller_id, created_at);
CREATE INDEX ix_sale_request_status ON assisted_sale.sale_request (status, created_at);

-- Interesados atribuidos: datos mínimos (nombre, teléfono y fecha en que Motoria lo presentó). Un contacto previo
-- documentado del vendedor no es atribuible.
CREATE TABLE assisted_sale.lead (
    id             uuid          NOT NULL,
    request_id     uuid          NOT NULL,
    name           varchar(120)  NOT NULL,
    phone          varchar(30)   NOT NULL,
    introduced_on  date          NOT NULL,
    prior_contact  boolean       NOT NULL DEFAULT false,
    note           varchar(300),
    created_at     timestamptz   NOT NULL,
    created_by     varchar(255)  NOT NULL,
    updated_at     timestamptz   NOT NULL,
    updated_by     varchar(255)  NOT NULL,
    CONSTRAINT lead_pkey PRIMARY KEY (id),
    CONSTRAINT lead_request_fk FOREIGN KEY (request_id) REFERENCES assisted_sale.sale_request (id) ON DELETE CASCADE
);
CREATE INDEX ix_lead_request ON assisted_sale.lead (request_id, introduced_on);
