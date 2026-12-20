-- add-whatsapp-asistente: canal oficial de WhatsApp (Cloud API de Meta o simulador), conversaciones con el asistente y
-- con operadores del backoffice, ventana de atención de 24 h, consentimiento de mensajes proactivos (Ley 8968) y
-- enlaces de cada conversación con órdenes de verificación, solicitudes a aliados y casos de avería.
-- Los textos se guardan para la atención; nunca se escriben en los registros de la aplicación.

ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck;
ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck CHECK (type IN ('AVAILABILITY_CHECK',
    'LISTING_PAUSED', 'SAVED_SEARCH_MATCH', 'PRICE_DROP', 'REFERRAL_REWARD', 'FEATURED_GRANTED',
    'CREDIT_APPLICATION_RECEIVED', 'CREDIT_DECISION', 'LISTING_REGISTRY_CHECKED', 'LISTING_RETURNED',
    'TRUST_SEAL_EXPIRED', 'VERIFICATION_ORDER', 'COVERAGE', 'WHATSAPP_HANDOFF'));

CREATE SCHEMA IF NOT EXISTS messaging;

-- Una conversación por número de WhatsApp (wa_id: solo dígitos con código de país, como lo entrega Meta).
CREATE TABLE messaging.conversation (
    id               uuid          NOT NULL,
    wa_id            varchar(20)   NOT NULL,
    profile_name     varchar(120),
    user_id          uuid,
    state            varchar(10)   NOT NULL,
    assigned_to      varchar(255),
    last_inbound_at  timestamptz,
    last_outbound_at timestamptz,
    bot_flow         varchar(30),
    bot_data         varchar(1000),
    unknown_count    integer       NOT NULL DEFAULT 0,
    handoff_at       timestamptz,
    handoff_reason   varchar(200),
    closed_at        timestamptz,
    version          bigint        NOT NULL DEFAULT 0,
    created_at       timestamptz   NOT NULL,
    created_by       varchar(255)  NOT NULL,
    updated_at       timestamptz   NOT NULL,
    updated_by       varchar(255)  NOT NULL,
    CONSTRAINT conversation_pkey PRIMARY KEY (id),
    CONSTRAINT conversation_wa_id_uk UNIQUE (wa_id),
    CONSTRAINT conversation_wa_id_ck CHECK (wa_id ~ '^[0-9]{8,20}$'),
    CONSTRAINT conversation_state_ck CHECK (state IN ('BOT', 'HUMAN', 'CLOSED')),
    CONSTRAINT conversation_unknown_ck CHECK (unknown_count >= 0),
    CONSTRAINT conversation_closed_ck CHECK (state <> 'CLOSED' OR closed_at IS NOT NULL),
    CONSTRAINT conversation_human_ck CHECK (state <> 'HUMAN' OR handoff_at IS NOT NULL)
);
CREATE INDEX conversation_state_ix ON messaging.conversation (state, last_inbound_at DESC);
CREATE INDEX conversation_user_ix ON messaging.conversation (user_id) WHERE user_id IS NOT NULL;

-- Mensajes entrantes y salientes. wa_message_id es el id de Meta (wamid...) y hace idempotente el webhook.
CREATE TABLE messaging.message (
    id              uuid          NOT NULL,
    conversation_id uuid          NOT NULL,
    direction       varchar(3)    NOT NULL,
    type            varchar(12)   NOT NULL,
    author          varchar(10)   NOT NULL,
    body            varchar(4096),
    template_name   varchar(100),
    wa_message_id   varchar(128),
    status          varchar(10)   NOT NULL,
    error_code      varchar(40),
    operator        varchar(255),
    sent_at         timestamptz   NOT NULL,
    status_at       timestamptz   NOT NULL,
    created_at      timestamptz   NOT NULL,
    created_by      varchar(255)  NOT NULL,
    updated_at      timestamptz   NOT NULL,
    updated_by      varchar(255)  NOT NULL,
    CONSTRAINT message_pkey PRIMARY KEY (id),
    CONSTRAINT message_conversation_fk FOREIGN KEY (conversation_id) REFERENCES messaging.conversation (id),
    CONSTRAINT message_direction_ck CHECK (direction IN ('IN', 'OUT')),
    CONSTRAINT message_type_ck CHECK (type IN ('TEXT', 'TEMPLATE', 'INTERACTIVE', 'OTHER')),
    CONSTRAINT message_author_ck CHECK (author IN ('CUSTOMER', 'BOT', 'OPERATOR', 'SYSTEM')),
    CONSTRAINT message_status_ck CHECK (status IN ('RECEIVED', 'QUEUED', 'SENT', 'DELIVERED', 'READ', 'FAILED')),
    CONSTRAINT message_in_ck CHECK (direction <> 'IN' OR (author = 'CUSTOMER' AND status = 'RECEIVED')),
    CONSTRAINT message_template_ck CHECK (type <> 'TEMPLATE' OR template_name IS NOT NULL)
);
CREATE UNIQUE INDEX message_wa_id_uk ON messaging.message (wa_message_id) WHERE wa_message_id IS NOT NULL;
CREATE INDEX message_conversation_ix ON messaging.message (conversation_id, created_at);

-- Consentimiento para mensajes proactivos (Ley 8968): libro de solo inserción; vale el último registro del número.
CREATE TABLE messaging.consent (
    id          uuid          NOT NULL,
    wa_id       varchar(20)   NOT NULL,
    user_id     uuid,
    granted     boolean       NOT NULL,
    version     varchar(20)   NOT NULL,
    source      varchar(12)   NOT NULL,
    evidence    varchar(300),
    recorded_at timestamptz   NOT NULL,
    created_at  timestamptz   NOT NULL,
    created_by  varchar(255)  NOT NULL,
    updated_at  timestamptz   NOT NULL,
    updated_by  varchar(255)  NOT NULL,
    CONSTRAINT consent_pkey PRIMARY KEY (id),
    CONSTRAINT consent_source_ck CHECK (source IN ('WHATSAPP', 'PORTAL', 'BACKOFFICE'))
);
CREATE INDEX consent_wa_id_ix ON messaging.consent (wa_id, recorded_at DESC);

-- Enlaces de la conversación con objetos de otros módulos (solo ids y códigos; sin claves foráneas entre esquemas).
CREATE TABLE messaging.conversation_link (
    id              uuid          NOT NULL,
    conversation_id uuid          NOT NULL,
    kind            varchar(20)   NOT NULL,
    ref_id          uuid          NOT NULL,
    code            varchar(20)   NOT NULL,
    created_at      timestamptz   NOT NULL,
    created_by      varchar(255)  NOT NULL,
    updated_at      timestamptz   NOT NULL,
    updated_by      varchar(255)  NOT NULL,
    CONSTRAINT conversation_link_pkey PRIMARY KEY (id),
    CONSTRAINT conversation_link_conversation_fk FOREIGN KEY (conversation_id) REFERENCES messaging.conversation (id),
    CONSTRAINT conversation_link_kind_ck CHECK (kind IN ('VERIFICATION_ORDER', 'PARTNER_REQUEST', 'CLAIM')),
    CONSTRAINT conversation_link_uk UNIQUE (conversation_id, kind, ref_id)
);
CREATE INDEX conversation_link_ref_ix ON messaging.conversation_link (kind, ref_id);
