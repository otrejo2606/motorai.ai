-- V13: busqueda dinamica de anuncios (add-busqueda-dinamica). Condiciones de venta declaradas por el vendedor, digito
-- final de la placa e indices de la busqueda publica.
-- F1 reservo V1 a V19 (design D2 de add-mvp-placa-publicacion); V11 es add-caracteristicas-vehiculo y V12 es
-- add-inscripcion-notarios; F2 usa V20 a V39.
-- Las columnas viven en listing.listing (ya tiene created_at, created_by, updated_at y updated_by): son datos 1 a 1 del
-- anuncio, publicos, y siguen sus reglas de edicion. NULL significa "no declarado". Esta migracion no toca la auditoria
-- ni reescribe filas.

-- accepts_trade_in: "Se recibe vehiculo como parte de pago". vehicle_condition: estado general declarado por el vendedor
-- (catalogo VehicleCondition). plate_last_digit: ultimo digito de la placa (0 a 9), util por la restriccion vehicular;
-- la placa completa nunca se guarda en el anuncio ni se expone en la busqueda.
ALTER TABLE listing.listing
    ADD COLUMN accepts_trade_in  boolean,
    ADD COLUMN vehicle_condition varchar(20),
    ADD COLUMN plate_last_digit  smallint,
    ADD CONSTRAINT listing_vehicle_condition_ck CHECK (vehicle_condition IS NULL OR vehicle_condition IN (
        'EXCELLENT', 'VERY_GOOD', 'GOOD', 'FAIR', 'FOR_REPAIR')),
    ADD CONSTRAINT listing_plate_last_digit_ck CHECK (plate_last_digit IS NULL OR plate_last_digit BETWEEN 0 AND 9);

-- plate_last_digit queda NULL para los anuncios existentes: la placa vive en el esquema vehicle y las migraciones no
-- cruzan esquemas. La rellena la aplicacion por el puerto VehicleRegistryPort: al crear y al actualizar el anuncio, y
-- el job ListingPlateDigitBackfillJob para los anuncios activos que ya existian (design D6).

-- Indices de la busqueda publica (design D3). Todas las consultas de la busqueda y de las facetas filtran por
-- status = 'PUBLISHED', asi que los indices son parciales sobre los anuncios publicados (pocos frente al total).
-- Equipamiento: "debe tener todas" usa vehicle_features @> '[...]'; jsonb_path_ops sirve el operador @>.
CREATE INDEX ix_listing_published_features ON listing.listing
    USING gin (vehicle_features jsonb_path_ops) WHERE status = 'PUBLISHED';
-- Orden por mas recientes (NEWEST: published_at DESC NULLS LAST, id) y por relevancia (RELEVANCE: trust_level DESC
-- y luego el mismo orden). Los NULLS LAST coinciden con ListingSearchSql.orderBy para que el indice sirva el orden.
CREATE INDEX ix_listing_status_published_at ON listing.listing (published_at DESC NULLS LAST, id)
    WHERE status = 'PUBLISHED';
CREATE INDEX ix_listing_published_relevance ON listing.listing (trust_level DESC, published_at DESC NULLS LAST, id)
    WHERE status = 'PUBLISHED';
-- Rangos y ordenes de precio (por moneda: no hay tipo de cambio, design D5), anio y kilometraje. El indice de anio
-- sirve los rangos y YEAR_ASC; YEAR_DESC (DESC NULLS LAST) no lo aprovecha para ordenar, aceptado: los anuncios sin
-- anio van al final y otro indice no compensa con pocos anuncios publicados.
CREATE INDEX ix_listing_published_price ON listing.listing (currency, price) WHERE status = 'PUBLISHED';
CREATE INDEX ix_listing_published_year ON listing.listing (model_year) WHERE status = 'PUBLISHED';
CREATE INDEX ix_listing_published_mileage ON listing.listing (mileage) WHERE status = 'PUBLISHED';
-- Marca y modelo normalizados (la busqueda compara en minusculas) y provincia.
CREATE INDEX ix_listing_published_brand_model ON listing.listing (lower(brand), lower(model)) WHERE status = 'PUBLISHED';
CREATE INDEX ix_listing_published_province ON listing.listing (province) WHERE status = 'PUBLISHED';
