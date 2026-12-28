-- add-valor-fiscal-estadisticas: valores fiscales FICTICIOS (fuente DEMO) para los vehículos del demo, para que la
-- página «Valor fiscal vs. mercado» del backoffice tenga grupos con el mínimo de muestras (por carrocería, por año o
-- por rango de años). Se carga después de las demás semillas (servicio seed del docker-compose). No son valores de
-- Hacienda: cada uno sale del precio publicado dividido por un factor fijo entre 0,85 y 1,45 que depende del vehículo
-- (el cociente mercado / fiscal del demo queda en ese rango), redondeado a miles de colones. Idempotente.
INSERT INTO vehicle.vehicle_fiscal_value (id, vehicle_id, amount_crc, source, observed_on, reference,
                                          created_at, created_by, updated_at, updated_by)
SELECT md5('fiscal-demo-' || l.vehicle_id::text)::uuid,
       l.vehicle_id,
       round((CASE WHEN l.currency = 'USD' THEN l.price * 505 ELSE l.price END)
             / (0.85 + (abs(hashtext(l.vehicle_id::text)) % 61) / 100.0), -3),
       'DEMO',
       current_date - 7,
       'demo-seed',
       now(), 'demo-seed', now(), 'demo-seed'
FROM (
    SELECT DISTINCT ON (vehicle_id) vehicle_id, price, currency
    FROM listing.listing
    WHERE created_by = 'demo-seed' AND status IN ('PUBLISHED', 'SOLD') AND price > 0
    ORDER BY vehicle_id, coalesce(published_at, created_at) DESC
) l
JOIN vehicle.vehicle v ON v.id = l.vehicle_id
WHERE l.currency IN ('CRC', 'USD')
ON CONFLICT DO NOTHING;
