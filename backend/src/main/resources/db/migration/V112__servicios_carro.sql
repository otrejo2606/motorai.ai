-- add-servicios-carro: «Servicios para su carro» (detailing, latonería y pintura, wrap y vinil, polarizado y PPF,
-- instalación de accesorios y sesión de fotos) ofrecidos por aliados verificados del módulo partner.
-- Esquema propio «servicios»; los aliados, las tiendas, los cobros y los medios se referencian por UUID (sin FK entre
-- esquemas). Los montos son colones (CRC). Ver openspec/changes/add-servicios-carro/design.md.

CREATE SCHEMA IF NOT EXISTS servicios;

-- 1. Parámetros que el ADMIN cambia desde el backoffice (una sola fila). La comisión de Motoria es por categoría
--    (porcentaje del precio del servicio reservado y pagado en línea); sin valor para una categoría vale la general.
--    El texto informativo del polarizado queda VACÍO por defecto: Motoria no afirma límites legales; el ADMIN lo
--    llena con la fuente oficial si lo desea.
CREATE TABLE servicios.settings (
    id                      smallint      NOT NULL,
    commission_pct          jsonb         NOT NULL,
    default_commission_pct  numeric(5, 2) NOT NULL,
    quote_response_hours    integer       NOT NULL,
    quote_radius_km         integer       NOT NULL,
    quote_max_partners      integer       NOT NULL,
    seller_discount_pct     numeric(5, 2) NOT NULL,
    tint_info_text          varchar(600),
    tint_info_source        varchar(300),
    version                 bigint        NOT NULL,
    created_at              timestamptz   NOT NULL,
    created_by              varchar(255)  NOT NULL,
    updated_at              timestamptz   NOT NULL,
    updated_by              varchar(255)  NOT NULL,
    CONSTRAINT settings_pkey PRIMARY KEY (id),
    CONSTRAINT settings_single_ck CHECK (id = 1),
    CONSTRAINT settings_commission_ck CHECK (default_commission_pct >= 0 AND default_commission_pct <= 50),
    CONSTRAINT settings_quote_ck CHECK (quote_response_hours BETWEEN 1 AND 168 AND quote_radius_km BETWEEN 1 AND 300
        AND quote_max_partners BETWEEN 1 AND 10),
    CONSTRAINT settings_seller_discount_ck CHECK (seller_discount_pct >= 0 AND seller_discount_pct <= 25)
);

INSERT INTO servicios.settings (id, commission_pct, default_commission_pct, quote_response_hours, quote_radius_km,
                                quote_max_partners, seller_discount_pct, tint_info_text, tint_info_source, version,
                                created_at, created_by, updated_at, updated_by)
VALUES (1, '{}'::jsonb, 12, 24, 40, 5, 10, NULL, NULL, 0, now(), 'flyway', now(), 'flyway')
ON CONFLICT (id) DO NOTHING;

-- 2. Servicio que publica un aliado: precio por tamaño de vehículo (JSON tamaño -> colones; un tamaño sin precio no se
--    ofrece), duración, qué incluye, garantía y recargo opcional a domicilio. booking_mode QUOTE (wrap, latonería):
--    el cliente pide cotización, no reserva directa. Colores y acabados solo en WRAP; categorías de productos que
--    instala solo en INSTALLATION.
CREATE TABLE servicios.service (
    id                 uuid           NOT NULL,
    partner_id         uuid           NOT NULL,
    category           varchar(20)    NOT NULL,
    booking_mode       varchar(10)    NOT NULL,
    title              varchar(120)   NOT NULL,
    summary            varchar(400),
    includes           jsonb          NOT NULL,
    warranty           varchar(200),
    duration_minutes   integer        NOT NULL,
    prices             jsonb          NOT NULL,
    mobile_available   boolean        NOT NULL,
    mobile_surcharge   numeric(12, 2),
    colors             jsonb          NOT NULL,
    finishes           jsonb          NOT NULL,
    install_categories jsonb          NOT NULL,
    status             varchar(10)    NOT NULL,
    sort_order         integer        NOT NULL,
    version            bigint         NOT NULL,
    created_at         timestamptz    NOT NULL,
    created_by         varchar(255)   NOT NULL,
    updated_at         timestamptz    NOT NULL,
    updated_by         varchar(255)   NOT NULL,
    CONSTRAINT service_pkey PRIMARY KEY (id),
    CONSTRAINT service_category_ck CHECK (category IN ('DETAILING', 'BODY_PAINT', 'WRAP', 'TINT_PPF', 'INSTALLATION',
        'PHOTO_SESSION')),
    CONSTRAINT service_mode_ck CHECK (booking_mode IN ('BOOK', 'QUOTE')),
    CONSTRAINT service_status_ck CHECK (status IN ('ACTIVE', 'PAUSED')),
    CONSTRAINT service_duration_ck CHECK (duration_minutes BETWEEN 15 AND 43200),
    CONSTRAINT service_surcharge_ck CHECK (mobile_surcharge IS NULL OR mobile_surcharge >= 0)
);
CREATE INDEX ix_service_category ON servicios.service (category, status);
CREATE INDEX ix_service_partner ON servicios.service (partner_id);

-- 3. Solicitud de cotización (latonería con fotos a talleres cercanos; wrap a un aliado). photos: ids de medios del
--    cliente (clase SERVICE_PHOTO) o fotos del informe de inspección del mismo dueño. Solo la ubicación aproximada
--    (centroide del cantón o distrito), nunca la posición exacta.
CREATE TABLE servicios.quote_request (
    id             uuid          NOT NULL,
    code           varchar(12)   NOT NULL,
    customer_id    uuid          NOT NULL,
    category       varchar(20)   NOT NULL,
    service_id     uuid,
    description    varchar(1000) NOT NULL,
    photos         jsonb         NOT NULL,
    vehicle_title  varchar(160),
    vehicle_size   varchar(10)   NOT NULL,
    garage_car_id  uuid,
    place_code     varchar(8),
    place_name     varchar(120),
    latitude       numeric(9, 6),
    longitude      numeric(9, 6),
    wrap_color     varchar(60),
    wrap_color_hex varchar(7),
    wrap_finish    varchar(10),
    inspection_id  uuid,
    finding_id     uuid,
    damage_label   varchar(160),
    status         varchar(12)   NOT NULL,
    respond_by     timestamptz   NOT NULL,
    booking_id     uuid,
    version        bigint        NOT NULL,
    created_at     timestamptz   NOT NULL,
    created_by     varchar(255)  NOT NULL,
    updated_at     timestamptz   NOT NULL,
    updated_by     varchar(255)  NOT NULL,
    CONSTRAINT quote_request_pkey PRIMARY KEY (id),
    CONSTRAINT quote_request_code_key UNIQUE (code),
    CONSTRAINT quote_request_category_ck CHECK (category IN ('BODY_PAINT', 'WRAP')),
    CONSTRAINT quote_request_status_ck CHECK (status IN ('OPEN', 'BOOKED', 'CLOSED', 'CANCELLED')),
    CONSTRAINT quote_request_finish_ck CHECK (wrap_finish IS NULL OR wrap_finish IN ('GLOSS', 'SATIN', 'MATTE'))
);
CREATE INDEX ix_quote_request_customer ON servicios.quote_request (customer_id, created_at DESC);
CREATE INDEX ix_quote_request_open ON servicios.quote_request (respond_by) WHERE status = 'OPEN';

-- 4. Cotización de un aliado a una solicitud: la fila existe solo para los aliados a los que se envió (un aliado ve
--    únicamente sus filas). Responde con precio, plazo y garantía antes de respond_by de la solicitud.
CREATE TABLE servicios.partner_quote (
    id          uuid           NOT NULL,
    request_id  uuid           NOT NULL,
    partner_id  uuid           NOT NULL,
    distance_km numeric(6, 1),
    status      varchar(12)    NOT NULL,
    price       numeric(12, 2),
    work_days   integer,
    warranty    varchar(200),
    note        varchar(500),
    answered_at timestamptz,
    answered_by uuid,
    version     bigint         NOT NULL,
    created_at  timestamptz    NOT NULL,
    created_by  varchar(255)   NOT NULL,
    updated_at  timestamptz    NOT NULL,
    updated_by  varchar(255)   NOT NULL,
    CONSTRAINT partner_quote_pkey PRIMARY KEY (id),
    CONSTRAINT partner_quote_request_fk FOREIGN KEY (request_id) REFERENCES servicios.quote_request (id),
    CONSTRAINT partner_quote_once_key UNIQUE (request_id, partner_id),
    CONSTRAINT partner_quote_status_ck CHECK (status IN ('PENDING', 'ANSWERED', 'DECLINED', 'EXPIRED', 'ACCEPTED',
        'NOT_CHOSEN')),
    CONSTRAINT partner_quote_answer_ck CHECK (status NOT IN ('ANSWERED', 'ACCEPTED')
        OR (price > 0 AND work_days BETWEEN 1 AND 90))
);
CREATE INDEX ix_partner_quote_partner ON servicios.partner_quote (partner_id, status);

-- 5. Reserva de un servicio en la agenda del aliado (un espacio de su horario, como las sesiones de inspección). El
--    precio sale del servidor (tamaño del vehículo, recargo a domicilio, cotización aceptada) y se guarda con la
--    comisión de Motoria: el descuento de un pack o del vendedor lo asume Motoria de su comisión, el aliado recibe lo
--    mismo (partner_payout). PENDING_PAYMENT retiene el espacio hasta hold_until.
CREATE TABLE servicios.booking (
    id               uuid           NOT NULL,
    code             varchar(12)    NOT NULL,
    service_id       uuid           NOT NULL,
    partner_id       uuid           NOT NULL,
    customer_id      uuid           NOT NULL,
    category         varchar(20)    NOT NULL,
    service_title    varchar(120)   NOT NULL,
    vehicle_title    varchar(160),
    vehicle_size     varchar(10)    NOT NULL,
    garage_car_id    uuid,
    listing_id       uuid,
    starts_at        timestamptz    NOT NULL,
    ends_at          timestamptz    NOT NULL,
    mobile           boolean        NOT NULL,
    address          varchar(300),
    wrap_color       varchar(60),
    wrap_finish      varchar(10),
    price            numeric(12, 2) NOT NULL,
    surcharge        numeric(12, 2) NOT NULL,
    discount         numeric(12, 2) NOT NULL,
    discount_reason  varchar(10),
    total            numeric(12, 2) NOT NULL,
    commission_pct   numeric(5, 2)  NOT NULL,
    commission_gross numeric(12, 2) NOT NULL,
    commission       numeric(12, 2) NOT NULL,
    partner_payout   numeric(12, 2) NOT NULL,
    currency         varchar(3)     NOT NULL,
    status           varchar(20)    NOT NULL,
    hold_until       timestamptz,
    charge_id        uuid,
    purchase_id      uuid,
    kit_id           uuid,
    quote_id         uuid,
    with_products    boolean        NOT NULL,
    paid_at          timestamptz,
    completed_at     timestamptz,
    cancelled_at     timestamptz,
    cancel_reason    varchar(300),
    refund_requested boolean        NOT NULL,
    rating           smallint,
    rating_comment   varchar(500),
    rated_at         timestamptz,
    version          bigint         NOT NULL,
    created_at       timestamptz    NOT NULL,
    created_by       varchar(255)   NOT NULL,
    updated_at       timestamptz    NOT NULL,
    updated_by       varchar(255)   NOT NULL,
    CONSTRAINT booking_pkey PRIMARY KEY (id),
    CONSTRAINT booking_code_key UNIQUE (code),
    CONSTRAINT booking_status_ck CHECK (status IN ('PENDING_PAYMENT', 'CONFIRMED', 'COMPLETED', 'CANCELLED', 'EXPIRED',
        'NO_SHOW')),
    CONSTRAINT booking_size_ck CHECK (vehicle_size IN ('COMPACT', 'SEDAN', 'SUV', 'LARGE', 'VAN')),
    CONSTRAINT booking_amounts_ck CHECK (price >= 0 AND surcharge >= 0 AND discount >= 0 AND total >= 0
        AND partner_payout >= 0),
    CONSTRAINT booking_discount_reason_ck CHECK (discount_reason IS NULL OR discount_reason IN ('PACK', 'SELLER')),
    CONSTRAINT booking_rating_ck CHECK (rating IS NULL OR rating BETWEEN 1 AND 5),
    CONSTRAINT booking_times_ck CHECK (ends_at > starts_at)
);
CREATE INDEX ix_booking_partner_start ON servicios.booking (partner_id, starts_at);
CREATE INDEX ix_booking_customer ON servicios.booking (customer_id, created_at DESC);
CREATE INDEX ix_booking_purchase ON servicios.booking (purchase_id) WHERE purchase_id IS NOT NULL;
CREATE INDEX ix_booking_pending ON servicios.booking (hold_until) WHERE status = 'PENDING_PAYMENT';

-- 6. Packs mixtos: un kit curado por Motoria (parts.kit, V108) puede llevar además servicios de aliados. Se compra
--    completo en un solo cobro; el servicio exige elegir la cita en el mismo paso.
ALTER TABLE parts.kit ADD COLUMN IF NOT EXISTS services jsonb NOT NULL DEFAULT '[]'::jsonb;

-- 7. Nuevo propósito de cobro y tipo de notificación, ampliando las restricciones vigentes (como V101, sin lista fija).
DO $$
DECLARE
    def text;
    codes text[];
BEGIN
    SELECT pg_get_constraintdef(oid) INTO def FROM pg_constraint WHERE conname = 'charge_purpose_ck';
    IF def IS NOT NULL THEN
        SELECT array_agg(DISTINCT m[1]) INTO codes FROM regexp_matches(def, '''([A-Z0-9_]+)''', 'g') AS m;
        IF NOT codes @> ARRAY['CAR_SERVICE'] THEN
            SELECT array_agg(DISTINCT c ORDER BY c) INTO codes FROM unnest(codes || ARRAY['CAR_SERVICE']) AS c;
            EXECUTE 'ALTER TABLE payment.charge DROP CONSTRAINT charge_purpose_ck';
            EXECUTE 'ALTER TABLE payment.charge ADD CONSTRAINT charge_purpose_ck CHECK (purpose IN ('
                || (SELECT string_agg(quote_literal(c), ', ') FROM unnest(codes) AS c) || '))';
        END IF;
    END IF;
    SELECT pg_get_constraintdef(oid) INTO def FROM pg_constraint WHERE conname = 'notification_type_ck';
    IF def IS NOT NULL THEN
        SELECT array_agg(DISTINCT m[1]) INTO codes FROM regexp_matches(def, '''([A-Z0-9_]+)''', 'g') AS m;
        IF NOT codes @> ARRAY['CAR_SERVICE'] THEN
            SELECT array_agg(DISTINCT c ORDER BY c) INTO codes FROM unnest(codes || ARRAY['CAR_SERVICE']) AS c;
            EXECUTE 'ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck';
            EXECUTE 'ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck CHECK (type IN ('
                || (SELECT string_agg(quote_literal(c), ', ') FROM unnest(codes) AS c) || '))';
        END IF;
    END IF;
END $$;
