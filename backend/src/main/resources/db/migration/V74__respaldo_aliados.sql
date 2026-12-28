-- add-respaldo-aliados (piloto con adaptador manual): seguro, garantía mecánica y financiamiento con aliados, averías,
-- convenios con remuneración, atribución y conciliación mensual, y la garantía incluida en la certificación (D11).
-- Motoria no emite pólizas ni asume reparaciones (D1): guarda solicitudes, consentimientos, estados y documentos del aliado.

ALTER TABLE payment.charge DROP CONSTRAINT IF EXISTS charge_purpose_ck;
ALTER TABLE payment.charge ADD CONSTRAINT charge_purpose_ck
    CHECK (purpose IN ('REGISTRY_REQUEST', 'INSPECTION', 'PROMOTION', 'LISTING_PUBLICATION', 'VERIFICATION_ORDER',
                       'INCLUDED_WARRANTY'));

ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck;
ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck CHECK (type IN ('AVAILABILITY_CHECK',
    'LISTING_PAUSED', 'SAVED_SEARCH_MATCH', 'PRICE_DROP', 'REFERRAL_REWARD', 'FEATURED_GRANTED',
    'CREDIT_APPLICATION_RECEIVED', 'CREDIT_DECISION', 'LISTING_REGISTRY_CHECKED', 'LISTING_RETURNED',
    'TRUST_SEAL_EXPIRED', 'VERIFICATION_ORDER', 'COVERAGE'));

CREATE SCHEMA IF NOT EXISTS coverage;

-- Aliados: aseguradora (o canal autorizado), proveedor de garantías, banco. bank_id enlaza con financing.bank.
CREATE TABLE coverage.partner (
    id             uuid         NOT NULL,
    name           varchar(120) NOT NULL,
    type           varchar(20)  NOT NULL,
    contact_email  varchar(254),
    whatsapp       varchar(30),
    portal_url     varchar(500),
    claims_channel varchar(200),
    bank_id        uuid,
    demo           boolean      NOT NULL DEFAULT false,
    active         boolean      NOT NULL DEFAULT true,
    version        bigint       NOT NULL DEFAULT 0,
    created_at     timestamptz  NOT NULL,
    created_by     varchar(255) NOT NULL,
    updated_at     timestamptz  NOT NULL,
    updated_by     varchar(255) NOT NULL,
    CONSTRAINT partner_pkey PRIMARY KEY (id),
    CONSTRAINT partner_type_ck CHECK (type IN ('INSURER', 'WARRANTY_PROVIDER', 'BANK')),
    CONSTRAINT partner_portal_ck CHECK (portal_url IS NULL OR portal_url ~* '^https?://'),
    CONSTRAINT partner_bank_ck CHECK (bank_id IS NULL OR type = 'BANK')
);
CREATE UNIQUE INDEX partner_bank_uk ON coverage.partner (bank_id) WHERE bank_id IS NOT NULL;

-- Convenio por aliado y producto (D5). Sin firma no se reconoce remuneración; en seguros, tampoco sin cumplimiento.
CREATE TABLE coverage.agreement (
    id                     uuid          NOT NULL,
    partner_id             uuid          NOT NULL REFERENCES coverage.partner (id),
    product                varchar(20)   NOT NULL,
    reference              varchar(60),
    signed_at              timestamptz,
    valid_from             date          NOT NULL,
    valid_until            date,
    attribution_days       integer       NOT NULL DEFAULT 30,
    compliance_approved_at timestamptz,
    currency               varchar(3)    NOT NULL DEFAULT 'USD',
    notes                  varchar(1000),
    active                 boolean       NOT NULL DEFAULT true,
    version                bigint        NOT NULL DEFAULT 0,
    created_at             timestamptz   NOT NULL,
    created_by             varchar(255)  NOT NULL,
    updated_at             timestamptz   NOT NULL,
    updated_by             varchar(255)  NOT NULL,
    CONSTRAINT agreement_pkey PRIMARY KEY (id),
    CONSTRAINT agreement_product_ck CHECK (product IN ('INSURANCE', 'WARRANTY', 'FINANCING')),
    CONSTRAINT agreement_window_ck CHECK (attribution_days BETWEEN 1 AND 365),
    CONSTRAINT agreement_validity_ck CHECK (valid_until IS NULL OR valid_until >= valid_from),
    CONSTRAINT agreement_currency_ck CHECK (currency IN ('CRC', 'USD'))
);
CREATE INDEX agreement_partner_ix ON coverage.agreement (partner_id, product);

CREATE TABLE coverage.remuneration_rule (
    id            uuid          NOT NULL,
    agreement_id  uuid          NOT NULL REFERENCES coverage.agreement (id) ON DELETE CASCADE,
    event         varchar(30)   NOT NULL,
    mode          varchar(10)   NOT NULL,
    amount        numeric(12, 2),
    percent       numeric(7, 4),
    min_amount    numeric(12, 2),
    max_amount    numeric(12, 2),
    deduct_advance boolean      NOT NULL DEFAULT false,
    created_at    timestamptz   NOT NULL,
    created_by    varchar(255)  NOT NULL,
    updated_at    timestamptz   NOT NULL,
    updated_by    varchar(255)  NOT NULL,
    CONSTRAINT remuneration_rule_pkey PRIMARY KEY (id),
    CONSTRAINT remuneration_rule_event_ck CHECK (event IN ('BASIC_CONTACT', 'QUALIFIED_CONTACT',
        'TRUST_VERIFIED_CONTACT', 'COMPLETE_APPLICATION', 'CLOSING', 'RENEWAL')),
    CONSTRAINT remuneration_rule_mode_ck CHECK ((mode = 'FIXED' AND amount IS NOT NULL AND amount >= 0)
        OR (mode = 'PERCENT' AND percent IS NOT NULL AND percent >= 0 AND percent <= 100)),
    CONSTRAINT remuneration_rule_range_ck CHECK (min_amount IS NULL OR max_amount IS NULL OR max_amount >= min_amount)
);
CREATE UNIQUE INDEX remuneration_rule_event_uk ON coverage.remuneration_rule (agreement_id, event);

-- Solicitud a aliado (D2): una abierta por comprador, vehículo y producto.
CREATE TABLE coverage.partner_request (
    id                     uuid          NOT NULL,
    code                   varchar(9)    NOT NULL,
    product                varchar(20)   NOT NULL,
    status                 varchar(25)   NOT NULL,
    buyer_id               uuid          NOT NULL,
    partner_id             uuid          NOT NULL REFERENCES coverage.partner (id),
    agreement_id           uuid          REFERENCES coverage.agreement (id),
    vehicle_key            varchar(120)  NOT NULL,
    listing_id             uuid,
    external_url           varchar(500),
    verification_order_id  uuid,
    credit_application_id  uuid,
    vehicle_plate          varchar(12),
    vehicle_vin_partial    varchar(8),
    vehicle_brand          varchar(80),
    vehicle_model          varchar(80),
    vehicle_year           integer,
    vehicle_mileage        integer,
    vehicle_captured_at    timestamptz   NOT NULL,
    contact_type           varchar(30),
    consent_version        varchar(20)   NOT NULL,
    consented_at           timestamptz   NOT NULL,
    recorded_failures      varchar(500),
    partner_decision_note  varchar(1000),
    status_note            varchar(1000),
    attribution_until      timestamptz   NOT NULL,
    prior_customer         boolean       NOT NULL DEFAULT false,
    closed_at              timestamptz,
    closing_amount         numeric(14, 2),
    closing_currency       varchar(3),
    source                 varchar(20)   NOT NULL DEFAULT 'BUYER',
    version                bigint        NOT NULL DEFAULT 0,
    created_at             timestamptz   NOT NULL,
    created_by             varchar(255)  NOT NULL,
    updated_at             timestamptz   NOT NULL,
    updated_by             varchar(255)  NOT NULL,
    CONSTRAINT partner_request_pkey PRIMARY KEY (id),
    CONSTRAINT partner_request_code_uk UNIQUE (code),
    CONSTRAINT partner_request_code_ck CHECK (code ~ '^MOT-[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{5}$'),
    CONSTRAINT partner_request_product_ck CHECK (product IN ('INSURANCE', 'WARRANTY', 'FINANCING')),
    CONSTRAINT partner_request_status_ck CHECK (
        (product = 'INSURANCE' AND status IN ('REQUESTED', 'SENT', 'QUOTED', 'ACCEPTED', 'ISSUED',
            'DECLINED_BY_PARTNER', 'DECLINED_BY_BUYER', 'EXPIRED', 'CANCELLED'))
        OR (product = 'WARRANTY' AND status IN ('REQUESTED', 'ELIGIBILITY_CHECK', 'OFFERED', 'ACCEPTED', 'ACTIVE',
            'DECLINED_BY_PARTNER', 'DECLINED_BY_BUYER', 'EXPIRED', 'CANCELLED'))
        OR (product = 'FINANCING' AND status IN ('SENT', 'IN_REVIEW', 'PREAPPROVED', 'DISBURSED',
            'DECLINED_BY_PARTNER', 'DECLINED_BY_BUYER', 'EXPIRED', 'CANCELLED'))),
    CONSTRAINT partner_request_link_ck CHECK (external_url IS NULL OR external_url ~* '^https?://'),
    CONSTRAINT partner_request_offer_ck CHECK (product <> 'WARRANTY' OR recorded_failures IS NULL
        OR status IN ('REQUESTED', 'ELIGIBILITY_CHECK', 'DECLINED_BY_PARTNER', 'DECLINED_BY_BUYER', 'EXPIRED',
                      'CANCELLED')
        OR partner_decision_note IS NOT NULL),
    CONSTRAINT partner_request_source_ck CHECK (source IN ('BUYER', 'CREDIT_APPLICATION', 'INCLUDED_UPGRADE'))
);
CREATE UNIQUE INDEX partner_request_open_uk ON coverage.partner_request (buyer_id, vehicle_key, product)
    WHERE status NOT IN ('ISSUED', 'ACTIVE', 'DISBURSED', 'DECLINED_BY_PARTNER', 'DECLINED_BY_BUYER', 'EXPIRED',
                         'CANCELLED');
CREATE UNIQUE INDEX partner_request_credit_uk ON coverage.partner_request (credit_application_id)
    WHERE credit_application_id IS NOT NULL;
CREATE INDEX partner_request_buyer_ix ON coverage.partner_request (buyer_id, created_at DESC);
CREATE INDEX partner_request_tray_ix ON coverage.partner_request (product, status, created_at);

-- Cotización del seguro o plan de garantía que entrega el aliado (el operador la carga en el piloto).
CREATE TABLE coverage.offer (
    id             uuid          NOT NULL,
    request_id     uuid          NOT NULL REFERENCES coverage.partner_request (id),
    label          varchar(160)  NOT NULL,
    coverages      varchar(500),
    plan_months    integer,
    price          numeric(12, 2) NOT NULL,
    deductible     numeric(12, 2),
    currency       varchar(3)    NOT NULL,
    valid_until    timestamptz,
    document_url   varchar(500),
    terms          varchar(2000),
    status         varchar(20)   NOT NULL,
    created_at     timestamptz   NOT NULL,
    created_by     varchar(255)  NOT NULL,
    updated_at     timestamptz   NOT NULL,
    updated_by     varchar(255)  NOT NULL,
    CONSTRAINT offer_pkey PRIMARY KEY (id),
    CONSTRAINT offer_status_ck CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'EXPIRED')),
    CONSTRAINT offer_price_ck CHECK (price >= 0),
    CONSTRAINT offer_document_ck CHECK (document_url IS NULL OR document_url ~* '^https?://'),
    CONSTRAINT offer_currency_ck CHECK (currency IN ('CRC', 'USD'))
);
CREATE INDEX offer_request_ix ON coverage.offer (request_id);

-- Póliza emitida o garantía activa: solo esto permite mostrar «Asegurado» o «Con garantía activa» (D3).
CREATE TABLE coverage.contract (
    id                    uuid          NOT NULL,
    product               varchar(20)   NOT NULL,
    request_id            uuid          REFERENCES coverage.partner_request (id),
    included_warranty_id  uuid,
    holder_id             uuid          NOT NULL,
    partner_id            uuid          REFERENCES coverage.partner (id),
    number                varchar(60)   NOT NULL,
    starts_at             timestamptz   NOT NULL,
    ends_at               timestamptz   NOT NULL,
    claims_channel        varchar(200)  NOT NULL,
    plan_months           integer,
    covered_components    varchar(200),
    premium               numeric(12, 2),
    max_claim_amount      numeric(12, 2),
    currency              varchar(3),
    waiting_days          integer       NOT NULL DEFAULT 0,
    waiting_km            integer       NOT NULL DEFAULT 0,
    start_km              integer,
    max_km                integer,
    recorded_failures     varchar(500),
    listing_id            uuid,
    vehicle_label         varchar(200),
    status                varchar(20)   NOT NULL,
    upgrade_offered       boolean       NOT NULL DEFAULT false,
    version               bigint        NOT NULL DEFAULT 0,
    created_at            timestamptz   NOT NULL,
    created_by            varchar(255)  NOT NULL,
    updated_at            timestamptz   NOT NULL,
    updated_by            varchar(255)  NOT NULL,
    CONSTRAINT contract_pkey PRIMARY KEY (id),
    CONSTRAINT contract_product_ck CHECK (product IN ('INSURANCE', 'WARRANTY')),
    CONSTRAINT contract_status_ck CHECK (status IN ('ACTIVE', 'CANCELLED', 'ENDED')),
    CONSTRAINT contract_dates_ck CHECK (ends_at > starts_at),
    CONSTRAINT contract_number_ck CHECK (length(trim(number)) > 0 AND length(trim(claims_channel)) > 0),
    CONSTRAINT contract_source_ck CHECK (request_id IS NOT NULL OR included_warranty_id IS NOT NULL)
);
CREATE UNIQUE INDEX contract_request_uk ON coverage.contract (request_id) WHERE request_id IS NOT NULL;
CREATE UNIQUE INDEX contract_included_uk ON coverage.contract (included_warranty_id) WHERE included_warranty_id IS NOT NULL;
CREATE INDEX contract_holder_ix ON coverage.contract (holder_id);

-- Caso de avería (D4), solo sobre una garantía activa.
CREATE TABLE coverage.claim_case (
    id                   uuid          NOT NULL,
    code                 varchar(11)   NOT NULL,
    contract_id          uuid          NOT NULL REFERENCES coverage.contract (id),
    buyer_id             uuid          NOT NULL,
    component            varchar(20)   NOT NULL,
    description          varchar(2000) NOT NULL,
    mileage              integer       NOT NULL,
    photo_ids            varchar(400),
    coverage_warnings    varchar(300),
    status               varchar(25)   NOT NULL,
    preexisting          boolean       NOT NULL DEFAULT false,
    preexisting_note     varchar(1000),
    decision_note        varchar(1000),
    decision_clause      varchar(200),
    authorized_amount    numeric(12, 2),
    deductible           numeric(12, 2),
    workshop             varchar(160),
    review_requested_at  timestamptz,
    status_since         timestamptz   NOT NULL,
    status_due_at        timestamptz,
    overdue              boolean       NOT NULL DEFAULT false,
    escalated_at         timestamptz,
    closed_at            timestamptz,
    version              bigint        NOT NULL DEFAULT 0,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(255)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(255)  NOT NULL,
    CONSTRAINT claim_case_pkey PRIMARY KEY (id),
    CONSTRAINT claim_case_code_uk UNIQUE (code),
    CONSTRAINT claim_case_code_ck CHECK (code ~ '^MOT-A-[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{5}$'),
    CONSTRAINT claim_case_status_ck CHECK (status IN ('REPORTED', 'IN_REVIEW', 'DIAGNOSIS', 'QUOTED', 'AUTHORIZED',
        'PARTIALLY_AUTHORIZED', 'REJECTED', 'IN_REPAIR', 'REPAIRED', 'PAID', 'CLOSED')),
    CONSTRAINT claim_case_component_ck CHECK (component IN ('ENGINE', 'TRANSMISSION', 'BRAKES', 'SUSPENSION',
        'ELECTRICAL', 'COOLING', 'OTHER')),
    CONSTRAINT claim_case_mileage_ck CHECK (mileage >= 0),
    CONSTRAINT claim_case_rejected_ck CHECK (status <> 'REJECTED' OR (decision_note IS NOT NULL AND decision_clause IS NOT NULL))
);
CREATE INDEX claim_case_buyer_ix ON coverage.claim_case (buyer_id, created_at DESC);
CREATE INDEX claim_case_tray_ix ON coverage.claim_case (status, status_due_at);

-- Línea de tiempo de solicitudes y casos, y bitácora de envíos al aliado (Ley 8968, D8).
CREATE TABLE coverage.event_log (
    id            uuid          NOT NULL,
    subject_type  varchar(20)   NOT NULL,
    subject_id    uuid          NOT NULL,
    kind          varchar(20)   NOT NULL,
    from_status   varchar(25),
    to_status     varchar(25),
    note          varchar(1000),
    recipient     varchar(160),
    actor         varchar(255)  NOT NULL,
    occurred_at   timestamptz   NOT NULL,
    CONSTRAINT event_log_pkey PRIMARY KEY (id),
    CONSTRAINT event_log_subject_ck CHECK (subject_type IN ('REQUEST', 'CLAIM', 'INCLUDED_WARRANTY')),
    CONSTRAINT event_log_kind_ck CHECK (kind IN ('STATUS', 'DATA_SENT', 'NOTE', 'OVERDUE'))
);
CREATE INDEX event_log_subject_ix ON coverage.event_log (subject_id, occurred_at);

-- Garantía incluida en la certificación (D11): el vendedor la paga con la certificación; se activa con la venta.
CREATE TABLE coverage.included_warranty (
    id                        uuid          NOT NULL,
    listing_id                uuid          NOT NULL,
    seller_id                 uuid          NOT NULL,
    status                    varchar(25)   NOT NULL,
    surcharge                 numeric(12, 2) NOT NULL,
    currency                  varchar(3)    NOT NULL,
    plan_months               integer       NOT NULL,
    terms_version             varchar(20)   NOT NULL,
    charge_id                 uuid,
    paid_at                   timestamptz,
    certification_id          uuid,
    certification_valid_until timestamptz,
    sold_at                   timestamptz,
    buyer_id                  uuid,
    contract_id               uuid,
    closed_at                 timestamptz,
    close_reason              varchar(300),
    version                   bigint        NOT NULL DEFAULT 0,
    created_at                timestamptz   NOT NULL,
    created_by                varchar(255)  NOT NULL,
    updated_at                timestamptz   NOT NULL,
    updated_by                varchar(255)  NOT NULL,
    CONSTRAINT included_warranty_pkey PRIMARY KEY (id),
    CONSTRAINT included_warranty_status_ck CHECK (status IN ('PENDING_PAYMENT', 'AWAITING_CERTIFICATION', 'ON_SALE',
        'ACTIVE', 'EXPIRED_UNSOLD', 'CANCELLED')),
    CONSTRAINT included_warranty_surcharge_ck CHECK (surcharge > 0),
    CONSTRAINT included_warranty_active_ck CHECK (status <> 'ACTIVE'
        OR (buyer_id IS NOT NULL AND sold_at IS NOT NULL AND contract_id IS NOT NULL)),
    CONSTRAINT included_warranty_on_sale_ck CHECK (status <> 'ON_SALE'
        OR (certification_id IS NOT NULL AND certification_valid_until IS NOT NULL))
);
CREATE UNIQUE INDEX included_warranty_open_uk ON coverage.included_warranty (listing_id)
    WHERE status IN ('PENDING_PAYMENT', 'AWAITING_CERTIFICATION', 'ON_SALE');
CREATE INDEX included_warranty_status_ix ON coverage.included_warranty (status);

-- Prima a pagar a la aseguradora por cada garantía incluida activada (solo con la venta).
CREATE TABLE coverage.premium_payable (
    id                    uuid          NOT NULL,
    included_warranty_id  uuid          NOT NULL REFERENCES coverage.included_warranty (id),
    partner_id            uuid          REFERENCES coverage.partner (id),
    amount                numeric(12, 2) NOT NULL,
    currency              varchar(3)    NOT NULL,
    due_at                timestamptz   NOT NULL,
    status                varchar(10)   NOT NULL,
    paid_at               timestamptz,
    created_at            timestamptz   NOT NULL,
    created_by            varchar(255)  NOT NULL,
    updated_at            timestamptz   NOT NULL,
    updated_by            varchar(255)  NOT NULL,
    CONSTRAINT premium_payable_pkey PRIMARY KEY (id),
    CONSTRAINT premium_payable_uk UNIQUE (included_warranty_id),
    CONSTRAINT premium_payable_status_ck CHECK (status IN ('PENDING', 'PAID')),
    CONSTRAINT premium_payable_paid_ck CHECK (status <> 'PAID' OR paid_at IS NOT NULL),
    CONSTRAINT premium_payable_amount_ck CHECK (amount >= 0)
);

-- Atribución (D6): cada evento remunerable con el monto esperado según el convenio vigente.
CREATE TABLE coverage.attribution_event (
    id                 uuid          NOT NULL,
    request_id         uuid          NOT NULL REFERENCES coverage.partner_request (id),
    partner_id         uuid          NOT NULL REFERENCES coverage.partner (id),
    agreement_id       uuid          REFERENCES coverage.agreement (id),
    kind               varchar(20)   NOT NULL,
    rule_event         varchar(30),
    base_amount        numeric(14, 2),
    currency           varchar(3),
    expected_amount    numeric(12, 2) NOT NULL DEFAULT 0,
    attributable       boolean       NOT NULL,
    reason             varchar(60),
    period             varchar(7)    NOT NULL,
    occurred_at        timestamptz   NOT NULL,
    reconciliation_id  uuid,
    line_status        varchar(12)   NOT NULL DEFAULT 'PENDING',
    line_note          varchar(500),
    created_at         timestamptz   NOT NULL,
    created_by         varchar(255)  NOT NULL,
    updated_at         timestamptz   NOT NULL,
    updated_by         varchar(255)  NOT NULL,
    CONSTRAINT attribution_event_pkey PRIMARY KEY (id),
    CONSTRAINT attribution_event_kind_ck CHECK (kind IN ('CONTACT', 'CLOSING', 'RENEWAL', 'CANCELLATION')),
    CONSTRAINT attribution_event_period_ck CHECK (period ~ '^[0-9]{4}-[0-9]{2}$'),
    CONSTRAINT attribution_event_line_ck CHECK (line_status IN ('PENDING', 'CONFIRMED', 'DISPUTED'))
);
CREATE UNIQUE INDEX attribution_event_once_uk ON coverage.attribution_event (request_id, kind)
    WHERE kind IN ('CONTACT', 'CLOSING');
CREATE INDEX attribution_event_period_ix ON coverage.attribution_event (partner_id, period);

CREATE TABLE coverage.reconciliation (
    id               uuid          NOT NULL,
    partner_id       uuid          NOT NULL REFERENCES coverage.partner (id),
    period           varchar(7)    NOT NULL,
    status           varchar(12)   NOT NULL,
    expected_total   numeric(14, 2) NOT NULL,
    confirmed_total  numeric(14, 2) NOT NULL DEFAULT 0,
    currency         varchar(3)    NOT NULL,
    accepted_requests integer      NOT NULL DEFAULT 0,
    closings         integer       NOT NULL DEFAULT 0,
    cancellations    integer       NOT NULL DEFAULT 0,
    not_attributable integer       NOT NULL DEFAULT 0,
    note             varchar(1000),
    generated_at     timestamptz   NOT NULL,
    version          bigint        NOT NULL DEFAULT 0,
    created_at       timestamptz   NOT NULL,
    created_by       varchar(255)  NOT NULL,
    updated_at       timestamptz   NOT NULL,
    updated_by       varchar(255)  NOT NULL,
    CONSTRAINT reconciliation_pkey PRIMARY KEY (id),
    CONSTRAINT reconciliation_uk UNIQUE (partner_id, period),
    CONSTRAINT reconciliation_status_ck CHECK (status IN ('DRAFT', 'SENT', 'CONFIRMED', 'DISPUTED', 'CLOSED')),
    CONSTRAINT reconciliation_period_ck CHECK (period ~ '^[0-9]{4}-[0-9]{2}$')
);
