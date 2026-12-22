-- Correcciones de seguridad de la lógica de negocio (pagos, notarios, gama alta, marketplace, TIVE).
-- Las restricciones CHECK de listas de valores se amplían leyendo la definición VIGENTE (como V102): se toman todos
-- los literales que ya admite, se suman los nuevos y se vuelve a crear, sea cual sea la forma en que PostgreSQL la
-- muestre (IN (...) o = ANY (ARRAY[...])). Todo es idempotente.

CREATE OR REPLACE FUNCTION pg_temp.motoria_extend_check(tbl text, con text, col text, extra text[]) RETURNS void
    LANGUAGE plpgsql AS $$
DECLARE
    def text;
    codes text[];
BEGIN
    SELECT pg_get_constraintdef(c.oid) INTO def FROM pg_constraint c
    WHERE c.conname = con AND c.conrelid = tbl::regclass;
    IF def IS NULL THEN
        RETURN;
    END IF;
    SELECT array_agg(DISTINCT m[1]) INTO codes FROM regexp_matches(def, '''([A-Za-z0-9_]+)''', 'g') AS m;
    IF codes @> extra THEN
        RETURN;
    END IF;
    SELECT array_agg(DISTINCT x ORDER BY x) INTO codes FROM unnest(codes || extra) AS x;
    EXECUTE format('ALTER TABLE %s DROP CONSTRAINT %I', tbl, con);
    EXECUTE format('ALTER TABLE %s ADD CONSTRAINT %I CHECK (%I IN (', tbl, con, col)
        || (SELECT string_agg(quote_literal(x), ', ') FROM unnest(codes) AS x) || '))';
END $$;

-- 1. Pagos: reembolsos parciales (los honorarios notariales retenidos de un traspaso cancelado se devuelven aparte).
ALTER TABLE payment.charge ADD COLUMN IF NOT EXISTS refund_amount numeric(12, 2);
ALTER TABLE payment.charge ADD COLUMN IF NOT EXISTS refunded_total numeric(12, 2);

-- 2. Expediente notarial: bloqueo optimista, revisión de honorarios fuera del arancel y retención al cancelar.
ALTER TABLE notary.transfer_request ADD COLUMN IF NOT EXISTS version bigint NOT NULL DEFAULT 0;
ALTER TABLE notary.transfer_request ADD COLUMN IF NOT EXISTS fee_review_status varchar(10);
ALTER TABLE notary.transfer_request ADD COLUMN IF NOT EXISTS fee_review_note varchar(500);
ALTER TABLE notary.transfer_request ADD COLUMN IF NOT EXISTS fee_reviewed_by varchar(255);
ALTER TABLE notary.transfer_request ADD COLUMN IF NOT EXISTS fee_reviewed_at timestamptz;
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'transfer_request_fee_review_ck') THEN
        ALTER TABLE notary.transfer_request ADD CONSTRAINT transfer_request_fee_review_ck
            CHECK (fee_review_status IS NULL OR fee_review_status IN ('PENDING', 'APPROVED'));
    END IF;
END $$;

ALTER TABLE notary.draft_otp ADD COLUMN IF NOT EXISTS version bigint NOT NULL DEFAULT 0;

ALTER TABLE notary.transfer_fee_charge ADD COLUMN IF NOT EXISTS version bigint NOT NULL DEFAULT 0;
ALTER TABLE notary.transfer_fee_charge ADD COLUMN IF NOT EXISTS retained_amount numeric(15, 2);
ALTER TABLE notary.transfer_fee_charge ADD COLUMN IF NOT EXISTS retention_note varchar(500);
ALTER TABLE notary.transfer_fee_charge ADD COLUMN IF NOT EXISTS retention_decided_by varchar(255);
ALTER TABLE notary.transfer_fee_charge ADD COLUMN IF NOT EXISTS retention_decided_at timestamptz;
SELECT pg_temp.motoria_extend_check('notary.transfer_fee_charge', 'transfer_fee_charge_status_ck', 'status',
                                    ARRAY['REFUNDED', 'HELD', 'RETAINED']);

-- 3. Gama alta: solo la reserva pagada (ACTIVE) bloquea el anuncio; una reserva por pagar por comprador.
DROP INDEX IF EXISTS highend.reservation_holding_uq;
CREATE UNIQUE INDEX IF NOT EXISTS reservation_active_uq ON highend.reservation (listing_id) WHERE status = 'ACTIVE';
-- Antes de crear el índice por comprador se cancelan las reservas por pagar repetidas (queda la más reciente). Un pago
-- que aún llegue a una cancelada lo reembolsa el módulo de pagos.
UPDATE highend.reservation r SET status = 'CANCELLED', updated_at = now(), updated_by = 'V104'
WHERE r.status = 'PENDING_PAYMENT'
  AND EXISTS (SELECT 1 FROM highend.reservation o
              WHERE o.buyer_id = r.buyer_id AND o.status = 'PENDING_PAYMENT'
                AND (o.created_at > r.created_at OR (o.created_at = r.created_at AND o.id > r.id)));
CREATE UNIQUE INDEX IF NOT EXISTS reservation_buyer_pending_uq ON highend.reservation (buyer_id)
    WHERE status = 'PENDING_PAYMENT';

-- Año del modelo con que se marcó el vehículo de colección (un cambio lo devuelve a revisión).
ALTER TABLE highend.listing_segment ADD COLUMN IF NOT EXISTS collection_model_year integer;

-- 4. Marketplace: cancelación de la tienda después de confirmar (señal para el backoffice) y saldo a cobrar.
ALTER TABLE parts.purchase_order ADD COLUMN IF NOT EXISTS store_cancelled_at timestamptz;
CREATE INDEX IF NOT EXISTS purchase_order_store_cancelled_ix ON parts.purchase_order (store_id, store_cancelled_at)
    WHERE store_cancelled_at IS NOT NULL;
CREATE INDEX IF NOT EXISTS purchase_order_buyer_open_ix ON parts.purchase_order (buyer_id, store_id)
    WHERE payment_mode = 'IN_STORE' AND status IN ('RESERVED', 'CONFIRMED');

SELECT pg_temp.motoria_extend_check('parts.settlement', 'settlement_status_ck', 'status',
                                    ARRAY['RECEIVABLE', 'COLLECTED']);
-- Liquidaciones emitidas con neto negativo: la tienda debe; nunca se marcan pagadas.
UPDATE parts.settlement SET status = 'RECEIVABLE' WHERE status = 'ISSUED' AND net_amount < 0;
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'settlement_collected_ck') THEN
        ALTER TABLE parts.settlement ADD CONSTRAINT settlement_collected_ck
            CHECK (status <> 'COLLECTED' OR (transfer_reference IS NOT NULL AND transfer_date IS NOT NULL));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'settlement_paid_not_negative_ck') THEN
        ALTER TABLE parts.settlement ADD CONSTRAINT settlement_paid_not_negative_ck
            CHECK (status NOT IN ('ISSUED', 'PAID') OR net_amount >= 0) NOT VALID;
    END IF;
END $$;

-- 5. TIVE: valores enviados por el vendedor que no son la lectura de la IA del servidor.
SELECT pg_temp.motoria_extend_check('inspection.tive_card', 'tive_card_source_ck', 'source', ARRAY['MANUAL']);
