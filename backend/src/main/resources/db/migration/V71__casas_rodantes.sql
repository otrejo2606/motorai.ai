-- add-casas-rodantes: RVs (casas rodantes: motorhomes, camper vans and towed caravans) as a listing kind, with their own
-- photo protocol.

ALTER TABLE listing.listing DROP CONSTRAINT IF EXISTS listing_category_check;
ALTER TABLE listing.listing
    ADD CONSTRAINT listing_category_check CHECK (category IN ('CAR', 'MOTORCYCLE', 'TRUCK', 'VAN', 'ATV', 'RV'));

ALTER TABLE listing.listing DROP CONSTRAINT IF EXISTS listing_body_type_ck;
ALTER TABLE listing.listing
    ADD CONSTRAINT listing_body_type_ck CHECK (body_type IS NULL OR body_type IN (
        'SEDAN', 'HATCHBACK', 'SUV', 'CROSSOVER', 'PICKUP', 'COUPE', 'CONVERTIBLE', 'WAGON', 'VAN', 'MINIVAN',
        'MICROBUS', 'TRUCK', 'MOTORCYCLE', 'OTHER',
        'SCOOTER', 'NAKED', 'SPORT_BIKE', 'TOURING', 'CRUISER', 'DUAL_SPORT', 'ENDURO', 'QUAD', 'UTV',
        'MOTORHOME', 'CAMPER_VAN', 'CARAVAN'));

ALTER TABLE media.photo_protocol_slot DROP CONSTRAINT IF EXISTS photo_protocol_slot_category_ck;
ALTER TABLE media.photo_protocol_slot
    ADD CONSTRAINT photo_protocol_slot_category_ck CHECK (category IN ('CAR', 'MOTORCYCLE', 'ATV', 'RV'));

-- Same slot codes as cars (the share pages, social posts and the analyst tray already know them), other instructions.
-- INTERIOR_FRONT is the cab or the lounge and INTERIOR_REAR the bed, kitchen or bathroom. A towed caravan has no
-- odometer nor engine, so those two are optional.
INSERT INTO media.photo_protocol_slot (id, country_code, category, code, required, display_order, instruction_key, created_at, created_by, updated_at, updated_by)
SELECT gen_random_uuid(), 'CR', 'RV', slot.code, slot.required, slot.display_order,
       'photoProtocol.rv.' || slot.code, now(), 'system', now(), 'system'
FROM (VALUES
    ('FRONT',              true,  1),
    ('REAR',               true,  2),
    ('LEFT',               true,  3),
    ('RIGHT',              true,  4),
    ('FRONT_LEFT',         true,  5),
    ('REAR_RIGHT',         false, 6),
    ('INTERIOR_FRONT',     true,  7),
    ('INTERIOR_REAR',      true,  8),
    ('DASHBOARD_ODOMETER', false, 9),
    ('ENGINE',             false, 10),
    ('TIRES',              true,  11),
    ('VIN',                true,  12)) AS slot(code, required, display_order)
ON CONFLICT (country_code, category, code) DO NOTHING;
