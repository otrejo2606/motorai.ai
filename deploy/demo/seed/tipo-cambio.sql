-- add-tipo-cambio-bccr: tipo de cambio de EJEMPLO del demo (fuente DEMO). El demo no tiene acceso al BCCR, así que se
-- cargan 90 días hasta hoy con valores plausibles alrededor de ₡500-510 por dólar. NO son datos del BCCR: el portal los
-- presenta como «Tipo de cambio de ejemplo (demo)». Idempotente: no pisa una tasa ya cargada (BCCR, MANUAL o DEMO).
-- Serie determinista: una onda lenta más una más corta, de modo que la conversión de un precio en dólares cambie de un
-- mes a otro (la ficha muestra la fluctuación a 30 días).
INSERT INTO fx.daily_rate (rate_date, buy_rate, sell_rate, source, note, loaded_at, created_at, created_by, updated_at, updated_by)
SELECT d::date,
       round((499.00 + 3.2 * sin(n / 14.0) + 1.1 * sin(n / 3.0) + n * 0.035)::numeric, 2),
       round((505.60 + 3.2 * sin(n / 14.0) + 1.1 * sin(n / 3.0) + n * 0.035)::numeric, 2),
       'DEMO', 'Datos de ejemplo del demo (no son del BCCR)', now(), now(), 'demo-seed', now(), 'demo-seed'
FROM generate_series(0, 89) AS n,
     LATERAL (SELECT (current_date - 89 + n) AS d) AS day
ON CONFLICT (rate_date) DO NOTHING;
