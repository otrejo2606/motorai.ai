-- add-motos-cuadraciclos: motorcycles and ATVs (cuadraciclos) as listing kinds, with their own photo protocol.

ALTER TABLE listing.listing DROP CONSTRAINT IF EXISTS listing_category_check;
ALTER TABLE listing.listing
    ADD CONSTRAINT listing_category_check CHECK (category IN ('CAR', 'MOTORCYCLE', 'TRUCK', 'VAN', 'ATV'));

ALTER TABLE listing.listing DROP CONSTRAINT IF EXISTS listing_body_type_ck;
ALTER TABLE listing.listing
    ADD CONSTRAINT listing_body_type_ck CHECK (body_type IS NULL OR body_type IN (
        'SEDAN', 'HATCHBACK', 'SUV', 'CROSSOVER', 'PICKUP', 'COUPE', 'CONVERTIBLE', 'WAGON', 'VAN', 'MINIVAN',
        'MICROBUS', 'TRUCK', 'MOTORCYCLE', 'OTHER',
        'SCOOTER', 'NAKED', 'SPORT_BIKE', 'TOURING', 'CRUISER', 'DUAL_SPORT', 'ENDURO', 'QUAD', 'UTV'));

CREATE INDEX IF NOT EXISTS ix_listing_category_published ON listing.listing (category) WHERE status = 'PUBLISHED';

-- The photo protocol depends on the kind of vehicle. Existing slots are the car protocol.
ALTER TABLE media.photo_protocol_slot ADD COLUMN category varchar(20) NOT NULL DEFAULT 'CAR';
ALTER TABLE media.photo_protocol_slot
    ADD CONSTRAINT photo_protocol_slot_category_ck CHECK (category IN ('CAR', 'MOTORCYCLE', 'ATV'));
ALTER TABLE media.photo_protocol_slot DROP CONSTRAINT photo_protocol_slot_country_code_key;
ALTER TABLE media.photo_protocol_slot
    ADD CONSTRAINT photo_protocol_slot_country_category_code_key UNIQUE (country_code, category, code);

-- Same slot codes as cars (the share pages, social posts and the analyst tray already know them), other instructions.
INSERT INTO media.photo_protocol_slot (id, country_code, category, code, required, display_order, instruction_key, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'CR', kind.category, slot.code, slot.required, slot.display_order,
       'photoProtocol.' || lower(kind.category) || '.' || slot.code, now(), 'system', now(), 'system'
FROM (VALUES ('MOTORCYCLE'), ('ATV')) AS kind(category)
CROSS JOIN (VALUES
    ('FRONT',              true,  1),
    ('REAR',               true,  2),
    ('LEFT',               true,  3),
    ('RIGHT',              true,  4),
    ('FRONT_LEFT',         true,  5),
    ('REAR_RIGHT',         false, 6),
    ('DASHBOARD_ODOMETER', true,  7),
    ('ENGINE',             true,  8),
    ('TIRES',              true,  9),
    ('VIN',                true,  10)) AS slot(code, required, display_order)
ON CONFLICT (country_code, category, code) DO NOTHING;
