-- add-valor-fiscal-estadisticas: valor fiscal de cada vehículo, en colones, con su fecha y su fuente. Es un dato
-- INTERNO: no se muestra en la ficha pública, ni al dueño, ni en ninguna API pública; solo lo usan las estadísticas
-- agregadas del backoffice (mínimo de muestras por grupo) y el notario en su expediente, que ya lo capturaba.
--   CREDID: campo configurable de la respuesta de Credid (motoria.vehicle.registry.credid.fiscal-value-field).
--   NOTARY: el que confirma el notario en los términos del expediente (notary.transfer_request.fiscal_value).
--   DEMO:   valores ficticios de la semilla del demo.
-- Una fila por vehículo, fuente y día: la misma fuente el mismo día reemplaza el valor. Idempotente.

CREATE TABLE IF NOT EXISTS vehicle.vehicle_fiscal_value (
    id          uuid          NOT NULL,
    vehicle_id  uuid          NOT NULL,
    amount_crc  numeric(18,2) NOT NULL,
    source      varchar(10)   NOT NULL,
    observed_on date          NOT NULL,
    reference   varchar(80),
    created_at  timestamptz   NOT NULL,
    created_by  varchar(255)  NOT NULL,
    updated_at  timestamptz   NOT NULL,
    updated_by  varchar(255)  NOT NULL,
    CONSTRAINT vehicle_fiscal_value_pkey PRIMARY KEY (id),
    CONSTRAINT vehicle_fiscal_value_vehicle_fk FOREIGN KEY (vehicle_id) REFERENCES vehicle.vehicle (id),
    CONSTRAINT vehicle_fiscal_value_amount_ck CHECK (amount_crc > 0),
    CONSTRAINT vehicle_fiscal_value_source_ck CHECK (source IN ('CREDID', 'NOTARY', 'DEMO')),
    CONSTRAINT vehicle_fiscal_value_day_uk UNIQUE (vehicle_id, source, observed_on)
);

CREATE INDEX IF NOT EXISTS vehicle_fiscal_value_latest_idx
    ON vehicle.vehicle_fiscal_value (vehicle_id, observed_on DESC);

-- Los valores fiscales que los notarios ya confirmaron en sus expedientes (V99) pasan a la tabla con fuente NOTARY.
INSERT INTO vehicle.vehicle_fiscal_value (id, vehicle_id, amount_crc, source, observed_on, reference,
                                          created_at, created_by, updated_at, updated_by)
SELECT md5('fiscal-notary-' || t.id::text)::uuid, t.vehicle_id, t.fiscal_value, 'NOTARY',
       (t.updated_at AT TIME ZONE 'America/Costa_Rica')::date, t.id::text, now(), 'V110', now(), 'V110'
FROM notary.transfer_request t
JOIN vehicle.vehicle v ON v.id = t.vehicle_id
WHERE t.fiscal_value IS NOT NULL AND t.fiscal_value > 0
ON CONFLICT DO NOTHING;
