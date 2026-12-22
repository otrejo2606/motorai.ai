-- Correcciones de la auditoría de cobros. Solo agrega columnas con valor por defecto constante o nulas (en PostgreSQL
-- no reescriben la tabla) y un índice parcial; todo es idempotente (IF NOT EXISTS).

-- 1. Conciliación (#2): momento de la última consulta al proveedor que respondió «sin pago». Sirve para repartir las
--    consultas de los cobros ya cerrados (EXPIRED/FAILED), que se siguen consultando un tiempo por si llega un pago
--    tardío que haya que devolver.
ALTER TABLE payment.charge ADD COLUMN IF NOT EXISTS reconciled_at timestamptz;
CREATE INDEX IF NOT EXISTS ix_charge_closed_reconcile ON payment.charge (closed_at)
    WHERE status IN ('EXPIRED', 'FAILED');

-- 2. Devoluciones (#1, #4, #6, #7).
--    refund_seq: número de la devolución en curso o de la última (1 = primera). Con el id del cobro identifica UNA
--      devolución ante el proveedor, para que un reintento no se confunda con una devolución parcial nueva.
--    refund_attempts / refund_next_attempt_at: reintentos con espera creciente y tope.
--    refund_queued(+reason): devoluciones pedidas mientras otra estaba en curso; se envían cuando esta se acepta.
--    received_amount / received_currency: lo que el proveedor informó como recibido cuando no coincide con el cobro
--      (aprobación parcial): es lo que se devuelve.
ALTER TABLE payment.charge ADD COLUMN IF NOT EXISTS refund_seq integer NOT NULL DEFAULT 0;
ALTER TABLE payment.charge ADD COLUMN IF NOT EXISTS refund_attempts integer NOT NULL DEFAULT 0;
ALTER TABLE payment.charge ADD COLUMN IF NOT EXISTS refund_next_attempt_at timestamptz;
ALTER TABLE payment.charge ADD COLUMN IF NOT EXISTS refund_queued numeric(12, 2);
ALTER TABLE payment.charge ADD COLUMN IF NOT EXISTS refund_queued_reason varchar(300);
ALTER TABLE payment.charge ADD COLUMN IF NOT EXISTS received_amount numeric(12, 2);
ALTER TABLE payment.charge ADD COLUMN IF NOT EXISTS received_currency varchar(3);

-- Los cobros que ya tienen una devolución (en curso o hecha) llevan la número 1. Las que estaban en curso quedan
-- listas para enviarse de inmediato (refund_next_attempt_at nulo = ahora).
UPDATE payment.charge SET refund_seq = 1
WHERE refund_seq = 0 AND status IN ('REFUND_PENDING', 'REFUNDED');

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'charge_refund_counters_ck') THEN
        ALTER TABLE payment.charge ADD CONSTRAINT charge_refund_counters_ck
            CHECK (refund_seq >= 0 AND refund_attempts >= 0
                AND (refund_queued IS NULL OR refund_queued > 0)
                AND (received_amount IS NULL OR received_amount > 0));
    END IF;
END $$;

-- El job de reintentos lee las devoluciones pendientes por su próximo intento.
CREATE INDEX IF NOT EXISTS ix_charge_refund_pending ON payment.charge (refund_next_attempt_at)
    WHERE status = 'REFUND_PENDING';
