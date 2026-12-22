-- Correcciones de la auditoría de cobros. Solo agrega columnas con valor por defecto constante o nulas (en PostgreSQL
-- no reescriben la tabla) y un índice parcial; todo es idempotente (IF NOT EXISTS).

-- 1. Conciliación (#2): momento de la última consulta al proveedor que respondió «sin pago». Sirve para repartir las
--    consultas de los cobros ya cerrados (EXPIRED/FAILED), que se siguen consultando un tiempo por si llega un pago
--    tardío que haya que devolver.
ALTER TABLE payment.charge ADD COLUMN IF NOT EXISTS reconciled_at timestamptz;
CREATE INDEX IF NOT EXISTS ix_charge_closed_reconcile ON payment.charge (closed_at)
    WHERE status IN ('EXPIRED', 'FAILED');
