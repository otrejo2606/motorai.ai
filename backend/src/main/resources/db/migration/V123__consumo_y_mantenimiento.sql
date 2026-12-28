-- add-costo-de-uso: «Costo de uso estimado» en la ficha del anuncio.
--   1. Consumo de combustible de referencia por marca, modelo, año y variante (catalog.fuel_economy).
--   2. Servicios de mantenimiento que publican los talleres aliados (categoría MAINTENANCE de «Servicios para su
--      carro»), de donde sale el resumen de precios por servicio.
--   3. Plan de mantenimiento de referencia que carga el ADMIN con su fuente declarada (ai.maintenance_plan).
-- Solo agrega: tablas nuevas, una columna nula y un CHECK más amplio. No reescribe ni borra filas.

-- 1. Consumo de referencia. Los datos NO van en esta migración: los carga la migración repetible
--    db/reference/R__consumo_referencia_epa.sql, generada por backend/scripts/generar_consumo_epa.py a partir del CSV
--    público de la EPA de EE. UU. (fueleconomy.gov). make_code es el código de marca del catálogo
--    (VehicleCatalogCodes.slug); model_key es la clave del modelo sin tokens de tracción, carrocería ni híbrido
--    (FuelEconomyKeys.modelKey: «RAV4 Hybrid AWD» -> RAV4). Los valores usan las listas del catálogo:
--    combustible GASOLINA, DIESEL, ELECTRICO, HIBRIDO, HIBRIDO_PHEV, GNC; transmisión MANUAL, AUTOMATICA, CVT, DCT;
--    tracción FWD, RWD, AWD, 4X4, 4X2. Un eléctrico no tiene km/L y trae kWh/100 km; un híbrido enchufable trae ambos.
--    samples: cuántas variantes idénticas de la fuente se promediaron en la fila.
CREATE TABLE catalog.fuel_economy (
    id              uuid           NOT NULL,
    make_code       varchar(60)    NOT NULL,
    model_key       varchar(80)    NOT NULL,
    model_year      integer        NOT NULL,
    displacement_cc integer,
    fuel_type       varchar(20)    NOT NULL,
    transmission    varchar(12),
    drive_type      varchar(4),
    city_kml        numeric(5, 1),
    highway_kml     numeric(5, 1),
    combined_kml    numeric(5, 1),
    kwh_per_100km   numeric(5, 1),
    samples         integer        NOT NULL DEFAULT 1,
    source          varchar(20)    NOT NULL,
    source_ref      varchar(120)   NOT NULL,
    created_at      timestamptz    NOT NULL DEFAULT now(),
    created_by      varchar(255)   NOT NULL DEFAULT 'system',
    CONSTRAINT fuel_economy_pkey PRIMARY KEY (id),
    CONSTRAINT fuel_economy_year_ck CHECK (model_year BETWEEN 1950 AND 2100),
    CONSTRAINT fuel_economy_fuel_ck CHECK (fuel_type IN ('GASOLINA', 'DIESEL', 'ELECTRICO', 'HIBRIDO', 'HIBRIDO_PHEV',
        'GLP', 'GNC', 'HIDROGENO', 'OTRO')),
    CONSTRAINT fuel_economy_transmission_ck CHECK (transmission IS NULL
        OR transmission IN ('MANUAL', 'AUTOMATICA', 'CVT', 'DCT')),
    CONSTRAINT fuel_economy_drive_ck CHECK (drive_type IS NULL OR drive_type IN ('4X2', '4X4', 'AWD', 'FWD', 'RWD')),
    CONSTRAINT fuel_economy_displacement_ck CHECK (displacement_cc IS NULL OR displacement_cc BETWEEN 100 AND 12000),
    CONSTRAINT fuel_economy_values_ck CHECK ((city_kml IS NULL OR city_kml > 0)
        AND (highway_kml IS NULL OR highway_kml > 0) AND (combined_kml IS NULL OR combined_kml > 0)
        AND (kwh_per_100km IS NULL OR kwh_per_100km > 0)),
    CONSTRAINT fuel_economy_data_ck CHECK (combined_kml IS NOT NULL OR kwh_per_100km IS NOT NULL),
    CONSTRAINT fuel_economy_samples_ck CHECK (samples >= 1)
);

-- Consulta de la ficha (FuelEconomyRepository.candidates): marca + modelo y una ventana de años.
CREATE INDEX ix_fuel_economy_lookup ON catalog.fuel_economy (lower(make_code), lower(model_key), model_year);

-- 2. Mantenimiento en «Servicios para su carro»: los talleres (WORKSHOP) publican servicios de mantenimiento con su
--    precio por tamaño de vehículo. maintenance_kind dice cuál (cambio de aceite, frenos, afinamiento...) y es
--    obligatorio solo en esa categoría: es la clave del resumen «Mantenimiento estimado por servicio».
ALTER TABLE servicios.service ADD COLUMN IF NOT EXISTS maintenance_kind varchar(30);
ALTER TABLE servicios.service DROP CONSTRAINT service_category_ck;
ALTER TABLE servicios.service ADD CONSTRAINT service_category_ck CHECK (category IN ('DETAILING', 'BODY_PAINT',
    'WRAP', 'TINT_PPF', 'INSTALLATION', 'PHOTO_SESSION', 'MAINTENANCE'));
ALTER TABLE servicios.service ADD CONSTRAINT service_maintenance_kind_ck CHECK (
    (category = 'MAINTENANCE') = (maintenance_kind IS NOT NULL)
    AND (maintenance_kind IS NULL OR maintenance_kind IN ('OIL_CHANGE', 'BRAKE_PADS', 'TUNE_UP', 'ALIGNMENT_BALANCE',
        'TRANSMISSION_FLUID', 'COOLANT', 'BATTERY', 'TIMING_BELT', 'AIR_CONDITIONING', 'SCHEDULED_SERVICE')));
CREATE INDEX IF NOT EXISTS ix_service_maintenance ON servicios.service (maintenance_kind)
    WHERE category = 'MAINTENANCE' AND status = 'ACTIVE';

-- 3. Plan de mantenimiento de referencia cargado por un ADMIN con su fuente declarada (como ai.running_cost): un
--    servicio, cada cuántos kilómetros o meses y un rango de costo. Aplica a una marca y modelo (con rango de años
--    opcional) o a un segmento por tamaño (COMPACT, SEDAN, SUV, LARGE, VAN). Una fila no se edita: se da de baja.
CREATE TABLE ai.maintenance_plan (
    id              uuid           NOT NULL,
    country_code    varchar(2)     NOT NULL,
    brand           varchar(80),
    model           varchar(80),
    vehicle_size    varchar(10),
    year_from       integer,
    year_to         integer,
    service_kind    varchar(30)    NOT NULL,
    interval_km     integer,
    interval_months integer,
    cost_min        numeric(18, 2) NOT NULL,
    cost_max        numeric(18, 2) NOT NULL,
    currency        varchar(3)     NOT NULL,
    source_name     varchar(200)   NOT NULL,
    source_date     date           NOT NULL,
    notes           varchar(500),
    active          boolean        NOT NULL,
    deactivated_at  timestamptz,
    deactivated_by  varchar(255),
    created_at      timestamptz    NOT NULL,
    created_by      varchar(255)   NOT NULL,
    updated_at      timestamptz    NOT NULL,
    updated_by      varchar(255)   NOT NULL,
    CONSTRAINT maintenance_plan_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_plan_scope_ck CHECK ((brand IS NOT NULL AND model IS NOT NULL AND vehicle_size IS NULL)
        OR (brand IS NULL AND model IS NULL AND vehicle_size IS NOT NULL)),
    CONSTRAINT maintenance_plan_size_ck CHECK (vehicle_size IS NULL
        OR vehicle_size IN ('COMPACT', 'SEDAN', 'SUV', 'LARGE', 'VAN')),
    CONSTRAINT maintenance_plan_years_ck CHECK ((year_from IS NULL AND year_to IS NULL)
        OR (year_from BETWEEN 1950 AND 2100 AND year_to BETWEEN 1950 AND 2100 AND year_to >= year_from)),
    CONSTRAINT maintenance_plan_kind_ck CHECK (service_kind IN ('OIL_CHANGE', 'BRAKE_PADS', 'TUNE_UP',
        'ALIGNMENT_BALANCE', 'TRANSMISSION_FLUID', 'COOLANT', 'BATTERY', 'TIMING_BELT', 'AIR_CONDITIONING',
        'SCHEDULED_SERVICE')),
    CONSTRAINT maintenance_plan_interval_ck CHECK ((interval_km IS NULL OR interval_km BETWEEN 500 AND 500000)
        AND (interval_months IS NULL OR interval_months BETWEEN 1 AND 240)),
    CONSTRAINT maintenance_plan_cost_ck CHECK (cost_min > 0 AND cost_max >= cost_min AND char_length(currency) = 3),
    CONSTRAINT maintenance_plan_deactivation_ck CHECK (active = (deactivated_at IS NULL))
);

CREATE INDEX ix_maintenance_plan_model ON ai.maintenance_plan (country_code, lower(brand), lower(model))
    WHERE active AND brand IS NOT NULL;
CREATE INDEX ix_maintenance_plan_size ON ai.maintenance_plan (country_code, vehicle_size)
    WHERE active AND vehicle_size IS NOT NULL;
CREATE INDEX ix_maintenance_plan_country ON ai.maintenance_plan (country_code, active);
