-- add-gama-alta-coleccion: datos de demostración de «Gama alta y colección».
-- Todo es ficticio (vendedores, talleres, valoraciones e historias). Los anuncios nuevos no tienen fotos: el portal
-- muestra una ilustración propia; no se usan fotos sin licencia. Los demás anuncios de gama alta son los de seed.sql
-- (fotos de Open Images, CC BY 2.0, ver photos/ATTRIBUTION.csv): entran por la marca o el modelo y el backend los
-- evalúa al arrancar; aquí solo se agregan sus opciones e inspecciones extendidas.

-- ---------- Anuncios nuevos ----------
INSERT INTO vehicle.vehicle (id, country_code, plate, status, transfer_blocked, registry_checked_at, requested_by, created_at, created_by, updated_at, updated_by, registry_source) VALUES
  ('ae000000-0000-4000-8000-000000000011', 'CR', 'DEMO101', 'REGISTRY_VERIFIED', false, now() - interval '5 days', '11111111-1111-4111-8111-000000000001', now() - interval '5 days', 'demo-seed', now(), 'demo-seed', 'DOCUMENT'),
  ('ae000000-0000-4000-8000-000000000012', 'CR', 'DEMO102', 'REGISTRY_VERIFIED', false, now() - interval '9 days', '22222222-2222-4222-8222-000000000003', now() - interval '9 days', 'demo-seed', now(), 'demo-seed', 'DOCUMENT'),
  ('ae000000-0000-4000-8000-000000000013', 'CR', 'DEMO103', 'REGISTRY_VERIFIED', false, now() - interval '12 days', '22222222-2222-4222-8222-000000000002', now() - interval '12 days', 'demo-seed', now(), 'demo-seed', 'DOCUMENT')
ON CONFLICT DO NOTHING;

INSERT INTO listing.listing (id, title, description, status, category, seller_id, price, price_min, price_max, model_year, mileage, created_at, updated_at, vehicle_id, brand, model, fuel, country_code, currency, province, transmission, trust_level, negotiable, published_at, created_by, updated_by, body_type, drivetrain, vehicle_condition, tax_paid, inspection_current, high_end, collection) VALUES
  -- Gama alta aunque cueste menos de ₡35 M: marca premium y versión AMG (regla del dueño).
  ('ae000000-0000-4000-8000-000000000001', 'Mercedes-Benz C200 AMG Line 2013', 'Mercedes-Benz C200 AMG Line 2013, 112 000 km, mantenimiento en agencia. Anuncio de demostración: los datos y el vendedor son ficticios.', 'PUBLISHED', 'CAR', '11111111-1111-4111-8111-000000000001', 14500000, 14500000, 14500000, 2013, 112000, now() - interval '2 days', now(), 'ae000000-0000-4000-8000-000000000011', 'Mercedes-Benz', 'C 200', 'GASOLINE', 'CR', 'CRC', 'SAN_JOSE', 'AUTOMATIC', 'REGISTRY_VERIFIED', true, now() - interval '2 days', 'demo-seed', 'demo-seed', 'SEDAN', 'RWD', 'VERY_GOOD', true, true, true, false),
  -- Clásicos (25 años o más), en colones y en dólares.
  ('ae000000-0000-4000-8000-000000000002', 'Toyota Land Cruiser FJ40 1978', 'Toyota Land Cruiser FJ40 1978 con restauración de concurso terminada en 2019. Anuncio de demostración: los datos, el vendedor, el taller y la valoración son ficticios.', 'PUBLISHED', 'CAR', '22222222-2222-4222-8222-000000000003', 28500000, 28500000, 28500000, 1978, 186000, now() - interval '3 days', now(), 'ae000000-0000-4000-8000-000000000012', 'Toyota', 'Land Cruiser', 'GASOLINE', 'CR', 'CRC', 'HEREDIA', 'MANUAL', 'REGISTRY_VERIFIED', false, now() - interval '3 days', 'demo-seed', 'demo-seed', 'SUV', 'FOUR_WD', 'EXCELLENT', true, true, true, true),
  ('ae000000-0000-4000-8000-000000000003', 'Mercedes-Benz 280 SL 1969', 'Mercedes-Benz 280 SL 1969, restaurado, con capota dura y blanda. Anuncio de demostración: los datos, el vendedor, el taller y la valoración son ficticios.', 'PUBLISHED', 'CAR', '22222222-2222-4222-8222-000000000002', 95000, 95000, 95000, 1969, 74000, now() - interval '6 days', now(), 'ae000000-0000-4000-8000-000000000013', 'Mercedes-Benz', '280 SL', 'GASOLINE', 'CR', 'USD', 'SAN_JOSE', 'AUTOMATIC', 'REGISTRY_VERIFIED', true, now() - interval '6 days', 'demo-seed', 'demo-seed', 'CONVERTIBLE', 'RWD', 'VERY_GOOD', true, true, true, true)
ON CONFLICT (id) DO NOTHING;

-- ---------- Segmentos (por qué entró cada anuncio; solo lo ve el backoffice) ----------
INSERT INTO highend.listing_segment (listing_id, seller_id, high_end, reasons, matched_rule, price_on_request, verified_buyers_only, collection_status, collection_note, collection_reviewed_by, collection_reviewed_at, evaluated_at, version, created_at, created_by, updated_at, updated_by) VALUES
  ('ae000000-0000-4000-8000-000000000001', '11111111-1111-4111-8111-000000000001', true, '["MAKE", "VERSION"]', 'MERCEDES-BENZ · AMG', false, false, 'NONE', NULL, NULL, NULL, now(), 0, now(), 'demo-seed', now(), 'demo-seed'),
  ('ae000000-0000-4000-8000-000000000002', '22222222-2222-4222-8222-000000000003', true, '["MODEL"]', 'TOYOTA:LAND-CRUISER', false, false, 'APPROVED', 'Datos de originalidad revisados en la inspección de especialista.', 'demo-seed', now() - interval '3 days', now(), 0, now(), 'demo-seed', now(), 'demo-seed'),
  ('ae000000-0000-4000-8000-000000000003', '22222222-2222-4222-8222-000000000002', true, '["MAKE"]', 'MERCEDES-BENZ', false, true, 'APPROVED', NULL, 'demo-seed', now() - interval '6 days', now(), 0, now(), 'demo-seed', now(), 'demo-seed'),
  -- BMW X5: «Precio a consultar» y solo compradores verificados.
  ('929f96de-46e0-5a58-8cca-2fb3e30c132d', '22222222-2222-4222-8222-000000000002', true, '["MAKE"]', 'BMW', true, true, 'NONE', NULL, NULL, NULL, now(), 0, now(), 'demo-seed', now(), 'demo-seed'),
  ('20f172ad-823d-529e-af6a-2672a323dc8b', '22222222-2222-4222-8222-000000000003', true, '["MAKE"]', 'LAND-ROVER', false, false, 'NONE', NULL, NULL, NULL, now(), 0, now(), 'demo-seed', now(), 'demo-seed'),
  ('d674f2e8-d168-5729-8688-31902b9bf04b', '22222222-2222-4222-8222-000000000004', true, '["MODEL"]', 'VOLKSWAGEN:TOUAREG', false, false, 'NONE', NULL, NULL, NULL, now(), 0, now(), 'demo-seed', now(), 'demo-seed'),
  ('46c8b155-8ff2-57e0-a4cc-ce96db0dccac', '22222222-2222-4222-8222-000000000002', true, '["MAKE"]', 'LAND-ROVER', false, false, 'NONE', NULL, NULL, NULL, now(), 0, now(), 'demo-seed', now(), 'demo-seed')
ON CONFLICT (listing_id) DO UPDATE SET price_on_request = EXCLUDED.price_on_request,
  verified_buyers_only = EXCLUDED.verified_buyers_only, collection_status = EXCLUDED.collection_status,
  collection_reviewed_by = EXCLUDED.collection_reviewed_by, collection_reviewed_at = EXCLUDED.collection_reviewed_at;

-- Los indicadores públicos del anuncio (el backend los mantiene al evaluar; aquí para que la vitrina se vea al instante).
UPDATE listing.listing l SET high_end = s.high_end, collection = (s.collection_status = 'APPROVED'),
  price_on_request = s.price_on_request AND (s.high_end OR s.collection_status = 'APPROVED')
  FROM highend.listing_segment s WHERE s.listing_id = l.id;

-- ---------- Colección: originalidad, documentos, valoración e inspección de especialista ----------
INSERT INTO highend.collection_profile (listing_id, engine_description, engine_original, numbers_matching, gearbox_description, gearbox_original, factory_paint, paint_color, restoration_level, restoration_year, condition_summary, owners_count, owner_story, chassis_vin_status, chassis_vin_checked_by, chassis_vin_checked_at, created_at, created_by, updated_at, updated_by) VALUES
  ('ae000000-0000-4000-8000-000000000002', '2F de 6 cilindros', true, true, 'Original de 4 velocidades', true, true, 'Freeborn Red', 'CONCOURS', 2019, 'Chasis sano, interior restaurado con materiales de época.', 3, E'Mi papá lo compró en 1986 en una finca de San Carlos y lo usó para ir a ver el ganado.\nEn 2017 lo desarmamos por completo: el chasis se trató contra la corrosión, el motor 2F se reconstruyó con piezas Toyota y la pintura volvió al rojo de fábrica.\nLo vendo porque ya no lo manejo lo suficiente; quiero que siga en manos de alguien que lo cuide. (Historia ficticia de demostración.)', 'MATCHES', 'demo-seed', now() - interval '4 days', now(), 'demo-seed', now(), 'demo-seed'),
  ('ae000000-0000-4000-8000-000000000003', 'M130 de 2,8 L con inyección', true, true, 'Automática de 4 velocidades', true, false, 'Plata (repintado en el color de fábrica)', 'RESTORED', 2015, 'Capota blanda nueva, cromados restaurados.', 4, 'Importado a Costa Rica en 1994; restaurado entre 2013 y 2015. (Historia ficticia de demostración.)', 'DECLARED', NULL, NULL, now(), 'demo-seed', now(), 'demo-seed')
ON CONFLICT (listing_id) DO NOTHING;

INSERT INTO highend.collection_document (id, listing_id, kind, title, detail, status, review_note, reviewed_by, reviewed_at, created_at, created_by, updated_at, updated_by) VALUES
  ('ae000000-0000-4000-8000-000000000201', 'ae000000-0000-4000-8000-000000000002', 'RESTORATION_INVOICES', 'Facturas de restauración (2019)', NULL, 'VERIFIED', NULL, 'demo-seed', now() - interval '4 days', now(), 'demo-seed', now(), 'demo-seed'),
  ('ae000000-0000-4000-8000-000000000202', 'ae000000-0000-4000-8000-000000000002', 'PROCESS_PHOTOS', 'Fotos del proceso (86)', NULL, 'VERIFIED', NULL, 'demo-seed', now() - interval '4 days', now(), 'demo-seed', now(), 'demo-seed'),
  ('ae000000-0000-4000-8000-000000000203', 'ae000000-0000-4000-8000-000000000002', 'MANUAL_AND_TOOLS', 'Manual y herramientas de época', NULL, 'INCLUDED', NULL, 'demo-seed', now() - interval '4 days', now(), 'demo-seed', now(), 'demo-seed'),
  ('ae000000-0000-4000-8000-000000000204', 'ae000000-0000-4000-8000-000000000002', 'REGISTRY', 'Registro Nacional: dueños y gravámenes (sin gravámenes)', NULL, 'VERIFIED', NULL, 'demo-seed', now() - interval '4 days', now(), 'demo-seed', now(), 'demo-seed'),
  ('ae000000-0000-4000-8000-000000000301', 'ae000000-0000-4000-8000-000000000003', 'RESTORATION_INVOICES', 'Facturas de restauración (2013–2015)', NULL, 'VERIFIED', NULL, 'demo-seed', now() - interval '6 days', now(), 'demo-seed', now(), 'demo-seed'),
  ('ae000000-0000-4000-8000-000000000302', 'ae000000-0000-4000-8000-000000000003', 'PERIOD_DOCUMENTS', 'Documentos de importación de 1994', NULL, 'PENDING', NULL, NULL, NULL, now(), 'demo-seed', now(), 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO highend.specialist_appraisal (id, listing_id, amount, range_min, range_max, currency, appraised_on, partner_id, partner_name, notes, created_at, created_by, updated_at, updated_by) VALUES
  ('ae000000-0000-4000-8000-000000000401', 'ae000000-0000-4000-8000-000000000002', 28000000, 24000000, 31000000, 'CRC', current_date - 10, NULL, 'Clásicos del Valle (taller aliado ficticio)', 'Valoración de demostración.', now(), 'demo-seed', now(), 'demo-seed'),
  ('ae000000-0000-4000-8000-000000000402', 'ae000000-0000-4000-8000-000000000003', 92000, 85000, 105000, 'USD', current_date - 14, NULL, 'Clásicos del Valle (taller aliado ficticio)', 'Valoración de demostración.', now(), 'demo-seed', now(), 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO highend.extended_inspection (id, listing_id, kind, partner_id, partner_name, inspected_on, points_checked, summary, inspection_id, items, created_at, created_by, updated_at, updated_by) VALUES
  ('ae000000-0000-4000-8000-000000000501', 'ae000000-0000-4000-8000-000000000002', 'SPECIALIST', NULL, 'Clásicos del Valle (taller aliado ficticio)', current_date - 10, 64, NULL, NULL,
   '[{"label": "Chasis sin corrosión estructural (medición en 12 puntos)", "outcome": "OK"}, {"label": "Motor: compresión pareja en los 6 cilindros", "outcome": "OK"}, {"label": "Sistema eléctrico original restaurado", "outcome": "OK"}, {"label": "Fuga menor en el diferencial trasero", "outcome": "WARN", "note": "leve"}, {"label": "Tarjeta TIVE vigente", "outcome": "OK"}]', now(), 'demo-seed', now(), 'demo-seed'),
  ('ae000000-0000-4000-8000-000000000502', 'ae000000-0000-4000-8000-000000000003', 'SPECIALIST', NULL, 'Clásicos del Valle (taller aliado ficticio)', current_date - 14, 58, NULL, NULL,
   '[{"label": "Números de motor y chasis coinciden", "outcome": "OK"}, {"label": "Inyección mecánica calibrada", "outcome": "OK"}, {"label": "Pintura con espesor parejo (repintado completo)", "outcome": "OK"}, {"label": "Capota dura con desgaste en el sello trasero", "outcome": "WARN"}]', now(), 'demo-seed', now(), 'demo-seed'),
  ('ae000000-0000-4000-8000-000000000503', '20f172ad-823d-529e-af6a-2672a323dc8b', 'EXTENDED', NULL, 'Taller Demo (aliado ficticio)', current_date - 20, 212, 'Sin hallazgos graves.', NULL,
   '[{"label": "OBD sin códigos activos", "outcome": "OK"}, {"label": "Pintura original en 11 de 12 paneles", "outcome": "OK"}, {"label": "Suspensión neumática sin fugas", "outcome": "OK"}]', now(), 'demo-seed', now(), 'demo-seed'),
  ('ae000000-0000-4000-8000-000000000504', '929f96de-46e0-5a58-8cca-2fb3e30c132d', 'EXTENDED', NULL, 'Taller Demo (aliado ficticio)', current_date - 30, 205, NULL, NULL, '[]', now(), 'demo-seed', now(), 'demo-seed'),
  ('ae000000-0000-4000-8000-000000000505', 'd674f2e8-d168-5729-8688-31902b9bf04b', 'EXTENDED', NULL, 'Taller Demo (aliado ficticio)', current_date - 12, 208, NULL, NULL, '[]', now(), 'demo-seed', now(), 'demo-seed')
ON CONFLICT (id) DO NOTHING;

-- V107 (reclamos por placa): quien registró cada vehículo de la demo conserva su reclamo y la autoría de sus datos.
INSERT INTO vehicle.vehicle_claim (vehicle_id, user_id, created_at)
SELECT id, requested_by, created_at FROM vehicle.vehicle
ON CONFLICT DO NOTHING;
UPDATE vehicle.vehicle SET registry_data_by = requested_by WHERE registry_data_by IS NULL;
