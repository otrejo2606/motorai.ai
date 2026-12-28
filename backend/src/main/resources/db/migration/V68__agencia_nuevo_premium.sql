-- add-atajos-agencia-premium: quién vende (particular o agencia) y la marca Nuevo / Usado de los anuncios de agencia.
-- Los anuncios existentes son de particulares y usados. Las agencias que ya importaron con su CSV quedan como
-- particulares hasta que editen o vuelvan a importar: el rol vive en Keycloak, no en la base.
ALTER TABLE listing.listing
    ADD COLUMN seller_kind varchar(10) NOT NULL DEFAULT 'PRIVATE',
    ADD COLUMN stock       varchar(10) NOT NULL DEFAULT 'USED',
    ADD CONSTRAINT listing_seller_kind_ck CHECK (seller_kind IN ('PRIVATE', 'DEALER')),
    ADD CONSTRAINT listing_stock_ck CHECK (stock IN ('NEW', 'USED')),
    -- Solo una agencia publica un vehículo nuevo.
    ADD CONSTRAINT listing_new_dealer_ck CHECK (stock = 'USED' OR seller_kind = 'DEALER');

CREATE INDEX ix_listing_dealer_stock_published ON listing.listing (seller_kind, stock)
    WHERE status = 'PUBLISHED' AND seller_kind = 'DEALER';
