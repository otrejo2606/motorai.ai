-- Auditoría S6 (completa): el descuento de un pack o kit solo aplica al comprarlo completo. Cuando el comprador
-- cancela o devuelve un pedido pagado de una compra, lo que queda del pack (productos y servicios) pierde el
-- descuento y la diferencia se descuenta del reembolso (refund_amount = total - pack_discount_lost, nunca negativo).
-- Un pedido que pierde su descuento sube su total y baja discount_total (y el descuento de sus líneas) en la misma
-- cantidad, que queda en pack_discount_forfeited; lo que recibe la tienda no cambia.
-- Solo agrega columnas nulas o con valor por defecto constante (no reescriben la tabla); es idempotente.
ALTER TABLE parts.purchase_order ADD COLUMN IF NOT EXISTS refund_amount numeric(14, 0);
ALTER TABLE parts.purchase_order ADD COLUMN IF NOT EXISTS pack_discount_lost numeric(14, 0) NOT NULL DEFAULT 0;
ALTER TABLE parts.purchase_order ADD COLUMN IF NOT EXISTS pack_discount_forfeited numeric(14, 0) NOT NULL DEFAULT 0;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'purchase_order_pack_discount_ck') THEN
        ALTER TABLE parts.purchase_order ADD CONSTRAINT purchase_order_pack_discount_ck
            CHECK (pack_discount_lost >= 0 AND pack_discount_forfeited >= 0
                AND (refund_amount IS NULL OR refund_amount >= 0));
    END IF;
END $$;
