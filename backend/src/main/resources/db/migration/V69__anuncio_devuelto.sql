-- Revision del anuncio en el backoffice: el analista devuelve el anuncio al vendedor con un motivo (aviso LISTING_RETURNED).
ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck;
ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck CHECK (type IN ('AVAILABILITY_CHECK',
    'LISTING_PAUSED', 'SAVED_SEARCH_MATCH', 'PRICE_DROP', 'REFERRAL_REWARD', 'FEATURED_GRANTED',
    'CREDIT_APPLICATION_RECEIVED', 'CREDIT_DECISION', 'LISTING_REGISTRY_CHECKED', 'LISTING_RETURNED'));
