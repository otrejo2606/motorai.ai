-- V107 (re-verificación de seguridad, P1/R1): acceso al vehículo por placa sin «secuestro».
-- Cada usuario que registra una placa deja un reclamo propio (vehicle_claim); el vehículo sigue siendo uno solo por
-- país y placa. registry_data_by guarda quién aportó el documento o la consulta que produjo los datos registrales
-- vigentes (distinto de requested_by, que es quien pidió la última revisión). Idempotente.

CREATE TABLE IF NOT EXISTS vehicle.vehicle_claim (
    vehicle_id uuid        NOT NULL,
    user_id    uuid        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT vehicle_claim_pkey PRIMARY KEY (vehicle_id, user_id),
    CONSTRAINT vehicle_claim_vehicle_fk FOREIGN KEY (vehicle_id) REFERENCES vehicle.vehicle (id)
);

CREATE INDEX IF NOT EXISTS vehicle_claim_user_idx ON vehicle.vehicle_claim (user_id);

ALTER TABLE vehicle.vehicle ADD COLUMN IF NOT EXISTS registry_data_by uuid;

-- Los vehículos existentes: quien los registró o pidió por última vez conserva su reclamo y, si hay datos, la autoría.
INSERT INTO vehicle.vehicle_claim (vehicle_id, user_id, created_at)
SELECT id, requested_by, created_at FROM vehicle.vehicle
ON CONFLICT DO NOTHING;

UPDATE vehicle.vehicle SET registry_data_by = requested_by WHERE registry_data_by IS NULL;
