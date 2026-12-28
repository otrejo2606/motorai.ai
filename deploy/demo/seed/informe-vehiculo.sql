-- add-informe-vehiculo: datos FICTICIOS para ver el «Informe Motoria», el «kilometraje saludable» y la «Comparación de
-- precios» en el demo local. Idempotente; se carga al final (servicio seed del docker-compose). Nada sale de un registro
-- real: placas DEMO3xx, vendedores del demo, y toda fuente externa va marcada DEMO.
--   · DEMO301 Honda Accord 2003 importado: VIN de EJEMPLO de la documentación de la NHTSA (1HGCM82633A004352), su
--     decodificación y dos retiros de EJEMPLO guardados en la caché con proveedor DEMO (el demo no llama a la NHTSA), y
--     datos opcionales del Registro (traspasos, fecha de inscripción) con fuente DEMO.
--   · DEMO302 Hyundai Tucson 2019: se vendió en Motoria con 148 000 km (inspección: 148 300 km) y hoy se publica con
--     96 000 km: el informe marca la inconsistencia de kilometraje. Sin datos opcionales del Registro («Sin datos»).
--   · DEMO310 a DEMO323: 14 Hyundai Tucson ficticios (9 del 2019; dos en dólares) como comparables.
--   · Tarjeta de revisión técnica (DEKRA) FICTICIA y confirmada en dos de esos comparables, para ver el kilometraje
--     declarado frente a la tarjeta: DEMO311 (declara 104 000 km; la tarjeta de hace seis meses registró 98 500 km:
--     coherente) y DEMO313 (declara 92 000 km; la tarjeta de hace tres meses registró 127 400 km: «Kilometraje por
--     verificar»; el anuncio es de vendedor@motoria.demo). No hay archivo de tarjeta: solo los datos, inventados;
--     ninguna tarjeta real entra al repositorio.
BEGIN;

-- ---------- Vehículos ----------
INSERT INTO vehicle.vehicle (id, country_code, plate, status, transfer_blocked, registry_checked_at, requested_by, created_at, created_by, updated_at, updated_by, registry_source) VALUES
  ('a3010000-0000-4000-8000-000000000301', 'CR', 'DEMO301', 'REGISTRY_VERIFIED', false, now() - interval '5 days', '22222222-2222-4222-8222-000000000002', now() - interval '5 days', 'demo-seed', now(), 'demo-seed', 'DOCUMENT'),
  ('a3010000-0000-4000-8000-000000000302', 'CR', 'DEMO302', 'REGISTRY_VERIFIED', false, now() - interval '8 days', '22222222-2222-4222-8222-000000000003', now() - interval '8 days', 'demo-seed', now(), 'demo-seed', 'DOCUMENT')
ON CONFLICT DO NOTHING;

INSERT INTO vehicle.vehicle (id, country_code, plate, status, transfer_blocked, registry_checked_at, requested_by, created_at, created_by, updated_at, updated_by, registry_source)
SELECT md5('informe-demo-vehicle-' || n)::uuid, 'CR', 'DEMO' || (309 + n), 'REGISTRY_VERIFIED', false, now() - interval '70 days',
       '22222222-2222-4222-8222-000000000004', now() - interval '70 days', 'demo-seed', now(), 'demo-seed', 'DOCUMENT'
FROM generate_series(1, 14) AS n
ON CONFLICT DO NOTHING;

INSERT INTO vehicle.vehicle_attribute (id, vehicle_id, attr_key, attr_value, source, observed_at, created_at, created_by, updated_at, updated_by)
SELECT md5('informe-demo-attr-' || v.plate || a.k)::uuid, v.id, a.k, a.v, 'REGISTRY_DOCUMENT', now() - interval '5 days', now(), 'demo-seed', now(), 'demo-seed'
FROM (VALUES
  ('DEMO301', 'BRAND', 'HONDA'), ('DEMO301', 'MODEL', 'ACCORD'), ('DEMO301', 'YEAR', '2003'), ('DEMO301', 'COLOR', 'GRIS'),
  ('DEMO301', 'VIN', '1HGCM82633A004352'),
  ('DEMO302', 'BRAND', 'HYUNDAI'), ('DEMO302', 'MODEL', 'TUCSON'), ('DEMO302', 'YEAR', '2019'), ('DEMO302', 'COLOR', 'BLANCO')
) AS a(plate, k, v)
JOIN vehicle.vehicle v ON v.country_code = 'CR' AND v.plate = a.plate
ON CONFLICT DO NOTHING;

-- Datos opcionales del Registro, SOLO del DEMO301 y con fuente DEMO. En producción estos datos solo existen si Credid
-- los entrega y se configuran sus nombres de campo (hoy sin confirmar): ver openspec/changes/add-informe-vehiculo.
INSERT INTO vehicle.registry_extra (vehicle_id, extra_key, extra_value, source, observed_at, created_at, created_by, updated_at, updated_by) VALUES
  ('a3010000-0000-4000-8000-000000000301', 'TRANSFER_COUNT', '3', 'DEMO', now() - interval '5 days', now(), 'demo-seed', now(), 'demo-seed'),
  ('a3010000-0000-4000-8000-000000000301', 'REGISTRATION_DATE', '2009-08-14', 'DEMO', now() - interval '5 days', now(), 'demo-seed', now(), 'demo-seed')
ON CONFLICT DO NOTHING;

-- ---------- Anuncios ----------
INSERT INTO listing.listing (id, title, description, status, category, seller_id, price, price_min, price_max, model_year, mileage, created_at, updated_at, vehicle_id, brand, model, fuel, country_code, currency, province, transmission, trust_level, negotiable, published_at, sold_at, previous_price, price_dropped_at, created_by, updated_by, vehicle_features, tax_paid, inspection_current, body_type, drivetrain, vehicle_usage, exterior_color, accepts_trade_in, vehicle_condition, plate_last_digit, certification_level, certification_rank, certified_until) VALUES
  ('b3010000-0000-4000-8000-000000000301', 'Honda Accord 2003', 'Honda Accord 2003 importado de Estados Unidos, 185000 km. Anuncio de demostración del «Informe Motoria»: vehículo, vendedor, VIN y retiros de fábrica son de EJEMPLO.', 'PUBLISHED', 'CAR', '22222222-2222-4222-8222-000000000002', 2650000, 2650000, 2650000, 2003, 185000, now() - interval '5 days', now(), 'a3010000-0000-4000-8000-000000000301', 'Honda', 'Accord', 'GASOLINE', 'CR', 'CRC', 'ALAJUELA', 'AUTOMATIC', 'REGISTRY_VERIFIED', true, now() - interval '5 days', NULL, NULL, NULL, 'demo-seed', 'demo-seed', '["AIR_CONDITIONING", "POWER_WINDOWS", "CENTRAL_LOCKING", "RADIO", "FRONT_AIRBAGS"]'::jsonb, true, true, 'COUPE', 'FWD', 'PRIVATE', 'GRAY', false, 'GOOD', 1, NULL, 0, NULL),
  -- El Tucson DEMO302, vendido hace dos años por otro vendedor con 148 000 km...
  ('b3010000-0000-4000-8000-000000000312', 'Hyundai Tucson 2019', 'Hyundai Tucson 2019, 148000 km. Anuncio de demostración ya vendido (historial del «Informe Motoria»): datos ficticios.', 'SOLD', 'CAR', '22222222-2222-4222-8222-000000000004', 12900000, 12900000, 12900000, 2019, 148000, now() - interval '760 days', now() - interval '700 days', 'a3010000-0000-4000-8000-000000000302', 'Hyundai', 'Tucson', 'GASOLINE', 'CR', 'CRC', 'SAN_JOSE', 'AUTOMATIC', 'REGISTRY_VERIFIED', true, now() - interval '750 days', now() - interval '700 days', NULL, NULL, 'demo-seed', 'demo-seed', '["AIR_CONDITIONING", "POWER_WINDOWS", "CENTRAL_LOCKING", "BLUETOOTH", "FRONT_AIRBAGS"]'::jsonb, true, true, 'SUV', 'FWD', 'PRIVATE', 'WHITE', false, 'GOOD', 2, NULL, 0, NULL),
  -- ...y publicado hoy con 96 000 km, tras una rebaja de precio.
  ('b3010000-0000-4000-8000-000000000302', 'Hyundai Tucson 2019', 'Hyundai Tucson 2019, 96000 km, gasolina. Anuncio de demostración del «Informe Motoria»: el kilometraje declarado es menor que el de su anuncio anterior, a propósito. Datos ficticios.', 'PUBLISHED', 'CAR', '22222222-2222-4222-8222-000000000003', 11500000, 11500000, 11500000, 2019, 96000, now() - interval '20 days', now(), 'a3010000-0000-4000-8000-000000000302', 'Hyundai', 'Tucson', 'GASOLINE', 'CR', 'CRC', 'CARTAGO', 'AUTOMATIC', 'REGISTRY_VERIFIED', true, now() - interval '20 days', NULL, 11900000, now() - interval '6 days', 'demo-seed', 'demo-seed', '["AIR_CONDITIONING", "POWER_WINDOWS", "CENTRAL_LOCKING", "CRUISE_CONTROL", "BLUETOOTH", "FRONT_AIRBAGS", "SIDE_AIRBAGS"]'::jsonb, true, true, 'SUV', 'FWD', 'PRIVATE', 'WHITE', true, 'VERY_GOOD', 2, NULL, 0, NULL)
ON CONFLICT (id) DO NOTHING;

-- Comparables: 14 Hyundai Tucson ficticios. Año, kilometraje, precio y moneda fijos por fila (dos en dólares).
INSERT INTO listing.listing (id, title, description, status, category, seller_id, price, price_min, price_max, model_year, mileage, created_at, updated_at, vehicle_id, brand, model, fuel, country_code, currency, province, transmission, trust_level, negotiable, published_at, created_by, updated_by, vehicle_features, tax_paid, inspection_current, body_type, drivetrain, vehicle_usage, exterior_color, accepts_trade_in, vehicle_condition, plate_last_digit, certification_rank)
SELECT md5('informe-demo-listing-' || c.n)::uuid, 'Hyundai Tucson ' || c.yr,
       'Hyundai Tucson ' || c.yr || ', ' || c.km || ' km. Anuncio de demostración (comparable ficticio de la «Comparación de precios»).',
       'PUBLISHED', 'CAR',
       (ARRAY['11111111-1111-4111-8111-000000000001', '22222222-2222-4222-8222-000000000002', '22222222-2222-4222-8222-000000000004'])[1 + c.n % 3]::uuid,
       c.price, c.price, c.price, c.yr, c.km, now() - (40 + c.n * 6) * interval '1 day', now(),
       md5('informe-demo-vehicle-' || c.n)::uuid, 'Hyundai', 'Tucson', 'GASOLINE', 'CR', c.cur,
       (ARRAY['SAN_JOSE', 'HEREDIA', 'ALAJUELA', 'CARTAGO'])[1 + c.n % 4], 'AUTOMATIC', 'REGISTRY_VERIFIED', true,
       now() - (40 + c.n * 6) * interval '1 day', 'demo-seed', 'demo-seed',
       '["AIR_CONDITIONING", "POWER_WINDOWS", "CENTRAL_LOCKING", "BLUETOOTH", "FRONT_AIRBAGS"]'::jsonb, true, true, 'SUV',
       'FWD', 'PRIVATE', 'GRAY', false, 'GOOD', c.n % 10, 0
FROM (VALUES
  (1, 2019, 118000, 11200000, 'CRC'), (2, 2019, 104000, 11600000, 'CRC'), (3, 2019, 131000, 10700000, 'CRC'),
  (4, 2019, 92000, 12100000, 'CRC'), (5, 2019, 112000, 11400000, 'CRC'), (6, 2019, 125000, 10900000, 'CRC'),
  (7, 2019, 98000, 23500, 'USD'), (8, 2019, 139000, 10400000, 'CRC'), (9, 2019, 108000, 11700000, 'CRC'),
  (10, 2017, 156000, 9300000, 'CRC'), (11, 2018, 134000, 10100000, 'CRC'), (12, 2020, 84000, 13200000, 'CRC'),
  (13, 2021, 61000, 28900, 'USD'), (14, 2018, 147000, 9800000, 'CRC')
) AS c(n, yr, km, price, cur)
ON CONFLICT (id) DO NOTHING;

-- Foto de cada anuncio nuevo: reutiliza fotos de ejemplo que el demo ya subió (Open Images, CC BY 2.0).
INSERT INTO listing.listing_photo (id, listing_id, slot, media_id, public_url, created_at, created_by, updated_at, updated_by, angle_status)
SELECT md5('informe-demo-photo-' || l.id::text)::uuid, l.id, p.slot, p.media_id, p.public_url, now(), 'demo-seed', now(), 'demo-seed', 'NOT_CHECKED'
FROM listing.listing l
JOIN LATERAL (
    SELECT lp.slot, lp.media_id, lp.public_url
    FROM listing.listing_photo lp
    JOIN listing.listing donor ON donor.id = lp.listing_id
    WHERE donor.created_by = 'demo-seed' AND donor.body_type = (CASE WHEN l.brand = 'Honda' THEN 'HATCHBACK' ELSE 'SUV' END)
      AND donor.brand NOT IN ('Hyundai') AND donor.title NOT LIKE 'Honda Accord%'
    ORDER BY md5(lp.id::text || l.id::text)
    LIMIT 1
) p ON true
WHERE l.created_by = 'demo-seed'
  AND (l.id IN ('b3010000-0000-4000-8000-000000000301', 'b3010000-0000-4000-8000-000000000302', 'b3010000-0000-4000-8000-000000000312')
       OR l.description LIKE '%comparable ficticio de la «Comparación de precios»%')
  AND NOT EXISTS (SELECT 1 FROM listing.listing_photo x WHERE x.listing_id = l.id)
ON CONFLICT DO NOTHING;

-- ---------- Inspección del anuncio vendido: odómetro medido de 148 300 km ----------
INSERT INTO inspection.inspection (id, listing_id, vehicle_id, seller_id, country_code, plate, mode, status, declared_mileage, partner_seal, review_reasons, proposed_level, max_level, final_level, reviewer, decided_at, submitted_at, analyzed_at, odometer_km, odometer_source, created_at, created_by, updated_at, updated_by) VALUES
  ('c3010000-0000-4000-8000-000000000312', 'b3010000-0000-4000-8000-000000000312', 'a3010000-0000-4000-8000-000000000302', '22222222-2222-4222-8222-000000000004', 'CR', 'DEMO302', 'REMOTE', 'COMPLETED', 148000, false, '[]', 'AI_INSPECTED', 'AI_INSPECTED', 'AI_INSPECTED', 'demo-seed', now() - interval '745 days', now() - interval '746 days', now() - interval '746 days', 148300, 'ANALYST', now() - interval '748 days', 'demo-seed', now() - interval '745 days', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO inspection.odometer_reading (id, country_code, plate, vehicle_id, inspection_id, reading_km, source, confirmed, observed_at, created_at, created_by, updated_at, updated_by) VALUES
  ('d3010000-0000-4000-8000-000000000312', 'CR', 'DEMO302', 'a3010000-0000-4000-8000-000000000302', 'c3010000-0000-4000-8000-000000000312', 148300, 'ANALYST', true, now() - interval '745 days', now() - interval '745 days', 'demo-seed', now() - interval '745 days', 'demo-seed')
ON CONFLICT DO NOTHING;

-- ---------- Tarjetas de revisión técnica FICTICIAS (confirmadas): kilometraje declarado frente a la tarjeta ----------
-- Solo datos sintéticos, sin archivo (la clave de almacenamiento no apunta a nada) y sin placa, VIN ni número de tarjeta.
INSERT INTO inspection.tive_card (id, listing_id, vehicle_id, seller_id, status, storage_key, file_name, content_type, size_bytes, sha256, source, extracted, confirmed, outcome, inspection_date, valid_until, odometer_km, reviewed_by, reviewed_at, review_note, created_at, created_by, updated_at, updated_by)
SELECT md5('informe-demo-tive-' || c.n)::uuid, l.id, l.vehicle_id, l.seller_id, 'CONFIRMED',
       'demo/tive/informe-demo-' || c.n || '.txt', 'tarjeta-ficticia-demo.txt', 'text/plain', 1, md5('informe-demo-tive-sha-' || c.n) || md5('informe-demo-tive-sha2-' || c.n),
       'RULES', d.data::text, d.data::text, 'FAVORABLE', current_date - c.days_ago,
       (date_trunc('month', current_date - c.days_ago + interval '1 year') + interval '1 month - 1 day')::date, c.km,
       'demo-seed', now() - (c.days_ago - 2) * interval '1 day', 'Tarjeta ficticia del demo', now() - (c.days_ago - 1) * interval '1 day', 'demo-seed', now(), 'demo-seed'
FROM (VALUES (2, 180, 98500, 86200), (4, 90, 127400, 113900)) AS c(n, days_ago, km, previous_km)
JOIN listing.listing l ON l.id = md5('informe-demo-listing-' || c.n)::uuid
CROSS JOIN LATERAL (SELECT jsonb_build_object(
         'brand', 'HYUNDAI', 'style', 'TUCSON', 'modelYear', 2019,
         'previousOdometerKm', c.previous_km, 'odometerKm', c.km,
         'inspectionDate', to_char(current_date - c.days_ago, 'YYYY-MM-DD'),
         'validUntil', to_char(current_date - c.days_ago + interval '1 year', 'YYYY-MM'),
         'defects', '[]'::jsonb, 'measurements', '[]'::jsonb,
         'resultText', 'Favorable', 'serviceType', 'ITV Periódica', 'station', 'DEMO') AS data) d
ON CONFLICT (id) DO NOTHING;

-- El anuncio DEMO313 («Kilometraje por verificar») es de vendedor@motoria.demo: así se puede entrar al demo como
-- vendedor, ver el aviso en «Mis anuncios» y enviar la explicación que luego revisa el backoffice. Antes quedaba a
-- nombre de un vendedor del seed sin cuenta para iniciar sesión y ese flujo no se podía recorrer.
UPDATE listing.listing SET seller_id = '11111111-1111-4111-8111-000000000001'
WHERE id = md5('informe-demo-listing-4')::uuid AND seller_id = '22222222-2222-4222-8222-000000000002';
UPDATE inspection.tive_card SET seller_id = '11111111-1111-4111-8111-000000000001'
WHERE listing_id = md5('informe-demo-listing-4')::uuid AND seller_id = '22222222-2222-4222-8222-000000000002';

-- ---------- VIN de EJEMPLO en la caché, con proveedor DEMO (el demo no consulta la NHTSA) ----------
INSERT INTO vehiclereport.vin_lookup (vin, provider, decode_outcome, decoded, recalls_outcome, recalls, fetched_at, expires_at, created_at, created_by, updated_at, updated_by) VALUES
  ('1HGCM82633A004352', 'DEMO', 'DECODED',
   '{"make":"HONDA","model":"Accord","modelYear":2003,"manufacturer":"AMERICAN HONDA MOTOR CO., INC.","vehicleType":"PASSENGER CAR","bodyClass":"Coupe","trim":"EX-V6","series":null,"plantCountry":"UNITED STATES (USA)","plantCity":"MARYSVILLE","fuelType":"Gasoline","displacementLiters":"3.0","engineCylinders":"6","engineModel":"J30A4","transmission":"Automatic","driveType":null,"doors":"2","notes":null}',
   'FOUND',
   '[{"campaignNumber":"DEMO-0002","reportDate":"2019-03-06","component":"BOLSAS DE AIRE: INFLADOR DEL CONDUCTOR (EJEMPLO)","summary":"Retiro de EJEMPLO del demo de Motoria, no es una campaña real. Ilustra cómo se vería un retiro de fábrica publicado por la NHTSA de Estados Unidos para este modelo y año.","consequence":"Texto de ejemplo: describe el riesgo que el fabricante reportó.","remedy":"Texto de ejemplo: describe la reparación sin costo que ofrece el fabricante en Estados Unidos.","manufacturer":"Fabricante de ejemplo (DEMO)","parkIt":false,"parkOutside":false},{"campaignNumber":"DEMO-0001","reportDate":"2012-10-01","component":"SISTEMA ELÉCTRICO: INTERRUPTOR DE ENCENDIDO (EJEMPLO)","summary":"Segundo retiro de EJEMPLO del demo de Motoria, no es una campaña real.","consequence":"Texto de ejemplo.","remedy":"Texto de ejemplo.","manufacturer":"Fabricante de ejemplo (DEMO)","parkIt":false,"parkOutside":false}]',
   now() - interval '2 days', now() + interval '3650 days', now(), 'demo-seed', now(), 'demo-seed')
ON CONFLICT (vin) DO NOTHING;

-- ---------- Mi Garaje de la compradora de prueba: el Tucson DEMO302, para abrir su informe desde el garaje. Anotar una
-- placa en el garaje no da acceso a los datos del Registro: esa sección queda «No consultado». ----------
INSERT INTO garage.car (id, owner_id, country_code, plate, plate_key, brand, model, model_year, nickname, mileage, version, created_at, created_by, updated_at, updated_by) VALUES
  ('e3010000-0000-4000-8000-000000000301', '11111111-1111-4111-8111-000000000002', 'CR', 'DEMO302', 'DEMO302', 'Hyundai', 'Tucson', 2019, 'Tucson que quiero comprar', 96000, 0, now(), 'demo-seed', now(), 'demo-seed')
ON CONFLICT DO NOTHING;
COMMIT;
