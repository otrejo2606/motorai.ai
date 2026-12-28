-- add-gama-alta-coleccion: avisos de la bandeja para la reserva con depósito pagada (vendedor y comprador), la
-- decisión del depósito (devuelto o aplicado) y la solicitud al asesor (asesores y acuse al comprador).
-- Se agregan a la restricción notification_type_ck VIGENTE leyendo su definición (como V98 y V101), sin lista fija:
-- se toman todos los códigos que ya admite, se suman los nuevos y se vuelve a crear. Así funciona sea cual sea la
-- forma en que PostgreSQL muestre la definición (IN (...) o = ANY (ARRAY[...])). Idempotente.
DO $$
DECLARE
    def text;
    codes text[];
BEGIN
    SELECT pg_get_constraintdef(oid) INTO def FROM pg_constraint WHERE conname = 'notification_type_ck';
    IF def IS NULL THEN
        RETURN;
    END IF;
    SELECT array_agg(DISTINCT m[1]) INTO codes FROM regexp_matches(def, '''([A-Z0-9_]+)''', 'g') AS m;
    IF codes @> ARRAY['HIGH_END_RESERVATION', 'HIGH_END_DEPOSIT_DECISION', 'HIGH_END_ADVISOR_REQUEST'] THEN
        RETURN;
    END IF;
    SELECT array_agg(DISTINCT c ORDER BY c) INTO codes
    FROM unnest(codes || ARRAY['HIGH_END_RESERVATION', 'HIGH_END_DEPOSIT_DECISION', 'HIGH_END_ADVISOR_REQUEST']) AS c;
    EXECUTE 'ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck';
    EXECUTE 'ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck CHECK (type IN ('
        || (SELECT string_agg(quote_literal(c), ', ') FROM unnest(codes) AS c) || '))';
END $$;
