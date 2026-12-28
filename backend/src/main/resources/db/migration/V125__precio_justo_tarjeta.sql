-- Veredicto de precio justo en la tarjeta del listado (add-disponibilidad-publica-precio-tarjeta): el precio justo se
-- calcula bajo demanda en la ficha (FairPriceService, use case PRICE_ESTIMATE, cada cálculo queda en ai.ai_inference)
-- y no se puede calcular en cada búsqueda. Cada anuncio guarda ahora el último veredicto para que la tarjeta muestre
-- «Precio justo» o «Bajo el mercado» sin recalcular:
--   fair_price_position    BELOW, WITHIN o ABOVE: posición del precio pedido frente al rango justo. Nulo si no hay
--                          estimación con rango o si la confianza es baja (la tarjeta no muestra nada);
--   fair_price_checked_at  cuándo se calculó por última vez, haya veredicto o no.
-- Son datos derivados, como los códigos del catálogo: se escriben con un UPDATE masivo sin tocar las columnas de
-- auditoría (no es una edición del vendedor). Los refresca el job FairPriceVerdictJob (motoria.pricing.verdict.*) y
-- cada cálculo de la ficha; al cambiar el precio o la moneda del anuncio ambas vuelven a nulo para no mostrar un
-- veredicto viejo.
ALTER TABLE listing.listing
    ADD COLUMN IF NOT EXISTS fair_price_position   varchar(10),
    ADD COLUMN IF NOT EXISTS fair_price_checked_at timestamptz;

ALTER TABLE listing.listing
    ADD CONSTRAINT listing_fair_price_position_ck CHECK (fair_price_position IS NULL OR fair_price_position IN ('BELOW', 'WITHIN', 'ABOVE'));

-- Anuncios publicados por refrescar (veredicto nunca calculado o vencido), lo que lee el job en cada corrida.
CREATE INDEX IF NOT EXISTS ix_listing_published_fair_price_checked ON listing.listing (fair_price_checked_at) WHERE status = 'PUBLISHED';
