-- add-estudio-crediticio: bancos aliados y sus condiciones, perfil financiero mínimo del comprador, simulación con
-- tabla de amortización, capacidad de endeudamiento y solicitudes de precalificación que decide el banco.
CREATE SCHEMA IF NOT EXISTS financing;

-- D1 Bancos y sus operadores (usuarios con el rol BANK que atienden las solicitudes de ese banco).
CREATE TABLE financing.bank (
    id            uuid         PRIMARY KEY,
    name          varchar(120) NOT NULL,
    contact_email varchar(254),
    website       varchar(300),
    active        boolean      NOT NULL DEFAULT true,
    created_at    timestamptz  NOT NULL,
    created_by    varchar(255),
    updated_at    timestamptz,
    updated_by    varchar(255),
    version       bigint       NOT NULL DEFAULT 0,
    CONSTRAINT bank_website_ck CHECK (website IS NULL OR website LIKE 'https://%')
);
CREATE UNIQUE INDEX ux_bank_name ON financing.bank (lower(name));

CREATE TABLE financing.bank_operator (
    bank_id    uuid        NOT NULL REFERENCES financing.bank (id) ON DELETE CASCADE,
    user_id    uuid        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (bank_id, user_id)
);
CREATE UNIQUE INDEX ux_bank_operator_user ON financing.bank_operator (user_id);

-- D2 Condiciones de cada línea de crédito: prima mínima, tasa, plazos y tope de endeudamiento.
CREATE TABLE financing.loan_product (
    id                     uuid          PRIMARY KEY,
    bank_id                uuid          NOT NULL REFERENCES financing.bank (id),
    name                   varchar(120)  NOT NULL,
    currency               varchar(3)    NOT NULL,
    annual_rate            numeric(6, 3) NOT NULL,
    rate_type              varchar(10)   NOT NULL,
    min_down_payment_pct   numeric(5, 2) NOT NULL,
    min_term_months        integer       NOT NULL,
    max_term_months        integer       NOT NULL,
    max_debt_ratio_pct     numeric(5, 2) NOT NULL,
    origination_fee_pct    numeric(5, 2) NOT NULL DEFAULT 0,
    min_amount             numeric(14, 2),
    max_amount             numeric(14, 2),
    max_vehicle_age_years  integer,
    min_employment_months  integer,
    active                 boolean       NOT NULL DEFAULT true,
    notes                  varchar(500),
    created_at             timestamptz   NOT NULL,
    created_by             varchar(255),
    updated_at             timestamptz,
    updated_by             varchar(255),
    version                bigint        NOT NULL DEFAULT 0,
    CONSTRAINT loan_product_currency_ck CHECK (currency IN ('CRC', 'USD')),
    CONSTRAINT loan_product_rate_type_ck CHECK (rate_type IN ('FIXED', 'VARIABLE')),
    CONSTRAINT loan_product_rate_ck CHECK (annual_rate >= 0 AND annual_rate <= 60),
    CONSTRAINT loan_product_down_ck CHECK (min_down_payment_pct >= 0 AND min_down_payment_pct < 100),
    CONSTRAINT loan_product_term_ck CHECK (min_term_months >= 1 AND max_term_months >= min_term_months
        AND max_term_months <= 120),
    CONSTRAINT loan_product_ratio_ck CHECK (max_debt_ratio_pct > 0 AND max_debt_ratio_pct <= 100),
    CONSTRAINT loan_product_fee_ck CHECK (origination_fee_pct >= 0 AND origination_fee_pct <= 10),
    CONSTRAINT loan_product_amount_ck CHECK (min_amount IS NULL OR max_amount IS NULL OR max_amount >= min_amount),
    CONSTRAINT loan_product_age_ck CHECK (max_vehicle_age_years IS NULL OR max_vehicle_age_years >= 0),
    CONSTRAINT loan_product_employment_ck CHECK (min_employment_months IS NULL OR min_employment_months >= 0)
);
CREATE INDEX ix_loan_product_bank ON financing.loan_product (bank_id);

-- D3 Perfil financiero mínimo: solo lo necesario para la capacidad de endeudamiento. Nada de variables protegidas.
CREATE TABLE financing.buyer_profile (
    user_id               uuid          PRIMARY KEY,
    currency              varchar(3)    NOT NULL,
    net_monthly_income    numeric(14, 2) NOT NULL,
    other_monthly_income  numeric(14, 2) NOT NULL DEFAULT 0,
    monthly_expenses      numeric(14, 2) NOT NULL,
    monthly_debt_payments numeric(14, 2) NOT NULL DEFAULT 0,
    employment_type       varchar(20)   NOT NULL,
    employment_months     integer       NOT NULL,
    created_at            timestamptz   NOT NULL,
    created_by            varchar(255),
    updated_at            timestamptz,
    updated_by            varchar(255),
    version               bigint        NOT NULL DEFAULT 0,
    CONSTRAINT buyer_profile_currency_ck CHECK (currency IN ('CRC', 'USD')),
    CONSTRAINT buyer_profile_amounts_ck CHECK (net_monthly_income > 0 AND other_monthly_income >= 0
        AND monthly_expenses >= 0 AND monthly_debt_payments >= 0),
    CONSTRAINT buyer_profile_employment_ck CHECK (employment_type IN ('SALARIED', 'SELF_EMPLOYED', 'PENSIONER',
        'OTHER') AND employment_months >= 0)
);

-- D5 Solicitudes de precalificación: copia de lo que el banco ve, congelada al enviar.
CREATE TABLE financing.credit_application (
    id                    uuid           PRIMARY KEY,
    buyer_id              uuid           NOT NULL,
    listing_id            uuid           NOT NULL,
    bank_id               uuid           NOT NULL REFERENCES financing.bank (id),
    product_id            uuid           NOT NULL REFERENCES financing.loan_product (id),
    vehicle_title         varchar(200)   NOT NULL,
    vehicle_year          integer,
    currency              varchar(3)     NOT NULL,
    vehicle_price         numeric(14, 2) NOT NULL,
    down_payment          numeric(14, 2) NOT NULL,
    loan_amount           numeric(14, 2) NOT NULL,
    term_months           integer        NOT NULL,
    annual_rate           numeric(6, 3)  NOT NULL,
    monthly_payment       numeric(14, 2) NOT NULL,
    monthly_income        numeric(14, 2) NOT NULL,
    monthly_expenses      numeric(14, 2) NOT NULL,
    monthly_debt_payments numeric(14, 2) NOT NULL,
    employment_type       varchar(20)    NOT NULL,
    employment_months     integer        NOT NULL,
    debt_ratio_pct        numeric(6, 2)  NOT NULL,
    capacity              varchar(10)    NOT NULL,
    identity_rank         integer        NOT NULL,
    status                varchar(15)    NOT NULL,
    bank_note             varchar(1000),
    offered_rate          numeric(6, 3),
    offered_term_months   integer,
    offered_amount        numeric(14, 2),
    decided_at            timestamptz,
    decided_by            uuid,
    withdrawn_at          timestamptz,
    created_at            timestamptz    NOT NULL,
    created_by            varchar(255),
    updated_at            timestamptz,
    updated_by            varchar(255),
    version               bigint         NOT NULL DEFAULT 0,
    CONSTRAINT credit_application_currency_ck CHECK (currency IN ('CRC', 'USD')),
    CONSTRAINT credit_application_status_ck CHECK (status IN ('SENT', 'IN_REVIEW', 'PREAPPROVED', 'DECLINED',
        'WITHDRAWN')),
    CONSTRAINT credit_application_capacity_ck CHECK (capacity IN ('FITS', 'TIGHT', 'EXCEEDS')),
    CONSTRAINT credit_application_amounts_ck CHECK (loan_amount > 0 AND down_payment >= 0
        AND vehicle_price = down_payment + loan_amount),
    CONSTRAINT credit_application_decision_ck CHECK (status NOT IN ('PREAPPROVED', 'DECLINED') OR decided_at IS NOT NULL)
);
CREATE INDEX ix_credit_application_buyer ON financing.credit_application (buyer_id, created_at DESC);
CREATE INDEX ix_credit_application_bank ON financing.credit_application (bank_id, status, created_at DESC);
CREATE UNIQUE INDEX ux_credit_application_open ON financing.credit_application (buyer_id, listing_id, bank_id)
    WHERE status IN ('SENT', 'IN_REVIEW', 'PREAPPROVED');

-- Avisos nuevos: al banco cuando llega una solicitud y al comprador cuando el banco decide.
ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck;
ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck CHECK (type IN ('AVAILABILITY_CHECK',
    'LISTING_PAUSED', 'SAVED_SEARCH_MATCH', 'PRICE_DROP', 'REFERRAL_REWARD', 'FEATURED_GRANTED',
    'CREDIT_APPLICATION_RECEIVED', 'CREDIT_DECISION'));
