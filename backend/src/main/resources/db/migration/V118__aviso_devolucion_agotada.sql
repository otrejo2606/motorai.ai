-- Pagos: aviso en la bandeja al personal de Motoria cuando una devolución agota sus reintentos. Amplía la restricción
-- vigente del tipo de notificación sin lista fija (como V101 y V112).
DO $$
DECLARE
    def text;
    codes text[];
BEGIN
    SELECT pg_get_constraintdef(oid) INTO def FROM pg_constraint WHERE conname = 'notification_type_ck';
    IF def IS NOT NULL THEN
        SELECT array_agg(DISTINCT m[1]) INTO codes FROM regexp_matches(def, '''([A-Z0-9_]+)''', 'g') AS m;
        IF NOT codes @> ARRAY['PAYMENT_REFUND_ALERT'] THEN
            SELECT array_agg(DISTINCT c ORDER BY c) INTO codes FROM unnest(codes || ARRAY['PAYMENT_REFUND_ALERT']) AS c;
            EXECUTE 'ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck';
            EXECUTE 'ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck CHECK (type IN ('
                || (SELECT string_agg(quote_literal(c), ', ') FROM unnest(codes) AS c) || '))';
        END IF;
    END IF;
END $$;
