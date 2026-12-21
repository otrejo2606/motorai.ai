-- add-estudio-crediticio D9 a D13 (Plan maestro, «Cómo cobrar por cada solicitud»): solicitud calificada con sus
-- motivos, aceptación del banco, formalización o cancelación, convenio de remuneración por banco (una sola modalidad
-- activa: por solicitud aceptada o por desembolso), lo causado por solicitud y la liquidación mensual por banco.

-- D10 Tipo de línea: el leasing se remunera con su propio porcentaje al formalizar.
ALTER TABLE financing.loan_product ADD COLUMN IF NOT EXISTS kind varchar(10) NOT NULL DEFAULT 'LOAN';
ALTER TABLE financing.loan_product ADD CONSTRAINT loan_product_kind_ck CHECK (kind IN ('LOAN', 'LEASING'));

-- D9 Solicitud calificada y D11 aceptación, formalización y cancelación.
ALTER TABLE financing.credit_application
    ADD COLUMN IF NOT EXISTS mot_code               varchar(9),
    ADD COLUMN IF NOT EXISTS product_kind           varchar(10)   NOT NULL DEFAULT 'LOAN',
    ADD COLUMN IF NOT EXISTS qualified              boolean       NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS qualification_reasons  varchar(300),
    ADD COLUMN IF NOT EXISTS qualified_at           timestamptz,
    ADD COLUMN IF NOT EXISTS attribution_until      timestamptz,
    ADD COLUMN IF NOT EXISTS lead_status            varchar(15)   NOT NULL DEFAULT 'NOT_QUALIFIED',
    ADD COLUMN IF NOT EXISTS lead_note              varchar(1000),
    ADD COLUMN IF NOT EXISTS lead_decided_at        timestamptz,
    ADD COLUMN IF NOT EXISTS lead_decided_by        uuid,
    ADD COLUMN IF NOT EXISTS prior_contact_note     varchar(1000),
    ADD COLUMN IF NOT EXISTS prior_contact_evidence varchar(500),
    ADD COLUMN IF NOT EXISTS prior_contact_at       timestamptz,
    ADD COLUMN IF NOT EXISTS disbursed_amount       numeric(14, 2),
    ADD COLUMN IF NOT EXISTS formalized_on          date,
    ADD COLUMN IF NOT EXISTS formalized_at          timestamptz,
    ADD COLUMN IF NOT EXISTS includes_insurance     boolean       NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS cancelled_at           timestamptz,
    ADD COLUMN IF NOT EXISTS cancel_note            varchar(1000);

-- Las solicitudes anteriores toman el código MOT de su espejo en coverage cuando lo tienen.
UPDATE financing.credit_application a SET mot_code = r.code
FROM coverage.partner_request r
WHERE r.credit_application_id = a.id AND a.mot_code IS NULL;

ALTER TABLE financing.credit_application DROP CONSTRAINT credit_application_status_ck;
ALTER TABLE financing.credit_application ADD CONSTRAINT credit_application_status_ck CHECK (status IN ('SENT',
    'IN_REVIEW', 'PREAPPROVED', 'DECLINED', 'WITHDRAWN', 'FORMALIZED', 'CANCELLED'));
ALTER TABLE financing.credit_application ADD CONSTRAINT credit_application_kind_ck
    CHECK (product_kind IN ('LOAN', 'LEASING'));
ALTER TABLE financing.credit_application ADD CONSTRAINT credit_application_lead_ck
    CHECK (lead_status IN ('PENDING', 'NOT_QUALIFIED', 'ACCEPTED', 'REJECTED'));
ALTER TABLE financing.credit_application ADD CONSTRAINT credit_application_lead_qualified_ck
    CHECK (lead_status = 'NOT_QUALIFIED' OR qualified OR lead_status = 'REJECTED');
ALTER TABLE financing.credit_application ADD CONSTRAINT credit_application_formalized_ck
    CHECK (status <> 'FORMALIZED' OR (disbursed_amount > 0 AND formalized_on IS NOT NULL));
ALTER TABLE financing.credit_application ADD CONSTRAINT credit_application_code_ck
    CHECK (mot_code IS NULL OR mot_code ~ '^MOT-[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{5}$');
CREATE UNIQUE INDEX IF NOT EXISTS ux_credit_application_code ON financing.credit_application (mot_code)
    WHERE mot_code IS NOT NULL;
-- D9 Duplicados: mismo comprador, mismo carro, mismo banco dentro de la ventana.
CREATE INDEX IF NOT EXISTS ix_credit_application_dup ON financing.credit_application (buyer_id, listing_id, bank_id,
    created_at DESC);

-- D12 Convenio de remuneración de cada banco: una sola modalidad activa. Montos en USD.
CREATE TABLE financing.bank_agreement (
    id                 uuid          PRIMARY KEY,
    bank_id            uuid          NOT NULL REFERENCES financing.bank (id),
    reference          varchar(60),
    mode               varchar(20)   NOT NULL,
    request_fee        numeric(10, 2) NOT NULL,
    disbursement_pct   numeric(6, 4) NOT NULL,
    leasing_pct        numeric(6, 4) NOT NULL,
    min_fee            numeric(10, 2),
    max_fee            numeric(10, 2),
    attribution_days   integer       NOT NULL,
    prior_contact_days integer       NOT NULL,
    signed_at          timestamptz,
    valid_from         date          NOT NULL,
    valid_until        date,
    active             boolean       NOT NULL DEFAULT true,
    notes              varchar(1000),
    created_at         timestamptz   NOT NULL,
    created_by         varchar(255),
    updated_at         timestamptz,
    updated_by         varchar(255),
    version            bigint        NOT NULL DEFAULT 0,
    CONSTRAINT bank_agreement_bank_uk UNIQUE (bank_id),
    CONSTRAINT bank_agreement_mode_ck CHECK (mode IN ('PER_REQUEST', 'PER_DISBURSEMENT')),
    CONSTRAINT bank_agreement_fee_ck CHECK (request_fee > 0),
    CONSTRAINT bank_agreement_pct_ck CHECK (disbursement_pct > 0 AND disbursement_pct <= 5
        AND leasing_pct >= 0.75 AND leasing_pct <= 1),
    CONSTRAINT bank_agreement_bounds_ck CHECK (min_fee IS NULL OR max_fee IS NULL OR max_fee >= min_fee),
    CONSTRAINT bank_agreement_days_ck CHECK (attribution_days BETWEEN 1 AND 365 AND prior_contact_days BETWEEN 1 AND 90),
    CONSTRAINT bank_agreement_validity_ck CHECK (valid_until IS NULL OR valid_until >= valid_from)
);

-- D13 Liquidación mensual por banco.
CREATE TABLE financing.settlement (
    id              uuid           PRIMARY KEY,
    bank_id         uuid           NOT NULL REFERENCES financing.bank (id),
    period          varchar(7)     NOT NULL,
    status          varchar(12)    NOT NULL,
    currency        varchar(3)     NOT NULL DEFAULT 'USD',
    total_amount    numeric(14, 2) NOT NULL,
    line_count      integer        NOT NULL,
    generated_at    timestamptz    NOT NULL,
    sent_at         timestamptz,
    reconciled_at   timestamptz,
    reconciled_by   varchar(255),
    reconcile_note  varchar(1000),
    created_at      timestamptz    NOT NULL,
    created_by      varchar(255),
    updated_at      timestamptz,
    updated_by      varchar(255),
    version         bigint         NOT NULL DEFAULT 0,
    CONSTRAINT settlement_bank_period_uk UNIQUE (bank_id, period),
    CONSTRAINT settlement_period_ck CHECK (period ~ '^[0-9]{4}-[0-9]{2}$'),
    CONSTRAINT settlement_status_ck CHECK (status IN ('ISSUED', 'RECONCILED')),
    CONSTRAINT settlement_reconciled_ck CHECK (status <> 'RECONCILED' OR reconciled_at IS NOT NULL)
);
CREATE INDEX IF NOT EXISTS ix_settlement_period ON financing.settlement (period DESC);

-- D12 Lo causado por solicitud: a lo sumo una tarifa por solicitud y una comisión de formalización.
CREATE TABLE financing.credit_commission (
    id               uuid           PRIMARY KEY,
    application_id   uuid           NOT NULL REFERENCES financing.credit_application (id),
    bank_id          uuid           NOT NULL REFERENCES financing.bank (id),
    agreement_id     uuid           NOT NULL REFERENCES financing.bank_agreement (id),
    kind             varchar(20)    NOT NULL,
    mode             varchar(20)    NOT NULL,
    base_amount      numeric(14, 2),
    base_currency    varchar(3),
    base_usd         numeric(14, 2),
    exchange_rate    numeric(10, 2),
    rate_pct         numeric(6, 4),
    gross_amount     numeric(12, 2) NOT NULL,
    advance_deducted numeric(12, 2) NOT NULL DEFAULT 0,
    amount           numeric(12, 2) NOT NULL,
    currency         varchar(3)     NOT NULL DEFAULT 'USD',
    accrued_at       timestamptz    NOT NULL,
    period           varchar(7)     NOT NULL,
    settlement_id    uuid           REFERENCES financing.settlement (id),
    created_at       timestamptz    NOT NULL,
    created_by       varchar(255),
    updated_at       timestamptz,
    updated_by       varchar(255),
    version          bigint         NOT NULL DEFAULT 0,
    CONSTRAINT credit_commission_once_uk UNIQUE (application_id, kind),
    CONSTRAINT credit_commission_kind_ck CHECK (kind IN ('REQUEST_FEE', 'DISBURSEMENT_FEE', 'LEASING_FEE')),
    CONSTRAINT credit_commission_mode_ck CHECK (mode IN ('PER_REQUEST', 'PER_DISBURSEMENT')),
    CONSTRAINT credit_commission_amount_ck CHECK (gross_amount >= 0 AND advance_deducted >= 0 AND amount >= 0),
    CONSTRAINT credit_commission_period_ck CHECK (period ~ '^[0-9]{4}-[0-9]{2}$')
);
CREATE INDEX IF NOT EXISTS ix_credit_commission_unsettled ON financing.credit_commission (bank_id, accrued_at)
    WHERE settlement_id IS NULL;
CREATE INDEX IF NOT EXISTS ix_credit_commission_settlement ON financing.credit_commission (settlement_id);

-- D14 Seguro dentro del crédito: la evidencia que permite atribuir igualmente una póliza del cotizador.
ALTER TABLE coverage.partner_request ADD COLUMN IF NOT EXISTS loan_insurance_evidence varchar(500);
