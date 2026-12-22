-- add-logos-marcas: logo de cada marca del catalogo, para identificar los vehiculos en el portal.
-- El archivo vive en el bucket publico de medios (logo_key); el ADMIN puede retirarlo sin borrar nada con logo_enabled.
-- Nada de esto da a entender alianza ni respaldo de la marca: el portal solo muestra el logo junto a su nombre.
ALTER TABLE catalog.make
    ADD COLUMN logo_key          varchar(200),
    ADD COLUMN logo_content_type varchar(40),
    ADD COLUMN logo_enabled      boolean NOT NULL DEFAULT false,
    ADD COLUMN logo_updated_at   timestamptz;

ALTER TABLE catalog.make
    ADD CONSTRAINT make_logo_type_ck
        CHECK (logo_content_type IS NULL OR logo_content_type IN ('image/svg+xml', 'image/png', 'image/webp')),
    ADD CONSTRAINT make_logo_complete_ck
        CHECK ((logo_key IS NULL) = (logo_content_type IS NULL)),
    ADD CONSTRAINT make_logo_enabled_ck
        CHECK (NOT logo_enabled OR logo_key IS NOT NULL);
