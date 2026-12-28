-- Preguntas públicas en la ficha del anuncio: cualquiera con sesión pregunta, el vendedor responde y ambas quedan
-- visibles para todos. La moderación automática retiene teléfonos, correos, enlaces, invitaciones a otras apps y
-- frases de estafa comunes (HELD / answer_held) para revisión en el backoffice; el vendedor puede ocultar (HIDDEN).
CREATE TABLE listing.listing_question (
    id                  uuid          NOT NULL,
    listing_id          uuid          NOT NULL REFERENCES listing.listing (id) ON DELETE CASCADE,
    seller_id           uuid          NOT NULL,
    asker_id            uuid          NOT NULL,
    question            varchar(500)  NOT NULL,
    status              varchar(20)   NOT NULL,
    hold_reasons        varchar(100),
    answer              varchar(1000),
    answered_at         timestamptz,
    answer_held         boolean       NOT NULL DEFAULT false,
    answer_hold_reasons varchar(100),
    report_count        integer       NOT NULL DEFAULT 0,
    last_report_reason  varchar(200),
    reported_at         timestamptz,
    reviewed_by         varchar(255),
    reviewed_at         timestamptz,
    created_at          timestamptz   NOT NULL,
    updated_at          timestamptz   NOT NULL,
    version             bigint        NOT NULL DEFAULT 0,
    CONSTRAINT listing_question_pkey PRIMARY KEY (id),
    CONSTRAINT listing_question_status_ck CHECK (status IN ('PUBLISHED', 'HELD', 'HIDDEN', 'REMOVED'))
);
CREATE INDEX ix_listing_question_listing ON listing.listing_question (listing_id, status, created_at);
CREATE INDEX ix_listing_question_asker ON listing.listing_question (asker_id, created_at);
CREATE INDEX ix_listing_question_review ON listing.listing_question (created_at)
    WHERE status = 'HELD' OR answer_held OR report_count > 0;

-- Aviso al vendedor (pregunta nueva) y al que preguntó (respuesta). Incluye PARTS_ORDER del marketplace (V87).
ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck;
ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck CHECK (type IN ('AVAILABILITY_CHECK',
    'LISTING_PAUSED', 'SAVED_SEARCH_MATCH', 'PRICE_DROP', 'REFERRAL_REWARD', 'FEATURED_GRANTED',
    'CREDIT_APPLICATION_RECEIVED', 'CREDIT_DECISION', 'LISTING_REGISTRY_CHECKED', 'LISTING_RETURNED',
    'TRUST_SEAL_EXPIRED', 'VERIFICATION_ORDER', 'COVERAGE', 'WHATSAPP_HANDOFF', 'GARAGE_REMINDER', 'PARTS_ORDER',
    'LISTING_QUESTION'));
