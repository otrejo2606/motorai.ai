-- add-cobros-motoria (F5a): charges of Motoria's own fees. A service with a direct cost for Motoria (the registry
-- report of "que Motoria lo obtenga", a certification inspection) is delivered only once its charge is paid.
-- Card data never reaches Motoria (hosted checkout) and raw webhook payloads are not stored.

CREATE SCHEMA IF NOT EXISTS payment;

CREATE TABLE payment.charge (
    id              uuid           NOT NULL,
    purpose         varchar(30)    NOT NULL,
    reference_id    uuid           NOT NULL,
    payer_id        uuid           NOT NULL,
    amount          numeric(12, 2) NOT NULL,
    currency        varchar(3)     NOT NULL,
    description     varchar(140)   NOT NULL,
    status          varchar(20)    NOT NULL,
    provider        varchar(30)    NOT NULL,
    provider_ref    varchar(120),
    checkout_url    varchar(1000),
    expires_at      timestamptz    NOT NULL,
    paid_at         timestamptz,
    closed_at       timestamptz,
    refund_reason   varchar(300),
    refunded_at     timestamptz,
    version         bigint         NOT NULL DEFAULT 0,
    created_at      timestamptz    NOT NULL,
    created_by      varchar(255)   NOT NULL,
    updated_at      timestamptz    NOT NULL,
    updated_by      varchar(255)   NOT NULL,
    CONSTRAINT charge_pkey PRIMARY KEY (id),
    CONSTRAINT charge_amount_ck CHECK (amount > 0),
    CONSTRAINT charge_currency_ck CHECK (currency IN ('CRC', 'USD')),
    CONSTRAINT charge_purpose_ck CHECK (purpose IN ('REGISTRY_REQUEST', 'INSPECTION')),
    CONSTRAINT charge_status_ck CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'EXPIRED', 'REFUND_PENDING', 'REFUNDED')),
    CONSTRAINT charge_paid_at_ck CHECK (status NOT IN ('PAID', 'REFUND_PENDING', 'REFUNDED') OR paid_at IS NOT NULL),
    CONSTRAINT charge_refund_reason_ck CHECK (status NOT IN ('REFUND_PENDING', 'REFUNDED') OR refund_reason IS NOT NULL)
);

-- One live charge per service request: a second checkout for the same request is refused.
CREATE UNIQUE INDEX ux_charge_open_reference
    ON payment.charge (purpose, reference_id)
    WHERE status IN ('PENDING', 'PAID', 'REFUND_PENDING');
CREATE UNIQUE INDEX ux_charge_provider_ref ON payment.charge (provider, provider_ref) WHERE provider_ref IS NOT NULL;
CREATE INDEX ix_charge_status ON payment.charge (status, expires_at);
CREATE INDEX ix_charge_payer ON payment.charge (payer_id, created_at);

-- Each provider event once; the outcome is the trail of every money movement.
CREATE TABLE payment.provider_event (
    id           uuid           NOT NULL,
    provider     varchar(30)    NOT NULL,
    event_id     varchar(120)   NOT NULL,
    charge_id    uuid,
    type         varchar(20)    NOT NULL,
    amount       numeric(12, 2),
    currency     varchar(3),
    outcome      varchar(30)    NOT NULL,
    received_at  timestamptz    NOT NULL,
    CONSTRAINT provider_event_pkey PRIMARY KEY (id),
    CONSTRAINT provider_event_provider_event_key UNIQUE (provider, event_id),
    CONSTRAINT provider_event_charge_fk FOREIGN KEY (charge_id) REFERENCES payment.charge (id),
    CONSTRAINT provider_event_outcome_ck CHECK (outcome IN ('PAID', 'FAILED', 'LATE_PAYMENT_REFUND',
        'SERVICE_UNAVAILABLE_REFUND', 'AMOUNT_MISMATCH_REFUND', 'RECONCILIATION_REQUIRED', 'IGNORED'))
);

CREATE INDEX ix_provider_event_charge ON payment.provider_event (charge_id, received_at);

-- "Que Motoria lo obtenga": the request waits for its payment before reaching the backoffice queue.
ALTER TABLE vehicle.registry_request ADD COLUMN charge_id uuid;
ALTER TABLE vehicle.registry_request
    ADD CONSTRAINT registry_request_status_ck CHECK (status IN ('AWAITING_PAYMENT', 'PENDING', 'FULFILLED', 'CANCELLED'));
DROP INDEX IF EXISTS vehicle.ux_registry_request_pending_vehicle;
CREATE UNIQUE INDEX ux_registry_request_pending_vehicle
    ON vehicle.registry_request (vehicle_id)
    WHERE status IN ('AWAITING_PAYMENT', 'PENDING');

-- Certification: the inspection waits for its payment before the analysis or the appointment.
ALTER TABLE inspection.inspection ADD COLUMN charge_id uuid;
ALTER TABLE inspection.inspection DROP CONSTRAINT inspection_status_check;
ALTER TABLE inspection.inspection
    ADD CONSTRAINT inspection_status_check CHECK (status IN ('AWAITING_PAYMENT', 'AWAITING_APPOINTMENT', 'SCHEDULED',
        'CAPTURING', 'ANALYZING', 'IN_REVIEW', 'COMPLETED', 'REJECTED', 'CANCELLED'));
DROP INDEX IF EXISTS inspection.ux_inspection_active_listing;
CREATE UNIQUE INDEX ux_inspection_active_listing
    ON inspection.inspection (listing_id)
    WHERE status IN ('AWAITING_PAYMENT', 'AWAITING_APPOINTMENT', 'SCHEDULED', 'CAPTURING', 'ANALYZING', 'IN_REVIEW');
