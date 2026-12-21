-- add-respaldo-aliados (Plan maestro, diciembre de 2026): la garantía deja de ir incluida en la certificación (D11
-- reemplazado por D12) y los seguros se canalizan por una corredora configurable (D13). No se borran datos ni tablas:
-- coverage.included_warranty queda como histórico y la oferta se desactiva por configuración.

-- D13. Corredor de seguros: nuevo tipo de aliado, con su licencia visible para el cliente.
ALTER TABLE coverage.partner DROP CONSTRAINT partner_type_ck;
ALTER TABLE coverage.partner ADD CONSTRAINT partner_type_ck
    CHECK (type IN ('INSURER', 'WARRANTY_PROVIDER', 'BANK', 'INSURANCE_BROKER'));
ALTER TABLE coverage.partner ADD COLUMN license varchar(60);

-- Origen de la solicitud (ficha, informe, informe compartido, informe de certificación, Mi Garaje), el plan de garantía
-- pedido con su precio de partida y, en casas rodantes, si se pide también el habitáculo (dato para el aliado).
ALTER TABLE coverage.partner_request ADD COLUMN origin varchar(25);
ALTER TABLE coverage.partner_request ADD COLUMN requested_plan_months integer;
ALTER TABLE coverage.partner_request ADD COLUMN requested_price numeric(12, 2);
ALTER TABLE coverage.partner_request ADD COLUMN requested_currency varchar(3);
ALTER TABLE coverage.partner_request ADD COLUMN rv_scope varchar(35);
ALTER TABLE coverage.partner_request ADD CONSTRAINT partner_request_origin_ck CHECK (origin IS NULL
    OR origin IN ('LISTING', 'VERIFICATION_REPORT', 'SHARED_REPORT', 'CERTIFICATION_REPORT', 'MI_GARAJE'));
ALTER TABLE coverage.partner_request ADD CONSTRAINT partner_request_plan_ck CHECK (requested_plan_months IS NULL
    OR (product = 'WARRANTY' AND requested_plan_months BETWEEN 1 AND 60));
ALTER TABLE coverage.partner_request ADD CONSTRAINT partner_request_price_ck CHECK (requested_price IS NULL
    OR (requested_price >= 0 AND requested_currency IN ('CRC', 'USD')));
ALTER TABLE coverage.partner_request ADD CONSTRAINT partner_request_rv_scope_ck CHECK (rv_scope IS NULL
    OR (product = 'WARRANTY' AND rv_scope IN ('CHASSIS_ENGINE', 'CHASSIS_ENGINE_AND_LIVING_AREA')));

-- Una póliza solo se muestra vigente con número, fechas verificadas y documento emitido.
ALTER TABLE coverage.contract ADD COLUMN document_url varchar(500);
ALTER TABLE coverage.contract ADD COLUMN dates_verified_at timestamptz;
ALTER TABLE coverage.contract ADD CONSTRAINT contract_document_ck
    CHECK (document_url IS NULL OR document_url ~* '^https?://');
