-- V21: source of a registry discrepancy (F2 design D3). PHOTO_OBSERVED rows come from an inspection (VIN or color
-- read in the photos); declared_value holds the observed value. Existing rows (none are created in F1) get
-- SELLER_DECLARED through a constant column default (no table rewrite since PostgreSQL 11, no row update); the default is
-- dropped right after, so every new row must set its source (RegistryDiscrepancy does). No new table (the audit
-- columns already exist).

ALTER TABLE vehicle.registry_discrepancy
    ADD COLUMN IF NOT EXISTS source        varchar(30) NOT NULL DEFAULT 'SELLER_DECLARED',
    ADD COLUMN IF NOT EXISTS inspection_id uuid;

ALTER TABLE vehicle.registry_discrepancy
    ALTER COLUMN source DROP DEFAULT,
    ADD CONSTRAINT registry_discrepancy_source_ck CHECK (source IN ('SELLER_DECLARED', 'PHOTO_OBSERVED'));

CREATE INDEX IF NOT EXISTS ix_registry_discrepancy_inspection ON vehicle.registry_discrepancy (inspection_id);
