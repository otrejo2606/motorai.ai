-- add-accesorios-compatibles: «Accesorios para su carro». Perfil de ajuste del vehículo (patrón de pernos, centro,
-- offset, tracción y carrocería por modelo y años), requisitos de compatibilidad de cada oferta (tracción,
-- carrocerías, nota de ajuste), categoría «4x4 y off-road», kits curados por Motoria con descuento y el descuento
-- del kit en los pedidos (lo asume Motoria de su comisión: ver design.md D5).

-- Especificación de aro (y datos de fábrica) por modelo del catálogo y rango de años. make/model: códigos del
-- catálogo de vehículos (MITSUBISHI, MITSUBISHI.MONTERO-SPORT). pcd_mm: diámetro del círculo de pernos.
-- drivetrain y body_type: valores de fábrica (Drivetrain / BodyType del anuncio) cuando el carro no los trae.
CREATE TABLE parts.wheel_spec (
    id             uuid          NOT NULL,
    make           varchar(120)  NOT NULL,
    model          varchar(160)  NOT NULL,
    year_from      integer       NOT NULL,
    year_to        integer       NOT NULL,
    bolt_count     integer       NOT NULL,
    pcd_mm         numeric(5,1)  NOT NULL,
    center_bore_mm numeric(5,1),
    offset_min     integer,
    offset_max     integer,
    drivetrain     varchar(16),
    body_type      varchar(30),
    tire_size      varchar(12),
    version        bigint        NOT NULL DEFAULT 0,
    created_at     timestamptz   NOT NULL,
    created_by     varchar(255)  NOT NULL,
    updated_at     timestamptz   NOT NULL,
    updated_by     varchar(255)  NOT NULL,
    CONSTRAINT wheel_spec_pkey PRIMARY KEY (id),
    CONSTRAINT wheel_spec_years_ck CHECK (year_from <= year_to),
    CONSTRAINT wheel_spec_bolts_ck CHECK (bolt_count BETWEEN 3 AND 10 AND pcd_mm BETWEEN 80 AND 250),
    CONSTRAINT wheel_spec_bore_ck CHECK (center_bore_mm IS NULL OR center_bore_mm BETWEEN 40 AND 200),
    CONSTRAINT wheel_spec_offset_ck CHECK (offset_min IS NULL OR offset_max IS NULL OR offset_min <= offset_max),
    CONSTRAINT wheel_spec_drive_ck CHECK (drivetrain IS NULL OR drivetrain IN ('FWD', 'RWD', 'AWD', 'FOUR_WD', 'FOUR_WD_NO_LOW'))
);
CREATE INDEX wheel_spec_model_ix ON parts.wheel_spec (make, model);

-- Requisitos de compatibilidad de la oferta, además de compat (marca, modelo y años): tracción requerida,
-- carrocerías permitidas (vacío = todas) y una nota de ajuste que el comprador ve («Calza con nivelación de 1"»).
ALTER TABLE parts.offer
    ADD COLUMN required_drive varchar(14),
    ADD COLUMN body_types     jsonb        NOT NULL DEFAULT '[]',
    ADD COLUMN fit_note       varchar(120),
    ADD CONSTRAINT offer_required_drive_ck CHECK (required_drive IS NULL
        OR required_drive IN ('FOUR_BY_FOUR', 'LOW_RANGE', 'AWD_OR_4X4'));

-- Kit curado por Motoria (lo arma el backoffice): ofertas concretas de una o varias tiendas con su cantidad
-- (items: [{"offerId": ..., "quantity": n}]) y un descuento %. Público objetivo opcional: tracción, carrocerías,
-- marca/modelo y años. El precio se calcula en vivo con los precios vigentes de las ofertas.
CREATE TABLE parts.kit (
    id                uuid          NOT NULL,
    name              varchar(80)   NOT NULL,
    description       varchar(300),
    discount_pct      numeric(4,2)  NOT NULL DEFAULT 0,
    active            boolean       NOT NULL DEFAULT true,
    target_drive      varchar(14),
    target_body_types jsonb         NOT NULL DEFAULT '[]',
    target_make       varchar(120),
    target_model      varchar(160),
    year_from         integer,
    year_to           integer,
    items             jsonb         NOT NULL DEFAULT '[]',
    sort_order        integer       NOT NULL DEFAULT 100,
    version           bigint        NOT NULL DEFAULT 0,
    created_at        timestamptz   NOT NULL,
    created_by        varchar(255)  NOT NULL,
    updated_at        timestamptz   NOT NULL,
    updated_by        varchar(255)  NOT NULL,
    CONSTRAINT kit_pkey PRIMARY KEY (id),
    CONSTRAINT kit_discount_ck CHECK (discount_pct >= 0 AND discount_pct <= 25),
    CONSTRAINT kit_drive_ck CHECK (target_drive IS NULL OR target_drive IN ('FOUR_BY_FOUR', 'LOW_RANGE', 'AWD_OR_4X4')),
    CONSTRAINT kit_years_ck CHECK (year_from IS NULL OR year_to IS NULL OR year_from <= year_to)
);

-- Descuento del kit en el pedido: por línea (sobre el precio de los productos, no sobre instalación ni envío) y su
-- total. total = productos + servicios + envío − descuento. La comisión de Motoria del pedido se registra neta del
-- descuento, así la tienda recibe lo mismo que sin kit (Motoria asume el descuento).
ALTER TABLE parts.purchase_order ADD COLUMN discount_total numeric(14,0) NOT NULL DEFAULT 0;
ALTER TABLE parts.purchase_order ADD CONSTRAINT purchase_order_discount_ck CHECK (discount_total >= 0);
-- A kit of several stores is bought in ONE purchase: one order per store, one charge for all (design D5).
ALTER TABLE parts.purchase_order ADD COLUMN purchase_id uuid;
CREATE INDEX purchase_order_purchase_ix ON parts.purchase_order (purchase_id) WHERE purchase_id IS NOT NULL;
ALTER TABLE parts.purchase_order_item
    ADD COLUMN kit_id   uuid,
    ADD COLUMN discount numeric(14,0) NOT NULL DEFAULT 0,
    ADD CONSTRAINT purchase_order_item_discount_ck CHECK (discount >= 0 AND discount <= line_products);

-- Categoría «4x4 y off-road» (snorkel, winche, bumper, barras LED…), editable desde el backoffice.
INSERT INTO parts.category (id, code, parent_code, name_es, name_en, icon, sort_order, installable, tire_sizing, conditions,
                            commission_pct, attribute_schema, tive_match, created_at, created_by, updated_at, updated_by)
VALUES ('a7c00000-0000-4000-8000-000000000014', 'off-road', NULL, '4x4 y off-road', '4x4 and off-road', 'car', 85, true,
        false, '["NEW","REFURBISHED","USED"]', 10,
        '[{"key":"accessory","labelEs":"Accesorio","labelEn":"Accessory","type":"ENUM","required":true,"options":["SNORKEL","WINCHE","BUMPER","BARRA_LED","FAROS_AUXILIARES","ESTRIBOS","PROTECTOR_CARTER","SUSPENSION","RACK_TECHO","RECUPERACION"],"filterable":true},
          {"key":"material","labelEs":"Material","labelEn":"Material","type":"TEXT","required":false}]',
        NULL, now(), 'flyway', now(), 'flyway')
ON CONFLICT (code) DO NOTHING;

-- Aros: el centro (center bore) completa los datos con que el motor de compatibilidad compara el aro con el carro
-- (diámetro, ancho, patrón de pernos, offset y centro). Se agrega al esquema vigente sin pisar cambios del backoffice.
UPDATE parts.category
   SET attribute_schema = attribute_schema
       || '[{"key":"centerBore","labelEs":"Centro (center bore)","labelEn":"Center bore","type":"NUMBER","required":false,"min":40,"max":200,"unit":"mm"}]'::jsonb,
       updated_at = now(), updated_by = 'flyway'
 WHERE code = 'aros' AND NOT attribute_schema @> '[{"key":"centerBore"}]'::jsonb;
