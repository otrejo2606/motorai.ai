-- add-marketplace-accesorios: «Accesorios y repuestos». Tiendas aliadas (llanteras, repuestos, accesorios, audio)
-- publican productos de categorías administrables (llantas, aros, baterías, aceites, frenos, luces, audio, seguridad,
-- exterior, interior, limpieza). El comprador arma un carrito por tienda y paga en línea con el módulo de pagos
-- (puerto ChargePort, agnóstico del banco); la tienda confirma existencias en 24 h o el pedido se cancela con reembolso.
-- Motoria cobra como comercio y paga a cada tienda en una liquidación quincenal: ventas completadas − comisión −
-- reembolsos. Una venta entra a liquidar cuando el pedido se completa, al cerrar la ventana de devolución de 7 días.

-- Aviso PARTS_ORDER y cobro PARTS_ORDER: se agregan al CHECK vigente (sea cual sea la lista que dejaron otras
-- migraciones, como LISTING_QUESTION o NOTARY_CASE) para no pisar valores de otros cambios.
DO $$
DECLARE
    def text;
BEGIN
    SELECT pg_get_constraintdef(oid) INTO def FROM pg_constraint WHERE conname = 'notification_type_ck';
    IF def IS NOT NULL AND position('''PARTS_ORDER''' IN def) = 0 THEN
        def := regexp_replace(def, '\]\)::text\[\]', ', ''PARTS_ORDER''::character varying])::text[]');
        EXECUTE 'ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck';
        EXECUTE 'ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck ' || def;
    END IF;
    SELECT pg_get_constraintdef(oid) INTO def FROM pg_constraint WHERE conname = 'charge_purpose_ck';
    IF def IS NOT NULL AND position('''PARTS_ORDER''' IN def) = 0 THEN
        def := regexp_replace(def, '\]\)::text\[\]', ', ''PARTS_ORDER''::character varying])::text[]');
        EXECUTE 'ALTER TABLE payment.charge DROP CONSTRAINT charge_purpose_ck';
        EXECUTE 'ALTER TABLE payment.charge ADD CONSTRAINT charge_purpose_ck ' || def;
    END IF;
END $$;

-- Mi Garaje: medida de llanta del carro, escrita por el propietario (forma canónica 225/55R18).
ALTER TABLE garage.car ADD COLUMN tire_size varchar(12);

CREATE SCHEMA IF NOT EXISTS parts;

-- Categoría administrable desde el backoffice (padre/hija con parent_code). attribute_schema: atributos propios de la
-- categoría (clave, etiquetas es/en, tipo, obligatorio, opciones, mínimo, máximo, unidad, filtrable), validados al
-- publicar. conditions: condiciones permitidas (USADO solo donde no es pieza de seguridad ni consumible).
-- tire_sizing: la categoría usa la medida de llanta (ancho/perfil/rin) además de sus atributos.
-- tive_match: palabras con que se reconoce un defecto de la tarjeta TIVE de esta categoría (códigos «8.» o grupos).
CREATE TABLE parts.category (
    id               uuid          NOT NULL,
    code             varchar(40)   NOT NULL,
    parent_code      varchar(40),
    name_es          varchar(80)   NOT NULL,
    name_en          varchar(80)   NOT NULL,
    icon             varchar(30)   NOT NULL,
    sort_order       integer       NOT NULL DEFAULT 100,
    active           boolean       NOT NULL DEFAULT true,
    installable      boolean       NOT NULL DEFAULT false,
    tire_sizing      boolean       NOT NULL DEFAULT false,
    conditions       jsonb         NOT NULL DEFAULT '["NEW","REFURBISHED"]',
    commission_pct   numeric(5,2),
    attribute_schema jsonb         NOT NULL DEFAULT '[]',
    tive_match       varchar(200),
    version          bigint        NOT NULL DEFAULT 0,
    created_at       timestamptz   NOT NULL,
    created_by       varchar(255)  NOT NULL,
    updated_at       timestamptz   NOT NULL,
    updated_by       varchar(255)  NOT NULL,
    CONSTRAINT category_pkey PRIMARY KEY (id),
    CONSTRAINT category_code_ux UNIQUE (code),
    CONSTRAINT category_code_ck CHECK (code ~ '^[a-z0-9][a-z0-9-]{1,39}$'),
    CONSTRAINT category_parent_ck CHECK (parent_code IS NULL OR parent_code <> code),
    CONSTRAINT category_commission_ck CHECK (commission_pct IS NULL OR (commission_pct >= 0 AND commission_pct <= 50))
);

-- Marca de producto con su logo (opcional) en el almacenamiento público. logo_enabled permite retirarlo sin borrarlo.
CREATE TABLE parts.brand (
    id                uuid          NOT NULL,
    name              varchar(60)   NOT NULL,
    slug              varchar(60)   NOT NULL,
    logo_url          varchar(500),
    logo_content_type varchar(30),
    logo_enabled      boolean       NOT NULL DEFAULT false,
    active            boolean       NOT NULL DEFAULT true,
    sort_order        integer       NOT NULL DEFAULT 100,
    version           bigint        NOT NULL DEFAULT 0,
    created_at        timestamptz   NOT NULL,
    created_by        varchar(255)  NOT NULL,
    updated_at        timestamptz   NOT NULL,
    updated_by        varchar(255)  NOT NULL,
    CONSTRAINT brand_pkey PRIMARY KEY (id),
    CONSTRAINT brand_slug_ux UNIQUE (slug),
    CONSTRAINT brand_logo_ck CHECK (logo_content_type IS NULL OR logo_content_type IN ('image/png', 'image/svg+xml')),
    CONSTRAINT brand_logo_enabled_ck CHECK (NOT logo_enabled OR logo_url IS NOT NULL)
);

-- Tienda aliada. Pide su alta desde el portal (PENDING); el backoffice la aprueba (ACTIVE) o la suspende.
-- commission_pct: porcentaje de toda la tienda (NULL: el de cada categoría); category_commissions: porcentaje por
-- categoría de esta tienda ({"llantas": 5.5}). pay_in_store: la tienda acepta «pagar en la tienda» (por defecto no).
-- bank_account: cuenta IBAN donde Motoria transfiere las liquidaciones.
CREATE TABLE parts.store (
    id                   uuid          NOT NULL,
    name                 varchar(120)  NOT NULL,
    legal_name           varchar(200)  NOT NULL,
    legal_id             varchar(40)   NOT NULL,
    kind                 varchar(12)   NOT NULL,
    province             varchar(40)   NOT NULL,
    canton               varchar(60)   NOT NULL,
    address              varchar(300)  NOT NULL,
    phone                varchar(30)   NOT NULL,
    email                varchar(200)  NOT NULL,
    bank_account         varchar(34),
    status               varchar(12)   NOT NULL,
    commission_pct       numeric(5,2),
    category_commissions jsonb         NOT NULL DEFAULT '{}',
    pay_in_store         boolean       NOT NULL DEFAULT false,
    applicant_id         uuid          NOT NULL,
    approved_by          varchar(255),
    approved_at          timestamptz,
    suspension_reason    varchar(500),
    version              bigint        NOT NULL DEFAULT 0,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(255)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(255)  NOT NULL,
    CONSTRAINT store_pkey PRIMARY KEY (id),
    CONSTRAINT store_status_ck CHECK (status IN ('PENDING', 'ACTIVE', 'SUSPENDED')),
    CONSTRAINT store_kind_ck CHECK (kind IN ('TIRES', 'PARTS', 'ACCESSORIES', 'AUDIO', 'MIXED')),
    CONSTRAINT store_commission_ck CHECK (commission_pct IS NULL OR (commission_pct >= 0 AND commission_pct <= 50))
);
CREATE INDEX store_status_ix ON parts.store (status, province);
CREATE INDEX store_applicant_ix ON parts.store (applicant_id);

-- Personas que atienden una tienda (también necesitan el rol STORE en Keycloak). Una persona, una tienda.
CREATE TABLE parts.store_operator (
    store_id   uuid        NOT NULL,
    user_id    uuid        NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT store_operator_pkey PRIMARY KEY (store_id, user_id),
    CONSTRAINT store_operator_user_ux UNIQUE (user_id),
    CONSTRAINT store_operator_store_fk FOREIGN KEY (store_id) REFERENCES parts.store (id)
);

-- Producto (oferta) de una tienda. Precios en colones (CRC) sin decimales: price por unidad, install_price por unidad
-- instalada en la tienda, alignment_price por carro (solo llantas), shipping_price por envío. attributes: valores de los
-- atributos de su categoría. compat: lista de {make, model, from, to} del catálogo de vehículos (FK lógica); universal
-- = sirve en cualquier carro. photos: URLs públicas. sponsored_from/until: destacado pagado (backoffice).
CREATE TABLE parts.offer (
    id               uuid          NOT NULL,
    store_id         uuid          NOT NULL,
    category         varchar(40)   NOT NULL,
    status           varchar(10)   NOT NULL,
    condition        varchar(12)   NOT NULL,
    brand_id         uuid,
    line             varchar(80)   NOT NULL,
    sku              varchar(40),
    tire_width       integer,
    tire_profile     integer,
    tire_rim         integer,
    tire_load_index  integer,
    tire_speed_index varchar(2),
    tire_usage       varchar(2),
    tire_dot_year    integer,
    attributes       jsonb         NOT NULL DEFAULT '{}',
    universal        boolean       NOT NULL DEFAULT false,
    compat           jsonb         NOT NULL DEFAULT '[]',
    photos           jsonb         NOT NULL DEFAULT '[]',
    warranty_months  integer,
    price            numeric(12,0) NOT NULL,
    currency         varchar(3)    NOT NULL DEFAULT 'CRC',
    stock            integer       NOT NULL,
    install_at_store boolean       NOT NULL,
    pickup           boolean       NOT NULL,
    shipping         boolean       NOT NULL,
    install_price    numeric(12,0) NOT NULL DEFAULT 0,
    alignment_price  numeric(12,0) NOT NULL DEFAULT 0,
    shipping_price   numeric(12,0),
    province         varchar(40)   NOT NULL,
    canton           varchar(60)   NOT NULL,
    description      varchar(1000),
    moderation_note  varchar(500),
    sponsored_from   date,
    sponsored_until  date,
    version          bigint        NOT NULL DEFAULT 0,
    created_at       timestamptz   NOT NULL,
    created_by       varchar(255)  NOT NULL,
    updated_at       timestamptz   NOT NULL,
    updated_by       varchar(255)  NOT NULL,
    CONSTRAINT offer_pkey PRIMARY KEY (id),
    CONSTRAINT offer_store_fk FOREIGN KEY (store_id) REFERENCES parts.store (id),
    CONSTRAINT offer_brand_fk FOREIGN KEY (brand_id) REFERENCES parts.brand (id),
    CONSTRAINT offer_status_ck CHECK (status IN ('ACTIVE', 'PAUSED', 'BLOCKED')),
    CONSTRAINT offer_condition_ck CHECK (condition IN ('NEW', 'REFURBISHED', 'USED')),
    CONSTRAINT offer_tire_ck CHECK ((tire_width IS NULL) = (tire_rim IS NULL) AND (tire_width IS NULL) = (tire_profile IS NULL)),
    CONSTRAINT offer_usage_ck CHECK (tire_usage IS NULL OR tire_usage IN ('HT', 'AT', 'MT')),
    CONSTRAINT offer_price_ck CHECK (price > 0 AND stock >= 0 AND install_price >= 0 AND alignment_price >= 0
        AND (shipping_price IS NULL OR shipping_price >= 0)),
    CONSTRAINT offer_delivery_ck CHECK (install_at_store OR pickup OR shipping),
    CONSTRAINT offer_refurbished_ck CHECK (condition <> 'REFURBISHED' OR warranty_months > 0),
    CONSTRAINT offer_sponsor_ck CHECK ((sponsored_from IS NULL) = (sponsored_until IS NULL)
        AND (sponsored_from IS NULL OR sponsored_from <= sponsored_until)),
    CONSTRAINT offer_moderation_ck CHECK (status <> 'BLOCKED' OR moderation_note IS NOT NULL)
);
CREATE INDEX offer_category_ix ON parts.offer (category, status);
CREATE INDEX offer_tire_size_ix ON parts.offer (tire_width, tire_profile, tire_rim, status) WHERE tire_width IS NOT NULL;
CREATE INDEX offer_store_ix ON parts.offer (store_id, status);
CREATE UNIQUE INDEX offer_store_sku_ux ON parts.offer (store_id, sku) WHERE sku IS NOT NULL;

-- Pedido del comprador a una tienda (un pedido por tienda; varios productos). Los precios quedan fijados al pedir.
-- ONLINE: PENDING_PAYMENT → PAID → CONFIRMED → DELIVERED → COMPLETED (al cerrar la ventana de devolución);
-- IN_STORE (si la tienda lo acepta): RESERVED → CONFIRMED → DELIVERED → COMPLETED. Salidas: EXPIRED (sin pago),
-- REJECTED / CANCELLED (con reembolso si estaba pagado), RETURNED (devolución aceptada) y REFUNDED (reembolso del
-- backoffice después de completado). charge_id: cobro del módulo de pagos.
CREATE TABLE parts.purchase_order (
    id                uuid          NOT NULL,
    code              varchar(12)   NOT NULL,
    store_id          uuid          NOT NULL,
    buyer_id          uuid          NOT NULL,
    status            varchar(16)   NOT NULL,
    payment_mode      varchar(10)   NOT NULL,
    charge_id         uuid,
    delivery          varchar(16)   NOT NULL,
    workshop_id       uuid,
    workshop_name     varchar(200),
    preferred_date    date          NOT NULL,
    products_total    numeric(14,0) NOT NULL,
    services_total    numeric(14,0) NOT NULL,
    shipping_total    numeric(14,0) NOT NULL,
    total             numeric(14,0) NOT NULL,
    currency          varchar(3)    NOT NULL DEFAULT 'CRC',
    garage_car_id     uuid,
    buyer_note        varchar(500),
    store_note        varchar(500),
    reason            varchar(500),
    return_reason     varchar(500),
    refund_requested  boolean       NOT NULL DEFAULT false,
    paid_at           timestamptz,
    confirm_by        timestamptz,
    confirmed_at      timestamptz,
    delivered_at      timestamptz,
    return_until      timestamptz,
    return_requested_at timestamptz,
    completed_at      timestamptz,
    closed_at         timestamptz,
    version           bigint        NOT NULL DEFAULT 0,
    created_at        timestamptz   NOT NULL,
    created_by        varchar(255)  NOT NULL,
    updated_at        timestamptz   NOT NULL,
    updated_by        varchar(255)  NOT NULL,
    CONSTRAINT purchase_order_pkey PRIMARY KEY (id),
    CONSTRAINT purchase_order_code_ux UNIQUE (code),
    CONSTRAINT purchase_order_store_fk FOREIGN KEY (store_id) REFERENCES parts.store (id),
    CONSTRAINT purchase_order_status_ck CHECK (status IN ('PENDING_PAYMENT', 'PAID', 'RESERVED', 'CONFIRMED',
        'DELIVERED', 'COMPLETED', 'EXPIRED', 'REJECTED', 'CANCELLED', 'RETURNED', 'REFUNDED')),
    CONSTRAINT purchase_order_delivery_ck CHECK (delivery IN ('STORE_INSTALL', 'PICKUP', 'SHIPPING', 'PARTNER_WORKSHOP')),
    CONSTRAINT purchase_order_workshop_ck CHECK (delivery <> 'PARTNER_WORKSHOP' OR workshop_id IS NOT NULL),
    CONSTRAINT purchase_order_payment_ck CHECK (payment_mode IN ('IN_STORE', 'ONLINE')),
    CONSTRAINT purchase_order_charge_ck CHECK (payment_mode <> 'ONLINE' OR charge_id IS NOT NULL OR status = 'PENDING_PAYMENT'),
    CONSTRAINT purchase_order_total_ck CHECK (total > 0)
);
CREATE INDEX purchase_order_buyer_ix ON parts.purchase_order (buyer_id, created_at DESC);
CREATE INDEX purchase_order_store_ix ON parts.purchase_order (store_id, status, created_at DESC);
CREATE INDEX purchase_order_due_ix ON parts.purchase_order (status, confirm_by, return_until);

-- Producto de un pedido, con los precios fijados al pedir. install: instalación en la tienda de esa línea.
CREATE TABLE parts.purchase_order_item (
    id              uuid          NOT NULL,
    order_id        uuid          NOT NULL,
    offer_id        uuid          NOT NULL,
    category        varchar(40)   NOT NULL,
    title           varchar(200)  NOT NULL,
    condition       varchar(12)   NOT NULL,
    quantity        integer       NOT NULL,
    unit_price      numeric(12,0) NOT NULL,
    install         boolean       NOT NULL,
    install_price   numeric(12,0) NOT NULL,
    alignment       boolean       NOT NULL,
    alignment_price numeric(12,0) NOT NULL,
    line_products   numeric(14,0) NOT NULL,
    line_services   numeric(14,0) NOT NULL,
    position        integer       NOT NULL,
    CONSTRAINT purchase_order_item_pkey PRIMARY KEY (id),
    CONSTRAINT purchase_order_item_order_fk FOREIGN KEY (order_id) REFERENCES parts.purchase_order (id),
    CONSTRAINT purchase_order_item_offer_fk FOREIGN KEY (offer_id) REFERENCES parts.offer (id),
    CONSTRAINT purchase_order_item_quantity_ck CHECK (quantity BETWEEN 1 AND 20)
);
CREATE INDEX purchase_order_item_order_ix ON parts.purchase_order_item (order_id);
CREATE INDEX purchase_order_item_offer_ix ON parts.purchase_order_item (offer_id);

-- Movimientos de la cuenta de una tienda: SALE (+ lo cobrado en línea), COMMISSION (− comisión de Motoria),
-- REFUND (− reembolso de un pedido ya completado) y COMMISSION_REVERSAL (+ comisión devuelta). Uno por pedido y tipo.
-- Pertenecen a la liquidación del periodo en que se causaron; si ese periodo ya está cerrado, pasan al siguiente.
CREATE TABLE parts.ledger_entry (
    id             uuid          NOT NULL,
    store_id       uuid          NOT NULL,
    order_id       uuid          NOT NULL,
    kind           varchar(20)   NOT NULL,
    base_amount    numeric(14,0) NOT NULL,
    rate_pct       numeric(5,2),
    amount         numeric(14,2) NOT NULL,
    currency       varchar(3)    NOT NULL DEFAULT 'CRC',
    accrued_at     timestamptz   NOT NULL,
    settlement_id  uuid,
    version        bigint        NOT NULL DEFAULT 0,
    created_at     timestamptz   NOT NULL,
    created_by     varchar(255)  NOT NULL,
    updated_at     timestamptz   NOT NULL,
    updated_by     varchar(255)  NOT NULL,
    CONSTRAINT ledger_entry_pkey PRIMARY KEY (id),
    CONSTRAINT ledger_entry_order_kind_ux UNIQUE (order_id, kind),
    CONSTRAINT ledger_entry_order_fk FOREIGN KEY (order_id) REFERENCES parts.purchase_order (id),
    CONSTRAINT ledger_entry_kind_ck CHECK (kind IN ('SALE', 'COMMISSION', 'REFUND', 'COMMISSION_REVERSAL'))
);
CREATE INDEX ledger_entry_unsettled_ix ON parts.ledger_entry (store_id, accrued_at) WHERE settlement_id IS NULL;

-- Liquidación de una tienda por periodo (quincena «2026-11-1» / «2026-11-2», o mes «2026-11»): pago a la tienda =
-- ventas − comisión − reembolsos. El backoffice la cierra registrando la transferencia (referencia y fecha).
-- net_amount negativo: la tienda le debe a Motoria (comisiones de pedidos pagados en la tienda).
CREATE TABLE parts.settlement (
    id                 uuid          NOT NULL,
    store_id           uuid          NOT NULL,
    period             varchar(10)   NOT NULL,
    status             varchar(12)   NOT NULL,
    currency           varchar(3)    NOT NULL,
    sales_total        numeric(16,2) NOT NULL,
    commission_total   numeric(16,2) NOT NULL,
    refunds_total      numeric(16,2) NOT NULL,
    net_amount         numeric(16,2) NOT NULL,
    line_count         integer       NOT NULL,
    generated_at       timestamptz   NOT NULL,
    paid_at            timestamptz,
    paid_by            varchar(255),
    transfer_reference varchar(80),
    transfer_date      date,
    note               varchar(1000),
    version            bigint        NOT NULL DEFAULT 0,
    created_at         timestamptz   NOT NULL,
    created_by         varchar(255)  NOT NULL,
    updated_at         timestamptz   NOT NULL,
    updated_by         varchar(255)  NOT NULL,
    CONSTRAINT settlement_pkey PRIMARY KEY (id),
    CONSTRAINT settlement_store_period_ux UNIQUE (store_id, period),
    CONSTRAINT settlement_store_fk FOREIGN KEY (store_id) REFERENCES parts.store (id),
    CONSTRAINT settlement_status_ck CHECK (status IN ('ISSUED', 'PAID')),
    CONSTRAINT settlement_paid_ck CHECK (status <> 'PAID' OR (transfer_reference IS NOT NULL AND transfer_date IS NOT NULL))
);

-- Medida de llanta de fábrica por marca, modelo y años (referencia para sugerir la medida de un carro).
CREATE TABLE parts.fitment (
    id         uuid         NOT NULL,
    make       varchar(60)  NOT NULL,
    model      varchar(80)  NOT NULL,
    year_from  integer      NOT NULL,
    year_to    integer      NOT NULL,
    tire_size  varchar(12)  NOT NULL,
    created_at timestamptz  NOT NULL,
    created_by varchar(255) NOT NULL,
    updated_at timestamptz  NOT NULL,
    updated_by varchar(255) NOT NULL,
    CONSTRAINT fitment_pkey PRIMARY KEY (id),
    CONSTRAINT fitment_years_ck CHECK (year_from <= year_to)
);
CREATE INDEX fitment_model_ix ON parts.fitment (make, model);

-- Categorías iniciales (editables desde el backoffice). Comisión por categoría: 6 % llantas, aros y baterías; 8 %
-- aceites y filtros, frenos y luces; 10 % el resto. USADO solo en aros, audio, exterior e interior.
INSERT INTO parts.category (id, code, parent_code, name_es, name_en, icon, sort_order, installable, tire_sizing, conditions,
                            commission_pct, attribute_schema, tive_match, created_at, created_by, updated_at, updated_by)
VALUES
('a7c00000-0000-4000-8000-000000000001', 'llantas', NULL, 'Llantas', 'Tires', 'tire', 10, true, true,
 '["NEW","REFURBISHED"]', 6, '[]', '8.,llanta,neumát,neumat', now(), 'flyway', now(), 'flyway'),
('a7c00000-0000-4000-8000-000000000002', 'aros', NULL, 'Aros (rines)', 'Wheels (rims)', 'wheel', 20, true, false,
 '["NEW","REFURBISHED","USED"]', 6,
 '[{"key":"rimDiameter","labelEs":"Rin","labelEn":"Diameter","type":"INTEGER","required":true,"min":12,"max":24,"unit":"\"","filterable":true},
   {"key":"boltPattern","labelEs":"Patrón de pernos","labelEn":"Bolt pattern","type":"ENUM","required":true,"options":["4x100","4x108","4x114.3","5x100","5x108","5x112","5x114.3","5x120","5x127","5x139.7","6x114.3","6x139.7"],"filterable":true},
   {"key":"rimWidth","labelEs":"Ancho","labelEn":"Width","type":"NUMBER","required":false,"min":4,"max":13,"unit":"\""},
   {"key":"offset","labelEs":"Offset (ET)","labelEn":"Offset (ET)","type":"INTEGER","required":false,"min":-50,"max":60,"unit":"mm"},
   {"key":"material","labelEs":"Material","labelEn":"Material","type":"ENUM","required":false,"options":["ALUMINIO","ACERO"]}]',
 NULL, now(), 'flyway', now(), 'flyway'),
('a7c00000-0000-4000-8000-000000000003', 'baterias', NULL, 'Baterías', 'Batteries', 'battery', 30, true, false,
 '["NEW","REFURBISHED"]', 6,
 '[{"key":"bciGroup","labelEs":"Grupo BCI","labelEn":"BCI group","type":"ENUM","required":true,"options":["24","24F","25","26","27","34","35","35R","42","47","48","49","51","51R","65","94R","NS40","NS60","NS70"],"filterable":true},
   {"key":"cca","labelEs":"CCA","labelEn":"CCA","type":"INTEGER","required":true,"min":200,"max":1500,"unit":"A"},
   {"key":"ah","labelEs":"Capacidad","labelEn":"Capacity","type":"INTEGER","required":false,"min":20,"max":250,"unit":"Ah"},
   {"key":"technology","labelEs":"Tecnología","labelEn":"Technology","type":"ENUM","required":false,"options":["CONVENCIONAL","LIBRE_MANTENIMIENTO","EFB","AGM"],"filterable":true}]',
 NULL, now(), 'flyway', now(), 'flyway'),
('a7c00000-0000-4000-8000-000000000004', 'aceites-filtros', NULL, 'Aceites y filtros', 'Oils and filters', 'oil', 40, false, false,
 '["NEW"]', 8,
 '[{"key":"productType","labelEs":"Tipo","labelEn":"Type","type":"ENUM","required":true,"options":["ACEITE_MOTOR","ACEITE_TRANSMISION","FILTRO_ACEITE","FILTRO_AIRE","FILTRO_CABINA","FILTRO_COMBUSTIBLE","REFRIGERANTE"],"filterable":true},
   {"key":"viscosity","labelEs":"Viscosidad","labelEn":"Viscosity","type":"ENUM","required":false,"options":["0W-16","0W-20","5W-20","5W-30","5W-40","10W-30","10W-40","15W-40","20W-50"],"filterable":true},
   {"key":"standard","labelEs":"Norma","labelEn":"Standard","type":"TEXT","required":false},
   {"key":"liters","labelEs":"Litros","labelEn":"Liters","type":"NUMBER","required":false,"min":0.2,"max":220,"unit":"L"}]',
 NULL, now(), 'flyway', now(), 'flyway'),
('a7c00000-0000-4000-8000-000000000005', 'frenos', NULL, 'Frenos', 'Brakes', 'brake', 50, true, false,
 '["NEW","REFURBISHED"]', 8,
 '[{"key":"part","labelEs":"Pieza","labelEn":"Part","type":"ENUM","required":true,"options":["PASTILLAS","DISCOS","ZAPATAS","TAMBORES","LIQUIDO"],"filterable":true},
   {"key":"axle","labelEs":"Eje","labelEn":"Axle","type":"ENUM","required":false,"options":["DELANTERO","TRASERO"],"filterable":true},
   {"key":"compound","labelEs":"Compuesto","labelEn":"Compound","type":"ENUM","required":false,"options":["CERAMICA","SEMIMETALICA","ORGANICA"]}]',
 'fren', now(), 'flyway', now(), 'flyway'),
('a7c00000-0000-4000-8000-000000000006', 'luces', NULL, 'Luces y bombillos', 'Lights and bulbs', 'bulb', 60, true, false,
 '["NEW","REFURBISHED"]', 8,
 '[{"key":"bulbType","labelEs":"Tipo de bombillo","labelEn":"Bulb type","type":"ENUM","required":false,"options":["H1","H3","H4","H7","H11","9005","9006","T10","1156","1157","LED","FARO_COMPLETO"],"filterable":true},
   {"key":"technology","labelEs":"Tecnología","labelEn":"Technology","type":"ENUM","required":false,"options":["HALOGENO","LED","XENON"],"filterable":true},
   {"key":"position","labelEs":"Posición","labelEn":"Position","type":"ENUM","required":false,"options":["DELANTERA","TRASERA","NEBLINERA","INTERIOR"]}]',
 'alumbr,luces,luz,señaliz,senaliz,faro', now(), 'flyway', now(), 'flyway'),
('a7c00000-0000-4000-8000-000000000007', 'audio', NULL, 'Audio y multimedia', 'Audio and multimedia', 'audio', 70, true, false,
 '["NEW","REFURBISHED","USED"]', 10,
 '[{"key":"device","labelEs":"Equipo","labelEn":"Device","type":"ENUM","required":true,"options":["RADIO","PARLANTES","SUBWOOFER","AMPLIFICADOR","PANTALLA"],"filterable":true},
   {"key":"carplay","labelEs":"Apple CarPlay / Android Auto","labelEn":"Apple CarPlay / Android Auto","type":"BOOLEAN","required":false,"filterable":true},
   {"key":"watts","labelEs":"Potencia","labelEn":"Power","type":"INTEGER","required":false,"min":1,"max":10000,"unit":"W"},
   {"key":"din","labelEs":"Tamaño","labelEn":"Size","type":"ENUM","required":false,"options":["1DIN","2DIN","9_PULGADAS","10_PULGADAS"]}]',
 NULL, now(), 'flyway', now(), 'flyway'),
('a7c00000-0000-4000-8000-000000000008', 'seguridad', NULL, 'Seguridad', 'Security', 'shield', 80, true, false,
 '["NEW","REFURBISHED"]', 10,
 '[{"key":"device","labelEs":"Equipo","labelEn":"Device","type":"ENUM","required":true,"options":["ALARMA","CAMARA","SENSOR_RETROCESO","GPS","INMOVILIZADOR"],"filterable":true},
   {"key":"subscription","labelEs":"Requiere suscripción","labelEn":"Requires subscription","type":"BOOLEAN","required":false}]',
 NULL, now(), 'flyway', now(), 'flyway'),
('a7c00000-0000-4000-8000-000000000009', 'exterior', NULL, 'Exterior', 'Exterior', 'car', 90, true, false,
 '["NEW","REFURBISHED","USED"]', 10,
 '[{"key":"accessory","labelEs":"Accesorio","labelEn":"Accessory","type":"ENUM","required":true,"options":["RACK","BUMPER","ESTRIBOS","CUBRE_CAJON","POLARIZADO","TAPICERIA_EXTERIOR"],"filterable":true},
   {"key":"material","labelEs":"Material","labelEn":"Material","type":"TEXT","required":false}]',
 NULL, now(), 'flyway', now(), 'flyway'),
('a7c00000-0000-4000-8000-000000000010', 'interior', NULL, 'Interior', 'Interior', 'seat', 100, false, false,
 '["NEW","REFURBISHED","USED"]', 10,
 '[{"key":"accessory","labelEs":"Accesorio","labelEn":"Accessory","type":"ENUM","required":true,"options":["FUNDAS","ALFOMBRAS","ORGANIZADOR","PROTECTOR_SOL","CARGADOR"],"filterable":true},
   {"key":"color","labelEs":"Color","labelEn":"Color","type":"TEXT","required":false}]',
 NULL, now(), 'flyway', now(), 'flyway'),
('a7c00000-0000-4000-8000-000000000011', 'limpieza', NULL, 'Limpieza y cuidado', 'Cleaning and care', 'spray', 110, false, false,
 '["NEW"]', 10,
 '[{"key":"productType","labelEs":"Producto","labelEn":"Product","type":"ENUM","required":true,"options":["SHAMPOO","CERA","CERAMICO","LIMPIADOR_INTERIOR","MICROFIBRA","AMBIENTADOR"],"filterable":true},
   {"key":"volume","labelEs":"Contenido","labelEn":"Volume","type":"INTEGER","required":false,"min":1,"max":20000,"unit":"ml"}]',
 NULL, now(), 'flyway', now(), 'flyway'),
('a7c00000-0000-4000-8000-000000000012', 'frenos-pastillas', 'frenos', 'Pastillas de freno', 'Brake pads', 'brake', 51, true, false,
 '["NEW"]', NULL, '[]', NULL, now(), 'flyway', now(), 'flyway'),
('a7c00000-0000-4000-8000-000000000013', 'frenos-discos', 'frenos', 'Discos de freno', 'Brake discs', 'brake', 52, true, false,
 '["NEW","REFURBISHED"]', NULL, '[]', NULL, now(), 'flyway', now(), 'flyway');
