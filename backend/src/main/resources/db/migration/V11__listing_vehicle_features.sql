-- V11: equipamiento, estado declarado y ficha tecnica del vehiculo, declarados por el vendedor (add-caracteristicas-vehiculo).
-- F1 reservo V1 a V19 (design D2 de add-mvp-placa-publicacion); V10 es la validacion del angulo de las fotos; F2 usa V20 a V39.
-- Las columnas viven en el propio anuncio (listing.listing, que ya tiene created_at, created_by, updated_at y updated_by):
-- son datos 1 a 1 del anuncio, se leen siempre con el, son publicos y siguen sus reglas de edicion (solo en DRAFT).
-- Todo es declarado por el vendedor y no verificado; NULL significa "no declarado".
-- La coherencia entre columnas (bloque comercial, bloque electrico, toggles que dependen de otros datos) la valida la
-- aplicacion (ListingEquipmentPolicy) y responde 400; la base solo valida catalogos y rangos, como V10.

-- Equipamiento: lista de codigos del catalogo cerrado VehicleFeature (jsonb como declared_equipment de V6), sin repetir,
-- en el orden del catalogo. El catalogo vive en el codigo; un codigo retirado se ignora al leer.
-- tax_paid: marchamo (derecho de circulacion) al dia. inspection_current: Revision Tecnica Vehicular (RTV) al dia.
ALTER TABLE listing.listing
    ADD COLUMN vehicle_features   jsonb        NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN features_extra     varchar(500),
    ADD COLUMN tax_paid           boolean,
    ADD COLUMN inspection_current boolean,
    ADD CONSTRAINT listing_vehicle_features_array_ck CHECK (jsonb_typeof(vehicle_features) = 'array');

-- Ficha tecnica. Combustible y transmision ya existen (fuel y transmission) y no se repiten.
-- vehicle_usage y vehicle_origin llevan prefijo para no usar las palabras USAGE y ORIGIN como nombre de columna.
ALTER TABLE listing.listing
    ADD COLUMN body_type              varchar(20),
    ADD COLUMN drivetrain             varchar(20),
    ADD COLUMN vehicle_usage          varchar(30),
    ADD COLUMN cargo_body_type        varchar(20),
    ADD COLUMN cargo_capacity_kg      integer,
    ADD COLUMN axles                  integer,
    ADD COLUMN cab_type               varchar(20),
    ADD COLUMN doors                  integer,
    ADD COLUMN seats                  integer,
    ADD COLUMN exterior_color         varchar(20),
    ADD COLUMN interior_color         varchar(20),
    ADD COLUMN engine_displacement_cc integer,
    ADD COLUMN cylinders              integer,
    ADD COLUMN vehicle_origin         varchar(20),
    ADD COLUMN electric_range_km      integer,
    ADD CONSTRAINT listing_body_type_ck CHECK (body_type IS NULL OR body_type IN (
        'SEDAN', 'HATCHBACK', 'SUV', 'CROSSOVER', 'PICKUP', 'COUPE', 'CONVERTIBLE', 'WAGON', 'VAN', 'MINIVAN',
        'MICROBUS', 'TRUCK', 'MOTORCYCLE', 'OTHER')),
    ADD CONSTRAINT listing_drivetrain_ck CHECK (drivetrain IS NULL OR drivetrain IN (
        'FWD', 'RWD', 'AWD', 'FOUR_WD', 'FOUR_WD_NO_LOW')),
    ADD CONSTRAINT listing_vehicle_usage_ck CHECK (vehicle_usage IS NULL OR vehicle_usage IN (
        'PRIVATE', 'COMMERCIAL_LIGHT_CARGO', 'COMMERCIAL_HEAVY_CARGO', 'PASSENGER_TRANSPORT', 'RENTAL')),
    ADD CONSTRAINT listing_cargo_body_type_ck CHECK (cargo_body_type IS NULL OR cargo_body_type IN (
        'OPEN_BED', 'CLOSED_BOX', 'REFRIGERATED', 'INSULATED', 'FLATBED', 'DUMP', 'TANKER', 'TOW', 'CRANE',
        'CHASSIS_CAB', 'NONE')),
    ADD CONSTRAINT listing_cargo_capacity_ck CHECK (cargo_capacity_kg IS NULL OR cargo_capacity_kg BETWEEN 1 AND 60000),
    ADD CONSTRAINT listing_axles_ck CHECK (axles IS NULL OR axles BETWEEN 2 AND 5),
    ADD CONSTRAINT listing_cab_type_ck CHECK (cab_type IS NULL OR cab_type IN ('SINGLE', 'EXTENDED', 'DOUBLE')),
    ADD CONSTRAINT listing_doors_ck CHECK (doors IS NULL OR doors BETWEEN 2 AND 5),
    ADD CONSTRAINT listing_seats_ck CHECK (seats IS NULL OR seats BETWEEN 1 AND 60),
    ADD CONSTRAINT listing_exterior_color_ck CHECK (exterior_color IS NULL OR exterior_color IN (
        'WHITE', 'BLACK', 'SILVER', 'GRAY', 'RED', 'BURGUNDY', 'BLUE', 'LIGHT_BLUE', 'GREEN', 'BEIGE', 'BROWN',
        'YELLOW', 'ORANGE', 'GOLD', 'OTHER')),
    ADD CONSTRAINT listing_interior_color_ck CHECK (interior_color IS NULL OR interior_color IN (
        'BLACK', 'GRAY', 'BEIGE', 'BROWN', 'RED', 'WHITE', 'OTHER')),
    ADD CONSTRAINT listing_engine_displacement_ck CHECK (engine_displacement_cc IS NULL OR engine_displacement_cc BETWEEN 50 AND 16000),
    ADD CONSTRAINT listing_cylinders_ck CHECK (cylinders IS NULL OR cylinders BETWEEN 1 AND 16),
    ADD CONSTRAINT listing_vehicle_origin_ck CHECK (vehicle_origin IS NULL OR vehicle_origin IN ('AGENCY', 'IMPORTED_USED')),
    ADD CONSTRAINT listing_electric_range_ck CHECK (electric_range_km IS NULL OR electric_range_km BETWEEN 1 AND 1500);

-- El equipo de F1 (declared_equipment) se ofrecia con 12 codigos fijos del portal. Los que tienen equivalente en el
-- catalogo nuevo se copian a vehicle_features. Las columnas de auditoria no cambian: es una copia de datos ya
-- declarados, no una edicion del vendedor. El orden del catalogo lo pone la aplicacion al leer y al guardar.
UPDATE listing.listing l
SET vehicle_features = mapped.codes
FROM (
    SELECT src.id, jsonb_agg(DISTINCT m.code) AS codes
    FROM listing.listing src
    CROSS JOIN LATERAL jsonb_array_elements_text(
        CASE WHEN jsonb_typeof(src.declared_equipment) = 'array' THEN src.declared_equipment ELSE '[]'::jsonb END
    ) AS e(value)
    JOIN (VALUES
        ('AIR_CONDITIONING', 'AIR_CONDITIONING'),
        ('POWER_STEERING', 'POWER_STEERING'),
        ('POWER_WINDOWS', 'POWER_WINDOWS'),
        ('ABS', 'ABS_BRAKES'),
        ('AIRBAGS', 'FRONT_AIRBAGS'),
        ('ALLOY_WHEELS', 'ALLOY_WHEELS'),
        ('BACKUP_CAMERA', 'REAR_CAMERA'),
        ('BLUETOOTH', 'BLUETOOTH'),
        ('CRUISE_CONTROL', 'CRUISE_CONTROL'),
        ('LEATHER_SEATS', 'LEATHER_UPHOLSTERY'),
        ('SUNROOF', 'SUNROOF'),
        ('NAVIGATION', 'GPS_NAVIGATION')
    ) AS m(legacy, code) ON m.legacy = e.value
    GROUP BY src.id
) AS mapped
WHERE l.id = mapped.id;

-- declared_equipment queda en desuso: la aplicacion ya no la lee ni la escribe (una sola fuente de equipamiento,
-- design D2). Se conserva como historico, con valor por defecto para que los anuncios nuevos no la necesiten.
ALTER TABLE listing.listing
    ALTER COLUMN declared_equipment SET DEFAULT '[]'::jsonb;
