-- add-tipo-cambio-bccr: tipo de cambio diario colón por dólar. Una fila por fecha con la compra (indicador 317 del
-- BCCR) y la venta (318, la de referencia para convertir precios: design.md D2). Fuente BCCR (servicio de indicadores
-- económicos), MANUAL (la registra el backoffice si el BCCR falla) o DEMO (datos de EJEMPLO de la semilla del demo,
-- nunca presentados como del BCCR). Las cargas son upsert por fecha (idempotentes). Un día sin fila toma la tasa
-- anterior. Las operaciones que guardan la tasa usada (venta asistida, comisiones, liquidaciones) la mantienen
-- congelada: esta tabla no recalcula históricos.

CREATE SCHEMA IF NOT EXISTS fx;

CREATE TABLE IF NOT EXISTS fx.daily_rate (
    rate_date  date          NOT NULL,
    buy_rate   numeric(12,4) NOT NULL,
    sell_rate  numeric(12,4) NOT NULL,
    source     varchar(8)    NOT NULL,
    note       varchar(300),
    loaded_at  timestamptz   NOT NULL,
    created_at timestamptz   NOT NULL,
    created_by varchar(255)  NOT NULL,
    updated_at timestamptz   NOT NULL,
    updated_by varchar(255)  NOT NULL,
    CONSTRAINT daily_rate_pkey PRIMARY KEY (rate_date),
    CONSTRAINT daily_rate_source_ck CHECK (source IN ('BCCR', 'MANUAL', 'DEMO')),
    CONSTRAINT daily_rate_values_ck CHECK (buy_rate > 0 AND sell_rate > 0)
);

-- Intentos de carga desde el BCCR (estado de la última carga en el backoffice). detail: texto corto sin credenciales.
CREATE TABLE IF NOT EXISTS fx.load_run (
    id           uuid         NOT NULL,
    started_at   timestamptz  NOT NULL,
    finished_at  timestamptz  NOT NULL,
    trigger_kind varchar(10)  NOT NULL,
    outcome      varchar(10)  NOT NULL,
    date_from    date,
    date_to      date,
    days_loaded  integer      NOT NULL DEFAULT 0,
    detail       varchar(300),
    created_at   timestamptz  NOT NULL,
    created_by   varchar(255) NOT NULL,
    updated_at   timestamptz  NOT NULL,
    updated_by   varchar(255) NOT NULL,
    CONSTRAINT load_run_pkey PRIMARY KEY (id),
    CONSTRAINT load_run_trigger_ck CHECK (trigger_kind IN ('SCHEDULE', 'CATCH_UP', 'MANUAL')),
    CONSTRAINT load_run_outcome_ck CHECK (outcome IN ('OK', 'UP_TO_DATE', 'EMPTY', 'SKIPPED', 'FAILED')),
    CONSTRAINT load_run_range_ck CHECK (date_from IS NULL OR date_to IS NULL OR date_from <= date_to)
);

CREATE INDEX IF NOT EXISTS load_run_started_ix ON fx.load_run (started_at DESC);
