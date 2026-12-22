-- add-modulo-notarios: V100 (gama alta) redefinió charge_purpose_ck con una lista fija y dejó fuera NOTARY_FEES
-- (cobro en línea de los gastos del traspaso, V99). Se vuelve a agregar sin tocar los demás valores; lo mismo con
-- NOTARY_CASE en notification_type_ck por si una migración futura repite el patrón. Idempotente.
-- Nota para próximas migraciones: amplíe estas restricciones leyendo la definición vigente (como aquí), no con una
-- lista fija.
DO $$
DECLARE
    def text;
BEGIN
    SELECT pg_get_constraintdef(oid) INTO def FROM pg_constraint WHERE conname = 'charge_purpose_ck';
    IF def IS NOT NULL AND position('''NOTARY_FEES''' IN def) = 0 THEN
        def := regexp_replace(def, '\]\)::text\[\]', ', ''NOTARY_FEES''::character varying])::text[]');
        EXECUTE 'ALTER TABLE payment.charge DROP CONSTRAINT charge_purpose_ck';
        EXECUTE 'ALTER TABLE payment.charge ADD CONSTRAINT charge_purpose_ck ' || def;
    END IF;
    SELECT pg_get_constraintdef(oid) INTO def FROM pg_constraint WHERE conname = 'notification_type_ck';
    IF def IS NOT NULL AND position('''NOTARY_CASE''' IN def) = 0 THEN
        def := regexp_replace(def, '\]\)::text\[\]', ', ''NOTARY_CASE''::character varying])::text[]');
        EXECUTE 'ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck';
        EXECUTE 'ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck ' || def;
    END IF;
END $$;
