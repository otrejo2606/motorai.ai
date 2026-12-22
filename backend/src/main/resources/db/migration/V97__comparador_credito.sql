-- add-comparador-credito: las condiciones que cada banco publica en Motoria para comparar sus productos de credito.
-- Motoria compara con estos datos; el comprador elige un producto y solicita a ese banco. Ningun banco paga por la
-- posicion en la comparacion.
ALTER TABLE financing.loan_product
    -- Años con la tasa fija del inicio; despues, la referencia mas el margen. NULL: la tasa del producto vale todo el
    -- plazo (FIXED) o es variable desde el inicio (VARIABLE).
    ADD COLUMN fixed_rate_years         integer,
    ADD COLUMN reference_rate           varchar(10),
    ADD COLUMN reference_margin         numeric(6, 3),
    -- El banco incluye el traspaso en el credito; si no, la comparacion suma el traspaso estimado al costo total.
    ADD COLUMN transfer_included        boolean       NOT NULL DEFAULT false,
    -- INSURANCE_FREE_CHOICE: la persona elige la aseguradora; BANK_INSURER: la del banco. NULL: no lo declaro.
    ADD COLUMN insurance_mode           varchar(24),
    ADD COLUMN prepayment_penalty_pct   numeric(5, 2),
    -- La multa aplica durante los primeros N años; NULL con multa: todo el plazo.
    ADD COLUMN prepayment_penalty_years integer,
    -- Solo leasing: porcentaje del precio para quedarse con el carro al final.
    ADD COLUMN purchase_option_pct      numeric(5, 2),
    ADD COLUMN conditions_updated_at    timestamptz   NOT NULL DEFAULT now(),
    ADD COLUMN valid_until              date;

ALTER TABLE financing.loan_product
    ADD CONSTRAINT loan_product_fixed_years_ck CHECK (fixed_rate_years IS NULL OR fixed_rate_years BETWEEN 1 AND 30),
    ADD CONSTRAINT loan_product_reference_ck
        CHECK (reference_rate IS NULL OR reference_rate IN ('TBP', 'PRIME', 'SOFR', 'OTHER')),
    ADD CONSTRAINT loan_product_margin_ck
        CHECK (reference_margin IS NULL OR (reference_margin >= 0 AND reference_margin <= 30)),
    ADD CONSTRAINT loan_product_after_fixed_ck
        CHECK (fixed_rate_years IS NULL OR (reference_rate IS NOT NULL AND reference_margin IS NOT NULL)),
    ADD CONSTRAINT loan_product_insurance_ck
        CHECK (insurance_mode IS NULL OR insurance_mode IN ('INSURANCE_FREE_CHOICE', 'BANK_INSURER')),
    ADD CONSTRAINT loan_product_penalty_ck
        CHECK (prepayment_penalty_pct IS NULL OR (prepayment_penalty_pct >= 0 AND prepayment_penalty_pct <= 20)),
    ADD CONSTRAINT loan_product_penalty_years_ck
        CHECK (prepayment_penalty_years IS NULL OR prepayment_penalty_years BETWEEN 1 AND 30),
    ADD CONSTRAINT loan_product_purchase_option_ck
        CHECK (purchase_option_pct IS NULL OR (kind = 'LEASING' AND purchase_option_pct >= 0
            AND purchase_option_pct <= 50));

-- Tasas de referencia vigentes que el backoffice mantiene: con ellas se estima la fase variable (referencia + margen).
CREATE TABLE financing.reference_rate (
    code        varchar(10)   PRIMARY KEY,
    rate        numeric(6, 3) NOT NULL,
    as_of       date          NOT NULL,
    source      varchar(200),
    created_at  timestamptz   NOT NULL,
    created_by  varchar(255)  NOT NULL,
    updated_at  timestamptz   NOT NULL,
    updated_by  varchar(255)  NOT NULL,
    CONSTRAINT reference_rate_code_ck CHECK (code IN ('TBP', 'PRIME', 'SOFR', 'OTHER')),
    CONSTRAINT reference_rate_rate_ck CHECK (rate >= 0 AND rate <= 60)
);

-- Valores iniciales de referencia; el backoffice los actualiza (Banco Central de Costa Rica y Reserva Federal).
INSERT INTO financing.reference_rate (code, rate, as_of, source, created_at, created_by, updated_at, updated_by) VALUES
    ('TBP', 4.030, DATE '2026-12-17', 'Tasa básica pasiva, BCCR', now(), 'migration', now(), 'migration'),
    ('PRIME', 7.500, DATE '2026-12-17', 'Prime rate, EE. UU.', now(), 'migration', now(), 'migration'),
    ('SOFR', 4.300, DATE '2026-12-17', 'SOFR, Reserva Federal de Nueva York', now(), 'migration', now(), 'migration')
ON CONFLICT (code) DO NOTHING;

-- Estimación del traspaso (D4): versiones de la tarifa con su vigencia y su fuente; aplica la de vigencia más reciente
-- que ya empezó. Honorarios: tramos de la Tarifa General (art. 74) que el art. 82 aplica al traspaso de vehículos,
-- sobre el mayor entre el valor fiscal y el precio, mínimo de referencia ₡60 500 (Decreto 41457-JP, reformado por el
-- 43704-JP-MEIC: arancel de referencia y de uso discrecional). IVA sobre honorarios: a confirmar con el notario.
-- Impuesto de traspaso 2,5 %: a confirmar con Hacienda y el Registro. Registro y timbres: estimación, confirmar con el
-- Registro Nacional. Todo es administrable en el backoffice.
CREATE TABLE financing.transfer_tariff (
    id               uuid          PRIMARY KEY,
    valid_from       date          NOT NULL UNIQUE,
    source           varchar(500)  NOT NULL,
    brackets         varchar(500)  NOT NULL,
    min_fee          numeric(14, 2) NOT NULL,
    vat_pct          numeric(5, 2) NOT NULL,
    transfer_tax_pct numeric(5, 2) NOT NULL,
    registry_pct     numeric(5, 3) NOT NULL DEFAULT 0,
    registry_fixed   numeric(14, 2) NOT NULL DEFAULT 0,
    stamps_fixed     numeric(14, 2) NOT NULL DEFAULT 0,
    notes            varchar(1000),
    created_at       timestamptz   NOT NULL,
    created_by       varchar(255)  NOT NULL,
    updated_at       timestamptz   NOT NULL,
    updated_by       varchar(255)  NOT NULL,
    CONSTRAINT transfer_tariff_pct_ck CHECK (vat_pct BETWEEN 0 AND 100 AND transfer_tax_pct BETWEEN 0 AND 100
        AND registry_pct BETWEEN 0 AND 100),
    CONSTRAINT transfer_tariff_amounts_ck CHECK (min_fee >= 0 AND registry_fixed >= 0 AND stamps_fixed >= 0)
);

INSERT INTO financing.transfer_tariff (id, valid_from, source, brackets, min_fee, vat_pct, transfer_tax_pct,
                                       registry_pct, registry_fixed, stamps_fixed, notes,
                                       created_at, created_by, updated_at, updated_by) VALUES
    ('0f1e2d3c-4b5a-4968-8776-000000000001', DATE '2022-10-19',
     'Arancel de referencia del Colegio de Abogados: Decreto 41457-JP arts. 74 y 82, reformado por el 43704-JP-MEIC '
         || '(La Gaceta 199, 19/10/2022)',
     '11000000=2;16500000=1.5;33000000=1.25;*=1', 60500, 13, 2.5, 0, 20000, 10000,
     'IVA sobre honorarios: a confirmar con el notario. Impuesto de traspaso: a confirmar con Hacienda y el Registro. '
         || 'Registro y timbres: estimación, confirmar con el Registro Nacional.',
     now(), 'migration', now(), 'migration')
ON CONFLICT DO NOTHING;
