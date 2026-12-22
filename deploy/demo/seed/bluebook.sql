-- add-bluebook: datos FICTICIOS para ver la «Guía de precios» (/guia-de-precios) en el demo local. Idempotente; se carga
-- al final (servicio seed del docker-compose). Nada sale de otro portal ni de un registro real: placas DEMO4xx,
-- vendedores del demo y precios inventados.
--   · Toyota Hilux (2017 a 2019; 8 del 2018, dos en dólares) y Suzuki Vitara (2019 a 2021; 7 del 2020): anuncios
--     ficticios para que la guía tenga muestra de tres modelos (el tercero es el Hyundai Tucson del «Informe Motoria»).
--   · 4 Hyundai Tucson 2019 y 3 Toyota Hilux 2018 ya VENDIDOS en los últimos 90 días: precio de cierre y días publicados.
--   · Instantáneas diarias de mercado de los últimos 150 días (hasta ayer) de esos tres modelos, marcadas demo = true:
--     son la historia de la tendencia. La instantánea de hoy la toma el job real con los anuncios del demo.
BEGIN;

CREATE TEMP TABLE bluebook_demo_car (n int, brand text, model text, body text, yr int, km int, price numeric, cur text, sold_days int, listed_days int) ON COMMIT DROP;
INSERT INTO bluebook_demo_car VALUES
  -- Toyota Hilux publicados.
  (1, 'Toyota', 'Hilux', 'PICKUP', 2018, 128000, 17900000, 'CRC', NULL, 12), (2, 'Toyota', 'Hilux', 'PICKUP', 2018, 142000, 17200000, 'CRC', NULL, 25),
  (3, 'Toyota', 'Hilux', 'PICKUP', 2018, 115000, 18600000, 'CRC', NULL, 8), (4, 'Toyota', 'Hilux', 'PICKUP', 2018, 156000, 16500000, 'CRC', NULL, 40),
  (5, 'Toyota', 'Hilux', 'PICKUP', 2018, 134000, 35500, 'USD', NULL, 18), (6, 'Toyota', 'Hilux', 'PICKUP', 2018, 121000, 18300000, 'CRC', NULL, 5),
  (7, 'Toyota', 'Hilux', 'PICKUP', 2018, 149000, 16900000, 'CRC', NULL, 33), (8, 'Toyota', 'Hilux', 'PICKUP', 2018, 138000, 34200, 'USD', NULL, 21),
  (9, 'Toyota', 'Hilux', 'PICKUP', 2017, 168000, 15800000, 'CRC', NULL, 47), (10, 'Toyota', 'Hilux', 'PICKUP', 2019, 98000, 20400000, 'CRC', NULL, 14),
  (11, 'Toyota', 'Hilux', 'PICKUP', 2019, 109000, 19700000, 'CRC', NULL, 29),
  -- Suzuki Vitara publicados.
  (12, 'Suzuki', 'Vitara', 'SUV', 2020, 62000, 11900000, 'CRC', NULL, 9), (13, 'Suzuki', 'Vitara', 'SUV', 2020, 74000, 11300000, 'CRC', NULL, 22),
  (14, 'Suzuki', 'Vitara', 'SUV', 2020, 55000, 12400000, 'CRC', NULL, 6), (15, 'Suzuki', 'Vitara', 'SUV', 2020, 81000, 10900000, 'CRC', NULL, 38),
  (16, 'Suzuki', 'Vitara', 'SUV', 2020, 68000, 11600000, 'CRC', NULL, 15), (17, 'Suzuki', 'Vitara', 'SUV', 2020, 59000, 12100000, 'CRC', NULL, 27),
  (18, 'Suzuki', 'Vitara', 'SUV', 2020, 77000, 11100000, 'CRC', NULL, 31), (19, 'Suzuki', 'Vitara', 'SUV', 2019, 92000, 10300000, 'CRC', NULL, 44),
  (20, 'Suzuki', 'Vitara', 'SUV', 2021, 43000, 13500000, 'CRC', NULL, 11),
  -- Vendidos en los últimos 90 días (sold_days = hace cuántos días; listed_days = días que estuvieron publicados).
  (21, 'Hyundai', 'Tucson', 'SUV', 2019, 119000, 11100000, 'CRC', 12, 34), (22, 'Hyundai', 'Tucson', 'SUV', 2019, 101000, 11800000, 'CRC', 27, 21),
  (23, 'Hyundai', 'Tucson', 'SUV', 2019, 133000, 10600000, 'CRC', 45, 58), (24, 'Hyundai', 'Tucson', 'SUV', 2019, 111000, 11300000, 'CRC', 70, 40),
  (25, 'Toyota', 'Hilux', 'PICKUP', 2018, 131000, 17500000, 'CRC', 9, 26), (26, 'Toyota', 'Hilux', 'PICKUP', 2018, 144000, 16800000, 'CRC', 38, 49),
  (27, 'Toyota', 'Hilux', 'PICKUP', 2018, 126000, 18000000, 'CRC', 61, 30);

INSERT INTO vehicle.vehicle (id, country_code, plate, status, transfer_blocked, registry_checked_at, requested_by, created_at, created_by, updated_at, updated_by, registry_source)
SELECT md5('bluebook-demo-vehicle-' || c.n)::uuid, 'CR', 'DEMO' || (400 + c.n), 'REGISTRY_VERIFIED', false, now() - interval '100 days',
       '22222222-2222-4222-8222-000000000004', now() - interval '100 days', 'demo-seed', now(), 'demo-seed', 'DOCUMENT'
FROM bluebook_demo_car c
ON CONFLICT DO NOTHING;

INSERT INTO listing.listing (id, title, description, status, category, seller_id, price, price_min, price_max, model_year, mileage, created_at, updated_at, vehicle_id, brand, model, fuel, country_code, currency, province, transmission, trust_level, negotiable, published_at, sold_at, created_by, updated_by, vehicle_features, tax_paid, inspection_current, body_type, drivetrain, vehicle_usage, exterior_color, accepts_trade_in, vehicle_condition, plate_last_digit, certification_rank)
SELECT md5('bluebook-demo-listing-' || c.n)::uuid, c.brand || ' ' || c.model || ' ' || c.yr,
       c.brand || ' ' || c.model || ' ' || c.yr || ', ' || c.km || ' km. Anuncio de demostración (dato ficticio de la «Guía de precios»).',
       CASE WHEN c.sold_days IS NULL THEN 'PUBLISHED' ELSE 'SOLD' END, 'CAR',
       (ARRAY['11111111-1111-4111-8111-000000000001', '22222222-2222-4222-8222-000000000002', '22222222-2222-4222-8222-000000000004'])[1 + c.n % 3]::uuid,
       c.price, c.price, c.price, c.yr, c.km,
       now() - (coalesce(c.sold_days, 0) + c.listed_days) * interval '1 day', now() - coalesce(c.sold_days, 0) * interval '1 day',
       md5('bluebook-demo-vehicle-' || c.n)::uuid, c.brand, c.model, CASE WHEN c.model = 'Hilux' THEN 'DIESEL' ELSE 'GASOLINE' END, 'CR', c.cur,
       (ARRAY['SAN_JOSE', 'HEREDIA', 'ALAJUELA', 'CARTAGO', 'GUANACASTE'])[1 + c.n % 5],
       CASE WHEN c.n % 2 = 0 THEN 'AUTOMATIC' ELSE 'MANUAL' END, 'REGISTRY_VERIFIED', true,
       now() - (coalesce(c.sold_days, 0) + c.listed_days) * interval '1 day',
       CASE WHEN c.sold_days IS NULL THEN NULL ELSE now() - c.sold_days * interval '1 day' END, 'demo-seed', 'demo-seed',
       '["AIR_CONDITIONING", "POWER_WINDOWS", "CENTRAL_LOCKING", "BLUETOOTH", "FRONT_AIRBAGS"]'::jsonb, true, true, c.body,
       CASE WHEN c.model = 'Hilux' THEN 'FOUR_WD' ELSE 'FWD' END, 'PRIVATE', (ARRAY['WHITE', 'GRAY', 'SILVER', 'RED'])[1 + c.n % 4], false, 'GOOD', c.n % 10, 0
FROM bluebook_demo_car c
ON CONFLICT (id) DO NOTHING;

-- Foto de cada anuncio publicado nuevo: reutiliza fotos de ejemplo que el demo ya subió (Open Images, CC BY 2.0).
INSERT INTO listing.listing_photo (id, listing_id, slot, media_id, public_url, created_at, created_by, updated_at, updated_by, angle_status)
SELECT md5('bluebook-demo-photo-' || l.id::text)::uuid, l.id, p.slot, p.media_id, p.public_url, now(), 'demo-seed', now(), 'demo-seed', 'NOT_CHECKED'
FROM listing.listing l
JOIN LATERAL (
    SELECT lp.slot, lp.media_id, lp.public_url
    FROM listing.listing_photo lp
    JOIN listing.listing donor ON donor.id = lp.listing_id
    WHERE donor.created_by = 'demo-seed' AND donor.body_type = 'SUV'
      AND donor.description NOT LIKE '%dato ficticio de la «Guía de precios»%'
    ORDER BY md5(lp.id::text || l.id::text)
    LIMIT 1
) p ON true
WHERE l.created_by = 'demo-seed' AND l.status = 'PUBLISHED'
  AND l.description LIKE '%dato ficticio de la «Guía de precios»%'
  AND NOT EXISTS (SELECT 1 FROM listing.listing_photo x WHERE x.listing_id = l.id)
ON CONFLICT DO NOTHING;

-- Instantáneas de mercado FICTICIAS (demo = true) de los últimos 150 días, hasta ayer. model_year = 0 es todo el modelo.
-- La mediana baja despacio hacia la cifra de hoy (un carro usado pierde valor) con una onda pequeña; determinista.
INSERT INTO bluebook.market_snapshot (id, country_code, snapshot_date, make_key, model_key, brand, model, model_year, category,
    active_count, priced_count, price_median, price_avg, price_p10, price_p90, mileage_median, usd_count, fx_rate, period_days,
    sold_count, closing_price_median, days_listed_median, demo, created_at)
SELECT md5('bluebook-demo-snapshot-' || g.model_key || '-' || g.yr || '-' || d.n)::uuid, 'CR', current_date - d.n, g.make_key, g.model_key,
       g.brand, g.model, g.yr, 'CAR', g.listings + (d.n % 4), g.listings + (d.n % 4),
       m.median, round(m.median * 1.004, -3), round(m.median * 0.91, -3), round(m.median * 1.08, -3),
       g.km - d.n * 35, g.usd, CASE WHEN g.usd > 0 THEN 505.60 END, 90,
       g.sold, CASE WHEN g.sold > 0 THEN round(m.median * 0.985, -3) END, CASE WHEN g.sold > 0 THEN g.days END, true, now()
FROM (VALUES
    ('HYUNDAI', 'HYUNDAI.TUCSON', 'Hyundai', 'Tucson', 0, 11400000, 15, 112000, 2, 4, 37),
    ('HYUNDAI', 'HYUNDAI.TUCSON', 'Hyundai', 'Tucson', 2019, 11450000, 10, 110000, 1, 4, 37),
    ('TOYOTA', 'TOYOTA.HILUX', 'Toyota', 'Hilux', 0, 17900000, 11, 134000, 2, 3, 30),
    ('TOYOTA', 'TOYOTA.HILUX', 'Toyota', 'Hilux', 2018, 17630000, 8, 136000, 2, 3, 30),
    ('SUZUKI', 'SUZUKI.VITARA', 'Suzuki', 'Vitara', 0, 11600000, 9, 68000, 0, 0, NULL),
    ('SUZUKI', 'SUZUKI.VITARA', 'Suzuki', 'Vitara', 2020, 11600000, 7, 68000, 0, 0, NULL)
) AS g(make_key, model_key, brand, model, yr, today_median, listings, km, usd, sold, days)
CROSS JOIN generate_series(1, 150) AS d(n)
CROSS JOIN LATERAL (
    SELECT round((g.today_median * (1 + 0.00032 * d.n + 0.006 * sin(d.n / 9.0)))::numeric, -3) AS median
) m
ON CONFLICT (country_code, make_key, model_key, model_year, category, snapshot_date) DO NOTHING;

COMMIT;
