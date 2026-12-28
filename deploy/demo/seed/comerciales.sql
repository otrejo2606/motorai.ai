-- Comerciales y de trabajo: un camión y un microbús publicados para la tarjeta «Comerciales y de trabajo» del inicio
-- (carrocerías TRUCK, MICROBUS, VAN y PICKUP). Todo es ficticio: placas DEMO201/DEMO202, vendedores del demo y sin
-- datos registrales reales. Igual que en el vender del portal, la categoría es CAR y la carrocería distingue el tipo.
-- Sin fotos: la tarjeta y la ficha muestran la ilustración propia de la carrocería. Idempotente.

INSERT INTO vehicle.vehicle (id, country_code, plate, status, transfer_blocked, registry_checked_at, requested_by, created_at, created_by, updated_at, updated_by, registry_source) VALUES
  ('c0000000-0000-4000-8000-000000000011', 'CR', 'DEMO201', 'REGISTRY_VERIFIED', false, now() - interval '4 days', '22222222-2222-4222-8222-000000000003', now() - interval '4 days', 'demo-seed', now(), 'demo-seed', 'DOCUMENT'),
  ('c0000000-0000-4000-8000-000000000012', 'CR', 'DEMO202', 'REGISTRY_VERIFIED', false, now() - interval '7 days', '22222222-2222-4222-8222-000000000002', now() - interval '7 days', 'demo-seed', now(), 'demo-seed', 'DOCUMENT')
ON CONFLICT DO NOTHING;

INSERT INTO listing.listing (id, title, description, status, category, seller_id, price, price_min, price_max, model_year, mileage, created_at, updated_at, vehicle_id, brand, model, fuel, country_code, currency, province, transmission, trust_level, negotiable, published_at, created_by, updated_by, vehicle_features, tax_paid, inspection_current, body_type, drivetrain, vehicle_usage, cargo_body_type, cargo_capacity_kg, axles, cab_type, doors, seats, exterior_color, interior_color, engine_displacement_cc, cylinders, vehicle_origin, accepts_trade_in, vehicle_condition, plate_last_digit) VALUES
  ('c0000000-0000-4000-8000-000000000001', 'Isuzu NPR 2017 con furgón de carga',
   'Isuzu NPR 2017, diésel 5,2 L, furgón cerrado de aluminio de 4,3 m con capacidad de carga de 4 500 kg y plataforma hidráulica. Mantenimiento al día, listo para trabajar. Anuncio de demostración: los datos y el vendedor son ficticios.',
   'PUBLISHED', 'CAR', '22222222-2222-4222-8222-000000000003', 24500000, 24500000, 24500000, 2017, 186000, now() - interval '2 days', now(),
   'c0000000-0000-4000-8000-000000000011', 'Isuzu', 'NPR', 'DIESEL', 'CR', 'CRC', 'CARTAGO', 'MANUAL', 'REGISTRY_VERIFIED', true, now() - interval '2 days', 'demo-seed', 'demo-seed',
   '["AIR_CONDITIONING", "RADIO", "ABS_BRAKES", "POWER_STEERING", "SPARE_TIRE", "HYDRAULIC_LIFTGATE"]'::jsonb, true, true,
   'TRUCK', 'RWD', 'COMMERCIAL_LIGHT_CARGO', 'CLOSED_BOX', 4500, 2, 'SINGLE', 2, 3, 'WHITE', 'GRAY', 5193, 4, 'AGENCY', true, 'GOOD', 1),
  ('c0000000-0000-4000-8000-000000000002', 'Toyota Hiace Commuter 2015, 15 pasajeros',
   'Toyota Hiace Commuter 2015, diésel 3,0 L, techo alto, 15 asientos con cinturón y aire acondicionado de pasajeros. Ideal para turismo o transporte de personal. Anuncio de demostración: los datos y el vendedor son ficticios.',
   'PUBLISHED', 'CAR', '22222222-2222-4222-8222-000000000002', 21900000, 21900000, 21900000, 2015, 214000, now() - interval '5 days', now(),
   'c0000000-0000-4000-8000-000000000012', 'Toyota', 'Hiace', 'DIESEL', 'CR', 'CRC', 'ALAJUELA', 'MANUAL', 'REGISTRY_VERIFIED', true, now() - interval '5 days', 'demo-seed', 'demo-seed',
   '["AIR_CONDITIONING", "RADIO", "FRONT_AIRBAGS", "ABS_BRAKES", "POWER_STEERING", "SPARE_TIRE"]'::jsonb, true, true,
   'MICROBUS', 'RWD', 'PASSENGER_TRANSPORT', 'NONE', NULL, 2, NULL, 4, 15, 'SILVER', 'GRAY', 2982, 4, 'AGENCY', false, 'GOOD', 2)
ON CONFLICT (id) DO NOTHING;

-- Cantón con su punto aproximado (geo.canton), nunca una dirección: Cartago centro y Alajuela centro.
UPDATE listing.listing l
   SET canton_code = c.code, canton_name = c.name, district_code = NULL, district_name = NULL,
       approx_latitude = c.latitude, approx_longitude = c.longitude
  FROM (VALUES ('c0000000-0000-4000-8000-000000000001'::uuid, '301'), ('c0000000-0000-4000-8000-000000000002'::uuid, '201')) AS v (id, code)
  JOIN geo.canton c ON c.code = v.code
 WHERE l.id = v.id AND l.canton_code IS NULL;

-- V107 (reclamos por placa): quien registró el vehículo conserva su reclamo y la autoría de sus datos.
INSERT INTO vehicle.vehicle_claim (vehicle_id, user_id, created_at)
SELECT id, requested_by, created_at FROM vehicle.vehicle WHERE id IN ('c0000000-0000-4000-8000-000000000011', 'c0000000-0000-4000-8000-000000000012')
ON CONFLICT DO NOTHING;
UPDATE vehicle.vehicle SET registry_data_by = requested_by
 WHERE registry_data_by IS NULL AND id IN ('c0000000-0000-4000-8000-000000000011', 'c0000000-0000-4000-8000-000000000012');

-- Motos, cuadraciclos y casas rodantes: un anuncio publicado de cada tipo para que sus tarjetas del inicio y sus
-- portadas (/motos, /cuadraciclos, /casas-rodantes) no queden vacías. Todo es ficticio: placas DEMO221 a DEMO223,
-- vendedores del demo y sin datos registrales reales. Sin fotos: se muestra la ilustración de la carrocería. Idempotente.
INSERT INTO vehicle.vehicle (id, country_code, plate, status, transfer_blocked, registry_checked_at, requested_by, created_at, created_by, updated_at, updated_by, registry_source) VALUES
  ('c0000000-0000-4000-8000-000000000021', 'CR', 'DEMO221', 'REGISTRY_VERIFIED', false, now() - interval '3 days', '22222222-2222-4222-8222-000000000002', now() - interval '3 days', 'demo-seed', now(), 'demo-seed', 'DOCUMENT'),
  ('c0000000-0000-4000-8000-000000000022', 'CR', 'DEMO222', 'REGISTRY_VERIFIED', false, now() - interval '6 days', '22222222-2222-4222-8222-000000000003', now() - interval '6 days', 'demo-seed', now(), 'demo-seed', 'DOCUMENT'),
  ('c0000000-0000-4000-8000-000000000023', 'CR', 'DEMO223', 'REGISTRY_VERIFIED', false, now() - interval '8 days', '22222222-2222-4222-8222-000000000002', now() - interval '8 days', 'demo-seed', now(), 'demo-seed', 'DOCUMENT')
ON CONFLICT DO NOTHING;

INSERT INTO listing.listing (id, title, description, status, category, seller_id, price, price_min, price_max, model_year, mileage, created_at, updated_at, vehicle_id, brand, model, fuel, country_code, currency, province, transmission, trust_level, negotiable, published_at, created_by, updated_by, vehicle_features, tax_paid, inspection_current, body_type, seats, exterior_color, engine_displacement_cc, cylinders, vehicle_origin, accepts_trade_in, vehicle_condition, plate_last_digit) VALUES
  ('c0000000-0000-4000-8000-000000000003', 'Honda XR 150L 2021',
   'Honda XR 150L 2021 doble propósito, un solo dueño, llantas nuevas y mantenimiento al día. Ideal para ciudad y lastre. Anuncio de demostración: los datos y el vendedor son ficticios.',
   'PUBLISHED', 'MOTORCYCLE', '22222222-2222-4222-8222-000000000002', 1450000, 1450000, 1450000, 2021, 18500, now() - interval '3 days', now(),
   'c0000000-0000-4000-8000-000000000021', 'Honda', 'XR 150L', 'GASOLINE', 'CR', 'CRC', 'SAN_JOSE', 'MANUAL', 'REGISTRY_VERIFIED', true, now() - interval '3 days', 'demo-seed', 'demo-seed',
   '[]'::jsonb, true, true, 'DUAL_SPORT', 2, 'RED', 149, 1, 'AGENCY', false, 'GOOD', 1),
  ('c0000000-0000-4000-8000-000000000004', 'Yamaha Grizzly 700 2019 4x4',
   'Cuadraciclo Yamaha Grizzly 700 2019 con dirección asistida, tracción 4x4 y winch. Uso recreativo en finca. Anuncio de demostración: los datos y el vendedor son ficticios.',
   'PUBLISHED', 'ATV', '22222222-2222-4222-8222-000000000003', 5900000, 5900000, 5900000, 2019, 4200, now() - interval '6 days', now(),
   'c0000000-0000-4000-8000-000000000022', 'Yamaha', 'Grizzly 700', 'GASOLINE', 'CR', 'CRC', 'GUANACASTE', 'AUTOMATIC', 'REGISTRY_VERIFIED', true, now() - interval '6 days', 'demo-seed', 'demo-seed',
   '[]'::jsonb, true, true, 'QUAD', 1, 'BLUE', 686, 1, 'AGENCY', true, 'GOOD', 2),
  ('c0000000-0000-4000-8000-000000000005', 'Volkswagen Crafter camper 2016',
   'Volkswagen Crafter 2016 convertida en camper: cama doble, cocineta, panel solar y tanque de agua. Lista para viajar. Anuncio de demostración: los datos y el vendedor son ficticios.',
   'PUBLISHED', 'RV', '22222222-2222-4222-8222-000000000002', 19800000, 19800000, 19800000, 2016, 132000, now() - interval '8 days', now(),
   'c0000000-0000-4000-8000-000000000023', 'Volkswagen', 'Crafter', 'DIESEL', 'CR', 'CRC', 'PUNTARENAS', 'MANUAL', 'REGISTRY_VERIFIED', true, now() - interval '8 days', 'demo-seed', 'demo-seed',
   '[]'::jsonb, true, true, 'CAMPER_VAN', 3, 'WHITE', 1968, 4, 'AGENCY', false, 'GOOD', 3)
ON CONFLICT (id) DO NOTHING;

UPDATE listing.listing l
   SET canton_code = c.code, canton_name = c.name, district_code = NULL, district_name = NULL,
       approx_latitude = c.latitude, approx_longitude = c.longitude
  FROM (VALUES ('c0000000-0000-4000-8000-000000000003'::uuid, '101'), ('c0000000-0000-4000-8000-000000000004'::uuid, '501'),
               ('c0000000-0000-4000-8000-000000000005'::uuid, '601')) AS v (id, code)
  JOIN geo.canton c ON c.code = v.code
 WHERE l.id = v.id AND l.canton_code IS NULL;

INSERT INTO vehicle.vehicle_claim (vehicle_id, user_id, created_at)
SELECT id, requested_by, created_at FROM vehicle.vehicle
 WHERE id IN ('c0000000-0000-4000-8000-000000000021', 'c0000000-0000-4000-8000-000000000022', 'c0000000-0000-4000-8000-000000000023')
ON CONFLICT DO NOTHING;
UPDATE vehicle.vehicle SET registry_data_by = requested_by
 WHERE registry_data_by IS NULL
   AND id IN ('c0000000-0000-4000-8000-000000000021', 'c0000000-0000-4000-8000-000000000022', 'c0000000-0000-4000-8000-000000000023');

-- Horarios para ver el vehículo (appointment.availability_window): sin ellos, «Agendar cita» no ofrecía ninguna hora
-- en ningún anuncio de la demo y el comprador no tenía cómo contactar al vendedor. Cada anuncio publicado del seed
-- recibe ventanas ficticias de lunes a sábado (entre semana 9:00–17:00, sábado 9:00–13:00, hora de Costa Rica). Va en
-- este archivo porque corre después de los que crean anuncios (seed.sql, gama-alta.sql y este). Idempotente: el id
-- sale del anuncio y el día, y no pisa los horarios que el vendedor haya guardado desde el portal.
INSERT INTO appointment.availability_window (id, listing_id, seller_id, day_of_week, starts_at, ends_at, created_at, created_by, updated_at, updated_by)
SELECT md5('demo-horario:' || l.id::text || ':' || d.day)::uuid, l.id, l.seller_id, d.day, d.starts_at, d.ends_at,
       now(), 'demo-seed', now(), 'demo-seed'
  FROM listing.listing l
 CROSS JOIN (VALUES ('MONDAY', TIME '09:00', TIME '17:00'), ('TUESDAY', TIME '09:00', TIME '17:00'),
                    ('WEDNESDAY', TIME '09:00', TIME '17:00'), ('THURSDAY', TIME '09:00', TIME '17:00'),
                    ('FRIDAY', TIME '09:00', TIME '17:00'), ('SATURDAY', TIME '09:00', TIME '13:00')) AS d (day, starts_at, ends_at)
 WHERE l.created_by = 'demo-seed' AND l.status = 'PUBLISHED'
   AND NOT EXISTS (SELECT 1 FROM appointment.availability_window w WHERE w.listing_id = l.id AND w.created_by <> 'demo-seed')
ON CONFLICT (id) DO NOTHING;
