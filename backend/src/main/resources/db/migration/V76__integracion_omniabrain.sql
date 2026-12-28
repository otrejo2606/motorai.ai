-- add-integracion-omniabrain: base de la integración con OmniaBrain (sistema de registro de contratos, facturación
-- electrónica, cobro, liquidaciones y tickets de reclamos). Motoria guarda solo referencias y el estado que necesita
-- para operar (diseño D1). Formato y endpoints definitivos: pendientes de la documentación de OmniaBrain (puerta 0.1).

CREATE SCHEMA IF NOT EXISTS integration;

-- Bandeja de salida transaccional (diseño D7). Cada evento se escribe en la misma transacción del cambio que lo origina
-- y una tarea lo envía con reintentos de espera creciente. La clave de idempotencia evita registrar dos veces el mismo
-- hecho. MANUAL: el adaptador manual no envía nada; el evento queda para la carga manual en OmniaBrain.
CREATE TABLE integration.omniabrain_outbox (
    id               uuid          NOT NULL,
    event_type       varchar(60)   NOT NULL,
    schema_version   integer       NOT NULL DEFAULT 1,
    idempotency_key  varchar(200)  NOT NULL,
    reference        varchar(120),
    payload_json     text          NOT NULL,
    status           varchar(12)   NOT NULL,
    adapter          varchar(20)   NOT NULL,
    attempts         integer       NOT NULL DEFAULT 0,
    next_attempt_at  timestamptz   NOT NULL,
    locked_until     timestamptz,
    last_error       varchar(500),
    external_ref     varchar(120),
    occurred_at      timestamptz   NOT NULL,
    sent_at          timestamptz,
    confirmed_at     timestamptz,
    version          bigint        NOT NULL DEFAULT 0,
    created_at       timestamptz   NOT NULL,
    created_by       varchar(255)  NOT NULL,
    updated_at       timestamptz   NOT NULL,
    updated_by       varchar(255)  NOT NULL,
    CONSTRAINT omniabrain_outbox_pkey PRIMARY KEY (id),
    CONSTRAINT omniabrain_outbox_idempotency_uk UNIQUE (idempotency_key),
    CONSTRAINT omniabrain_outbox_status_ck CHECK (status IN ('PENDING', 'MANUAL', 'SENT', 'CONFIRMED', 'FAILED', 'DEAD')),
    CONSTRAINT omniabrain_outbox_attempts_ck CHECK (attempts >= 0),
    CONSTRAINT omniabrain_outbox_sent_ck CHECK (status NOT IN ('SENT') OR sent_at IS NOT NULL),
    CONSTRAINT omniabrain_outbox_confirmed_ck CHECK (status <> 'CONFIRMED' OR confirmed_at IS NOT NULL)
);
CREATE INDEX omniabrain_outbox_due_ix ON integration.omniabrain_outbox (next_attempt_at)
    WHERE status IN ('PENDING', 'FAILED');
CREATE INDEX omniabrain_outbox_status_ix ON integration.omniabrain_outbox (status, created_at DESC);
CREATE INDEX omniabrain_outbox_sent_ix ON integration.omniabrain_outbox (sent_at) WHERE status = 'SENT';

-- Registro de idempotencia de los webhooks entrantes: cada evento de OmniaBrain se procesa una sola vez.
CREATE TABLE integration.omniabrain_inbound_receipt (
    event_id     varchar(120)  NOT NULL,
    event_type   varchar(60)   NOT NULL,
    outcome      varchar(20)   NOT NULL,
    received_at  timestamptz   NOT NULL,
    CONSTRAINT omniabrain_inbound_receipt_pkey PRIMARY KEY (event_id)
);

-- Bitácora de la integración (diseño D7 y D8, Ley 8968): cada envío, cada webhook recibido o rechazado y cada acción
-- manual de un operador. Sin datos personales: solo tipos, referencias, resultado y un detalle técnico corto.
CREATE TABLE integration.omniabrain_log (
    id          uuid          NOT NULL,
    at          timestamptz   NOT NULL,
    direction   varchar(10)   NOT NULL,
    event_type  varchar(60),
    event_id    varchar(120),
    reference   varchar(120),
    outcome     varchar(24)   NOT NULL,
    detail      varchar(500),
    actor       varchar(255)  NOT NULL,
    CONSTRAINT omniabrain_log_pkey PRIMARY KEY (id),
    CONSTRAINT omniabrain_log_direction_ck CHECK (direction IN ('INBOUND', 'OUTBOUND', 'OPERATOR'))
);
CREATE INDEX omniabrain_log_at_ix ON integration.omniabrain_log (at DESC);
CREATE INDEX omniabrain_log_direction_ix ON integration.omniabrain_log (direction, at DESC);

-- Alertas de la conciliación diaria: eventos enviados sin confirmar después del plazo y eventos agotados (DEAD).
CREATE TABLE integration.omniabrain_alert (
    id           uuid          NOT NULL,
    kind         varchar(20)   NOT NULL,
    outbox_id    uuid          NOT NULL,
    event_type   varchar(60)   NOT NULL,
    reference    varchar(120),
    detail       varchar(500),
    created_at   timestamptz   NOT NULL,
    resolved_at  timestamptz,
    resolved_by  varchar(255),
    CONSTRAINT omniabrain_alert_pkey PRIMARY KEY (id),
    CONSTRAINT omniabrain_alert_kind_ck CHECK (kind IN ('UNCONFIRMED', 'DEAD')),
    CONSTRAINT omniabrain_alert_uk UNIQUE (kind, outbox_id),
    CONSTRAINT omniabrain_alert_outbox_fk FOREIGN KEY (outbox_id) REFERENCES integration.omniabrain_outbox (id)
);
CREATE INDEX omniabrain_alert_open_ix ON integration.omniabrain_alert (created_at DESC) WHERE resolved_at IS NULL;

-- Derechos de cada agencia según su contrato en OmniaBrain (diseño D2): referencia, estado, plan, límites y vigencia.
-- dealer_id es el usuario con rol DEALER. Sin fila: la agencia no tiene contrato registrado y no se restringe.
CREATE TABLE integration.agency_contract (
    dealer_id      uuid          NOT NULL,
    contract_ref   varchar(120)  NOT NULL,
    status         varchar(10)   NOT NULL,
    plan           varchar(60),
    max_listings   integer,
    limits_json    varchar(2000),
    period_end     timestamptz,
    last_event_at  timestamptz,
    source         varchar(12)   NOT NULL,
    version        bigint        NOT NULL DEFAULT 0,
    created_at     timestamptz   NOT NULL,
    created_by     varchar(255)  NOT NULL,
    updated_at     timestamptz   NOT NULL,
    updated_by     varchar(255)  NOT NULL,
    CONSTRAINT agency_contract_pkey PRIMARY KEY (dealer_id),
    CONSTRAINT agency_contract_status_ck CHECK (status IN ('ACTIVE', 'SUSPENDED', 'ENDED')),
    CONSTRAINT agency_contract_source_ck CHECK (source IN ('OMNIABRAIN', 'MANUAL', 'SIMULATOR')),
    CONSTRAINT agency_contract_max_ck CHECK (max_listings IS NULL OR max_listings >= 0)
);

-- Comprobante electrónico del cobro y nota de crédito del reembolso, emitidos por OmniaBrain (diseño D3).
ALTER TABLE payment.charge ADD COLUMN invoice_key varchar(60);
ALTER TABLE payment.charge ADD COLUMN invoice_url varchar(1000);
ALTER TABLE payment.charge ADD COLUMN credit_note_key varchar(60);
ALTER TABLE payment.charge ADD COLUMN credit_note_url varchar(1000);
