-- Precio normalizado (auditoría, hallazgo 5): los anuncios se publican en colones o en dólares y la búsqueda ordenaba
-- y filtraba por el monto tal como se guardó, de modo que ₡9.000.000 quedaba «más caro» que $25.000 y un rango de
-- precio solo encontraba los anuncios publicados en esa misma moneda.
--
-- Cada anuncio guarda ahora su precio en las dos monedas con el tipo de cambio de referencia vigente:
--   price_crc      precio en colones (el mismo precio si el anuncio está en colones);
--   price_usd      precio en dólares (el mismo precio si el anuncio está en dólares);
--   price_fx_rate  colones por dólar usados en la conversión.
-- El orden por precio usa price_crc; el rango de precio usa la columna de la moneda que eligió la persona, así un
-- anuncio en esa moneda se compara con su precio exacto y los de la otra moneda con su equivalente.
--
-- La aplicación mantiene las columnas al crear el anuncio y al cambiar su precio, y las recalcula cuando se carga un
-- tipo de cambio nuevo (ListingPriceNormalizer). El precio publicado (price, currency) nunca cambia por esto.
ALTER TABLE listing.listing
    ADD COLUMN IF NOT EXISTS price_crc     numeric(18, 2),
    ADD COLUMN IF NOT EXISTS price_usd     numeric(18, 2),
    ADD COLUMN IF NOT EXISTS price_fx_rate numeric(12, 4);

-- Relleno de los anuncios existentes con el último tipo de cambio cargado (venta de referencia del BCCR). Sin ninguno
-- cargado se usa 505, el valor por omisión de motoria.financing.usd-crc-rate; la aplicación lo corrige al arrancar con
-- el tipo de cambio vigente.
WITH fx AS (
    SELECT coalesce((SELECT d.sell_rate
                     FROM fx.daily_rate d
                     WHERE d.rate_date <= CURRENT_DATE
                     ORDER BY d.rate_date DESC
                     LIMIT 1), 505.0000) AS rate
)
UPDATE listing.listing l
SET price_crc     = CASE l.currency WHEN 'CRC' THEN l.price WHEN 'USD' THEN round(l.price * fx.rate, 2) END,
    price_usd     = CASE l.currency WHEN 'USD' THEN l.price WHEN 'CRC' THEN round(l.price / fx.rate, 2) END,
    price_fx_rate = fx.rate
FROM fx
WHERE l.price IS NOT NULL
  AND l.currency IN ('CRC', 'USD');

-- Orden y rango de precio de la búsqueda pública (solo anuncios publicados).
CREATE INDEX IF NOT EXISTS ix_listing_published_price_crc ON listing.listing (price_crc, id) WHERE status = 'PUBLISHED';
CREATE INDEX IF NOT EXISTS ix_listing_published_price_usd ON listing.listing (price_usd) WHERE status = 'PUBLISHED';
