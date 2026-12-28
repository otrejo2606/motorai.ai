-- V41: add-catalogo-vehiculos (design D1 to D6). Canonical vehicle catalog of Motoria in its own schema catalog, with
-- the SAME tables and the SAME canonical codes as the catalog of OMNIA (V2250 add-omnia-catalogo-vehiculos-iso) and of
-- the NEXUS broker (V200), adapted to the conventions of Motoria:
--   * one schema per module (catalog); FKs only inside the schema, never towards listing or ai;
--   * every table carries created_at, created_by, updated_at and updated_by NOT NULL (AuditableEntity);
--   * CHECK constraints end in _ck; no RLS nor grants (no migration of the repository uses them);
--   * nothing is deleted: a row is retired with active = false;
--   * enumerations in English (source NHTSA_VPIC or MOTORIA; sync run SCHEDULED or MANUAL, RUNNING, OK or ERROR);
--   * the normalization of a name into a code (slug) lives only in Java (VehicleCatalogCodes.slug, identical to the one
--     of OMNIA): there is no SQL function, so this file needs no table of accented letters and stays pure ASCII.
-- Canonical codes (stable; a new name never changes the code):
--   make    upper case without accents, words joined by a hyphen        TOYOTA, MERCEDES-BENZ, LAND-ROVER
--   model   <make>.<normalized model>                                     TOYOTA.COROLLA, FORD.F-150
--   version <model>.<year from>.<normalized version>                      TOYOTA.COROLLA.2024.LE-1-8L-CVT
-- Vehicle types: AUTOMOVIL, MOTOCICLETA, CAMION, AUTOBUS, ESPECIAL (the codes of OMNIA, shown translated in the UI).
-- The initial load of NHTSA vPIC (same content as V2251 of OMNIA) is V42. Existing rows are never rewritten. Pure ASCII.

CREATE SCHEMA IF NOT EXISTS catalog;

-- 1. Manufacturer (group) with its own stable code and the ISO 3166-1 alpha-2 country.
CREATE TABLE catalog.manufacturer (
    code         varchar(40)  NOT NULL,
    name         varchar(160) NOT NULL,
    country_code varchar(2),
    source       varchar(12)  NOT NULL,
    active       boolean      NOT NULL,
    created_at   timestamptz  NOT NULL,
    created_by   varchar(255) NOT NULL,
    updated_at   timestamptz  NOT NULL,
    updated_by   varchar(255) NOT NULL,
    CONSTRAINT manufacturer_pkey PRIMARY KEY (code),
    CONSTRAINT manufacturer_code_ck CHECK (code ~ '^[A-Z0-9]+(-[A-Z0-9]+)*$'),
    CONSTRAINT manufacturer_country_ck CHECK (country_code IS NULL OR country_code ~ '^[A-Z]{2}$'),
    CONSTRAINT manufacturer_source_ck CHECK (source IN ('NHTSA_VPIC', 'MOTORIA'))
);

-- 2. WMI (ISO 3780): 3 characters of the VIN, or 6 for the low volume manufacturers (positions 1 to 3 plus 12 to 14),
--    with the legal manufacturer registered before NHTSA, its country as vPIC publishes it and the vehicle type.
CREATE TABLE catalog.wmi (
    wmi               varchar(6)   NOT NULL,
    manufacturer_code varchar(40)  NOT NULL,
    manufacturer_name varchar(200) NOT NULL,
    country_name      varchar(80),
    vehicle_type      varchar(12)  NOT NULL,
    source            varchar(12)  NOT NULL,
    active            boolean      NOT NULL,
    created_at        timestamptz  NOT NULL,
    created_by        varchar(255) NOT NULL,
    updated_at        timestamptz  NOT NULL,
    updated_by        varchar(255) NOT NULL,
    CONSTRAINT wmi_pkey PRIMARY KEY (wmi),
    CONSTRAINT wmi_manufacturer_fk FOREIGN KEY (manufacturer_code) REFERENCES catalog.manufacturer (code),
    CONSTRAINT wmi_format_ck CHECK (wmi ~ '^[A-HJ-NPR-Z0-9]{3}([A-HJ-NPR-Z0-9]{3})?$'),
    CONSTRAINT wmi_vehicle_type_ck CHECK (vehicle_type IN ('AUTOMOVIL', 'MOTOCICLETA', 'CAMION', 'AUTOBUS', 'ESPECIAL')),
    CONSTRAINT wmi_source_ck CHECK (source IN ('NHTSA_VPIC', 'MOTORIA'))
);
-- Makes of a manufacturer suggested by a VIN (CatalogWmiService): wmi by primary key, then the makes of its manufacturer.
CREATE INDEX ix_catalog_wmi_manufacturer ON catalog.wmi (manufacturer_code);

-- 3. Commercial make; source_ref = MakeId of vPIC.
CREATE TABLE catalog.make (
    code              varchar(40)  NOT NULL,
    name              varchar(80)  NOT NULL,
    manufacturer_code varchar(40),
    vehicle_types     varchar(80)  NOT NULL,
    source            varchar(12)  NOT NULL,
    source_ref        varchar(20),
    active            boolean      NOT NULL,
    created_at        timestamptz  NOT NULL,
    created_by        varchar(255) NOT NULL,
    updated_at        timestamptz  NOT NULL,
    updated_by        varchar(255) NOT NULL,
    CONSTRAINT make_pkey PRIMARY KEY (code),
    CONSTRAINT make_manufacturer_fk FOREIGN KEY (manufacturer_code) REFERENCES catalog.manufacturer (code),
    CONSTRAINT make_code_ck CHECK (code ~ '^[A-Z0-9]+(-[A-Z0-9]+)*$'),
    CONSTRAINT make_vehicle_types_ck CHECK (vehicle_types ~
        '^(AUTOMOVIL|MOTOCICLETA|CAMION|AUTOBUS|ESPECIAL)(,(AUTOMOVIL|MOTOCICLETA|CAMION|AUTOBUS|ESPECIAL))*$'),
    CONSTRAINT make_source_ck CHECK (source IN ('NHTSA_VPIC', 'MOTORIA'))
);
CREATE INDEX ix_catalog_make_manufacturer ON catalog.make (manufacturer_code);
-- Search of a make by its name in lower case (CatalogMakeRepository.search: lower(name) LIKE :text).
CREATE INDEX ix_catalog_make_name ON catalog.make (lower(name));

-- 4. Model of a make with its vehicle type; source_vehicle_type = type of the source (Passenger Car, MPV, Truck...);
--    source_ref = Model_ID of vPIC.
CREATE TABLE catalog.model (
    code                varchar(120) NOT NULL,
    make_code           varchar(40)  NOT NULL,
    name                varchar(120) NOT NULL,
    vehicle_type        varchar(12)  NOT NULL,
    source_vehicle_type varchar(60),
    source              varchar(12)  NOT NULL,
    source_ref          varchar(20),
    active              boolean      NOT NULL,
    created_at          timestamptz  NOT NULL,
    created_by          varchar(255) NOT NULL,
    updated_at          timestamptz  NOT NULL,
    updated_by          varchar(255) NOT NULL,
    CONSTRAINT model_pkey PRIMARY KEY (code),
    CONSTRAINT model_make_fk FOREIGN KEY (make_code) REFERENCES catalog.make (code),
    CONSTRAINT model_code_ck CHECK (code ~ '^[A-Z0-9]+(-[A-Z0-9]+)*[.][A-Z0-9]+(-[A-Z0-9]+)*$'),
    CONSTRAINT model_vehicle_type_ck CHECK (vehicle_type IN ('AUTOMOVIL', 'MOTOCICLETA', 'CAMION', 'AUTOBUS', 'ESPECIAL')),
    CONSTRAINT model_source_ck CHECK (source IN ('NHTSA_VPIC', 'MOTORIA'))
);
-- Dependent list of the models of a make, ordered by name (CatalogModelRepository.listByMake).
CREATE INDEX ix_catalog_model_make ON catalog.model (make_code, name);
-- Search of a model by its name in lower case inside a make (CatalogModelRepository.search).
CREATE INDEX ix_catalog_model_name ON catalog.model (make_code, lower(name));

-- 5. Version (style) of a model by range of years (year_to null = still sold), loaded by an ADMIN (form or CSV).
CREATE TABLE catalog.version (
    code            varchar(160) NOT NULL,
    model_code      varchar(120) NOT NULL,
    name            varchar(120) NOT NULL,
    year_from       integer      NOT NULL,
    year_to         integer,
    body_type       varchar(30),
    fuel_type       varchar(12),
    displacement_cc integer,
    drive_type      varchar(6),
    transmission    varchar(12),
    doors           smallint,
    source          varchar(12)  NOT NULL,
    source_ref      varchar(40),
    active          boolean      NOT NULL,
    created_at      timestamptz  NOT NULL,
    created_by      varchar(255) NOT NULL,
    updated_at      timestamptz  NOT NULL,
    updated_by      varchar(255) NOT NULL,
    CONSTRAINT version_pkey PRIMARY KEY (code),
    CONSTRAINT version_model_fk FOREIGN KEY (model_code) REFERENCES catalog.model (code),
    CONSTRAINT version_code_ck CHECK (code ~
        '^[A-Z0-9]+(-[A-Z0-9]+)*[.][A-Z0-9]+(-[A-Z0-9]+)*[.][0-9]{4}[.][A-Z0-9]+(-[A-Z0-9]+)*$'),
    CONSTRAINT version_years_ck CHECK (year_from BETWEEN 1900 AND 2100 AND (year_to IS NULL OR year_to >= year_from)),
    CONSTRAINT version_fuel_ck CHECK (fuel_type IS NULL OR fuel_type IN ('GASOLINA', 'DIESEL', 'ELECTRICO', 'HIBRIDO',
        'HIBRIDO_PHEV', 'GLP', 'GNC', 'HIDROGENO', 'OTRO')),
    CONSTRAINT version_drive_ck CHECK (drive_type IS NULL OR drive_type IN ('4X2', '4X4', 'AWD', 'FWD', 'RWD')),
    CONSTRAINT version_transmission_ck CHECK (transmission IS NULL OR transmission IN ('MANUAL', 'AUTOMATICA', 'CVT',
        'DCT')),
    CONSTRAINT version_displacement_ck CHECK (displacement_cc IS NULL OR displacement_cc > 0),
    CONSTRAINT version_doors_ck CHECK (doors IS NULL OR doors BETWEEN 0 AND 9),
    CONSTRAINT version_source_ck CHECK (source IN ('NHTSA_VPIC', 'MOTORIA'))
);
-- Dependent list of the versions of a model, filtered by year (CatalogVersionRepository.listByModel).
CREATE INDEX ix_catalog_version_model ON catalog.version (model_code, year_from);

-- 6. Log of each run of the future update from vPIC (port VpicCatalogSourcePort, not implemented: owner gate). Kept
--    for parity with OMNIA so the update can be added without another migration.
CREATE TABLE catalog.sync_run (
    id            uuid          NOT NULL,
    source        varchar(12)   NOT NULL,
    trigger_kind  varchar(10)   NOT NULL,
    status        varchar(10)   NOT NULL,
    makes_checked integer       NOT NULL,
    models_added  integer       NOT NULL,
    wmis_added    integer       NOT NULL,
    detail        varchar(2000),
    started_at    timestamptz   NOT NULL,
    finished_at   timestamptz,
    created_at    timestamptz   NOT NULL,
    created_by    varchar(255)  NOT NULL,
    updated_at    timestamptz   NOT NULL,
    updated_by    varchar(255)  NOT NULL,
    CONSTRAINT sync_run_pkey PRIMARY KEY (id),
    CONSTRAINT sync_run_trigger_ck CHECK (trigger_kind IN ('SCHEDULED', 'MANUAL')),
    CONSTRAINT sync_run_status_ck CHECK (status IN ('RUNNING', 'OK', 'ERROR')),
    CONSTRAINT sync_run_source_ck CHECK (source IN ('NHTSA_VPIC', 'MOTORIA'))
);
CREATE INDEX ix_catalog_sync_run_started ON catalog.sync_run (started_at DESC);

-- 7. Pending names: a make, model or version that arrives from the registry (Credid) or from the seller and does not
--    match the catalog. proposed_code is the code the name would get (VehicleCatalogCodes); raw_text keeps the text as
--    received; parent_code is the make of a model or the model of a version; suggested_code is a hint (the make that
--    the WMI of the VIN points to). An ADMIN decides: APPROVED (created as a new catalog entry, resolved_code = its
--    code), MAPPED (alias of an existing code, resolved_code) or REJECTED. A MAPPED row is also the alias the matching
--    reads next time, so the same text never comes back as pending.
CREATE TABLE catalog.pending (
    id             uuid          NOT NULL,
    level          varchar(10)   NOT NULL,
    proposed_code  varchar(160)  NOT NULL,
    parent_code    varchar(120),
    raw_text       varchar(120)  NOT NULL,
    model_year     integer,
    origin         varchar(10)   NOT NULL,
    suggested_code varchar(160),
    status         varchar(10)   NOT NULL,
    resolved_code  varchar(160),
    decided_by     varchar(255),
    decided_at     timestamptz,
    decision_note  varchar(500),
    created_at     timestamptz   NOT NULL,
    created_by     varchar(255)  NOT NULL,
    updated_at     timestamptz   NOT NULL,
    updated_by     varchar(255)  NOT NULL,
    CONSTRAINT pending_pkey PRIMARY KEY (id),
    CONSTRAINT pending_level_ck CHECK (level IN ('MAKE', 'MODEL', 'VERSION')),
    CONSTRAINT pending_origin_ck CHECK (origin IN ('REGISTRY', 'SELLER')),
    CONSTRAINT pending_status_ck CHECK (status IN ('PENDING', 'APPROVED', 'MAPPED', 'REJECTED')),
    CONSTRAINT pending_parent_ck CHECK ((level = 'MAKE') = (parent_code IS NULL)),
    CONSTRAINT pending_resolved_ck CHECK ((status IN ('APPROVED', 'MAPPED')) = (resolved_code IS NOT NULL)),
    CONSTRAINT pending_decision_ck CHECK ((status = 'PENDING') = (decided_at IS NULL)),
    CONSTRAINT pending_year_ck CHECK (model_year IS NULL OR model_year BETWEEN 1900 AND 2100)
);
-- One row per proposed code and level: a second listing with the same text only adds its usage row.
CREATE UNIQUE INDEX ux_catalog_pending_level_code ON catalog.pending (level, proposed_code);
-- Inbox of the ADMIN (CatalogPendingRepository.page: status = :status ORDER BY created_at, id).
CREATE INDEX ix_catalog_pending_status ON catalog.pending (status, created_at, id);

-- 8. Usage of a pending name: one row per listing that carries it (the count of the inbox). listing_id has no FK: the
--    listing lives in another schema.
CREATE TABLE catalog.pending_listing (
    id         uuid         NOT NULL,
    pending_id uuid         NOT NULL,
    listing_id uuid         NOT NULL,
    created_at timestamptz  NOT NULL,
    created_by varchar(255) NOT NULL,
    updated_at timestamptz  NOT NULL,
    updated_by varchar(255) NOT NULL,
    CONSTRAINT pending_listing_pkey PRIMARY KEY (id),
    CONSTRAINT pending_listing_pending_fk FOREIGN KEY (pending_id) REFERENCES catalog.pending (id)
);
CREATE UNIQUE INDEX ux_catalog_pending_listing ON catalog.pending_listing (pending_id, listing_id);
CREATE INDEX ix_catalog_pending_listing_listing ON catalog.pending_listing (listing_id);

-- 9. Catalog codes of a listing (nullable: existing listings keep null until the matching job or the next edit). No FK:
--    the catalog lives in another schema; the listing module checks the codes through CatalogPort.
ALTER TABLE listing.listing
    ADD COLUMN catalog_make_code    varchar(40),
    ADD COLUMN catalog_model_code   varchar(120),
    ADD COLUMN catalog_version_code varchar(160);

-- Reads by code with the status = 'PUBLISHED' literal: version filter of ListingSearchSql, model and year of the
-- published comparables (ListingMarketSql) and the make. The make and model filters of the search also accept the slug
-- of the text of unmatched listings (design D6), so they read the published listings until every listing has a code.
CREATE INDEX ix_listing_published_catalog_make ON listing.listing (catalog_make_code)
    WHERE status = 'PUBLISHED';
CREATE INDEX ix_listing_published_catalog_model ON listing.listing (catalog_model_code, model_year)
    WHERE status = 'PUBLISHED';
CREATE INDEX ix_listing_published_catalog_version ON listing.listing (catalog_version_code)
    WHERE status = 'PUBLISHED';
-- Sold comparables of the fair price by model code (ListingMarketSql.sold, status = 'SOLD' literal).
CREATE INDEX ix_listing_sold_catalog_model ON listing.listing (catalog_model_code, model_year)
    WHERE status = 'SOLD';
-- Matching job (ListingRepository.listWithoutCatalog: catalog_model_code IS NULL ORDER BY id).
CREATE INDEX ix_listing_catalog_unmatched ON listing.listing (id)
    WHERE catalog_model_code IS NULL;

-- 10. Reference prices of add-comparador-precio chosen from the catalog (nullable: the rows of V40 keep their text).
ALTER TABLE ai.reference_price
    ADD COLUMN catalog_model_code   varchar(120),
    ADD COLUMN catalog_version_code varchar(160);
-- Lookup of the fair price by model code (ReferencePriceRepository.listInForce with a model code), same partial predicate as V40.
CREATE INDEX ix_reference_price_catalog ON ai.reference_price (country_code, catalog_model_code, model_year)
    WHERE active;
