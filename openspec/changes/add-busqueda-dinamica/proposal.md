# Búsqueda dinámica: marcas múltiples, facetas en vivo y filtros en la URL

## Why

El dueño considera muy malo el buscador de la competencia local y pide filtros fáciles, marcas de selección múltiple y una búsqueda lo más dinámica posible. La búsqueda de F1 (`GET /listings` y `HomePage`) tiene marca y modelo como texto libre, filtros de un solo valor, un botón «Aplicar» y ningún conteo: el comprador no sabe cuántos vehículos hay antes de filtrar ni qué opciones lo dejan sin resultados.

Al comparar con anuncios reales de la competencia también faltan datos que la gente busca: desempañador trasero, computadora de viaje, control de descenso, tarjeta de pesos y dimensiones al día (vehículos de trabajo), si el vendedor recibe un vehículo como parte de pago, el estado general del vehículo y el último dígito de la placa (por la restricción vehicular).

## What Changes

- **Catálogo**: 4 códigos nuevos en `VehicleFeature` (129 en total): `REAR_DEFROSTER` (COMFORT), `TRIP_COMPUTER` (TECHNOLOGY), `HILL_DESCENT_CONTROL` (SAFETY) y `WEIGHT_CARD_CURRENT` (HISTORY, solo con el bloque comercial), con glifo, textos es/en, espejo en `equipment.ts`, etiqueta para la IA y reglas de aplicación iguales en backend y portal.
- **Sinónimos de búsqueda** por código en i18n (es y en, sin tildes): «halógenos» encuentra los faros antiniebla, «climatizado» el climatizador automático, «retráctiles» los espejos abatibles, «llave inteligente» la entrada sin llave y el arranque por botón, «dual» o «reductora» la 4x4 con reductora. Los usan el paso de equipamiento del vendedor y el filtro de equipamiento de la búsqueda.
- **Datos del anuncio**: `acceptsTradeIn` (recibe vehículo como parte de pago; null = no declarado) y `condition` (estado general declarado por el vendedor: excelente, muy bueno, bueno, regular, para reparar) en el paso «Datos del anuncio» y en el detalle. `negotiable` se muestra también como insignia y filtro. `plate_last_digit` se deriva de la placa del vehículo; el detalle muestra «Placa termina en 7» y la placa completa nunca se expone.
- **API de búsqueda**: `GET /listings` acepta parámetros repetidos (marca, modelo, provincia, combustible, transmisión, tracción, carrocería, uso, tipo de cajón, color, estado, dígito de placa, equipamiento con «debe tener todas»), rangos de precio (por moneda), año, kilometraje y cilindrada, mínimos de asientos y carga, banderas (marchamo, RTV, único dueño, recibe vehículo, negociable, certificado), texto libre `q` sin tildes y más órdenes. Validación con topes y códigos estables `LISTING_SEARCH_*`. Los parámetros de un solo valor de F1 siguen funcionando.
- **Facetas**: `GET /listings/facets` con los mismos filtros devuelve los conteos de cada grupo con todos los filtros menos el suyo, las marcas por cantidad, los modelos de las marcas elegidas, las banderas y los mínimos y máximos de precio, año, kilometraje y cilindrada. Consultas agregadas con `GROUP BY` y `count(*) FILTER`, sin N+1, con caché corta configurable.
- **Migración V13** (`listing_search`): columnas `accepts_trade_in`, `vehicle_condition` y `plate_last_digit` con sus CHECK, e índices parciales sobre los anuncios publicados (GIN del equipamiento, fecha de publicación, relevancia, precio por moneda, año, kilometraje, marca y modelo en minúsculas, provincia).
- **Portal**: página de búsqueda nueva que reemplaza `HomePage`. Escritorio: panel lateral fijo con resultados en vivo (300 ms de espera, sin «Aplicar», resultados previos visibles mientras carga). Celular: «Filtros (n)» abre una hoja inferior con «Ver N vehículos» y «Limpiar». Marcas con buscador y conteos, modelos agrupados por marca, rangos con doble control y campos, chips con íconos, atajos de un toque, «Más filtros» plegable, chips de filtros activos con ×, orden y estado completo en la URL.

## Impact

- Backend: `listing` (dominio, DTO, repositorio, servicios, REST), `V13__listing_search.sql`, `application.properties` (caché `listing-facets` y job del dígito de placa).
- Frontend: `@motoria/api` (tipos, `buildQuery` con listas, `useListingFacets`, catálogo), `@motoria/ui` (glifos, estilos de insignias, cobertura i18n), `@motoria/i18n` (es y en), portal (búsqueda nueva, detalle, pasos «Datos del anuncio» y «Equipamiento»).
- Sin dependencias npm ni Maven nuevas. Sin tipo de cambio: el rango de precio filtra por la moneda del anuncio (design D5).
- Fuera de alcance: búsquedas guardadas y alertas (no hay consumidor de notificaciones para avisar), y el precio justo como orden.
