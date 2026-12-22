# Gama alta y colección

## Why

El dueño aprobó (2026-12) una sección propia para vehículos de gama alta y de colección, con los mockups
`gama-alta.png` y `clasico.png` como referencia visual (el resultado debe verse igual o mejor). La lista fija de marcas
premium del buscador (`ListingSegments.PREMIUM_MAKES`) no alcanza: un Mercedes C200 AMG 2013 es gama alta aunque no
llegue a ₡35 M, y un clásico no tiene suficientes carros comparables para un precio justo automático.

## What Changes

- **Segmento «Gama alta» administrable** (reemplaza `ListingSegments.PREMIUM_MAKES`; el parámetro `premium` de la
  búsqueda sigue funcionando y ahora lee `listing.high_end`). Un anuncio entra por:
  1. marca premium (siempre, sin importar precio ni año);
  2. modelo (`MARCA:MODELO`) o versión deportiva/de lujo de cualquier marca (AMG, M, RS, S line, GR, Type R, Nismo,
     Raptor, Denali, Platinum, Limited…), buscada en el modelo y la versión del catálogo y en el título;
  3. precio ≥ umbral (₡35 M por defecto; dólares con el tipo de cambio del sistema) como ruta **adicional**;
  4. decisión manual del backoffice (incluir o excluir) con motivo.
  Se guarda por qué entró cada anuncio y solo lo ve el backoffice.
- **Colección y clásicos**: el vendedor marca su carro (25 años o más sobre el año actual, configurable) y llena
  originalidad, restauración (Original, Restaurado, Concurso, Restomod), estado, dueños, historia y documentos; el
  backoffice aprueba, verifica documentos, revisa chasis y VIN contra el Registro y registra la valoración por
  especialista y la inspección de especialista.
- **Anuncio premium**: «Inspección extendida» solo con una inspección extendida vigente; «Precio a consultar» (el
  precio no se publica pero se usa para buscar) con «Solicitar precio»; «Solo compradores verificados» (identidad
  nivel 2) para escribir al vendedor; «Hablar con asesor» deja una solicitud que el backoffice pasa a venta asistida.
- **Reservar con depósito**: cobro en línea con el módulo de pagos en la moneda del anuncio (₡500 000 o US$1 000,
  configurables), el anuncio muestra «Reservado» 7 días (configurable) y el backoffice devuelve el depósito si el carro
  no coincide con el informe o lo aplica a la compra.
- **Portal**: `/gama-alta` con pestañas «Gama alta» y «Colección y clásicos», portada oscura con dorado, filtros por
  tipo con conteo, tarjetas grandes, «N vehículos» (sin «desde ₡35 M») y bloque de servicios; ficha propia de clásico;
  bloque «Gama alta» en la ficha normal; opción del menú «Gama alta y colección»; sección opcional en el paso «Venta y
  citas» del asistente y en `/my-listings/:id/gama-alta`.
- **Backoffice**: `/gama-alta` con anuncios (motivo y decisión manual), documentos por revisar, depósitos, solicitudes
  al asesor y reglas (solo ADMIN).
- Migración **V100** (esquema `highend`, columnas `high_end`, `collection`, `price_on_request` en `listing.listing`,
  `COLLECTION_DEPOSIT` en el CHECK de cobros), seed `deploy/demo/seed/gama-alta.sql`.

## Impact

- Módulo nuevo `ai.motoria.highend`; en `listing`: `ListingSegmentPort`, `ListingContactGatePort`, vitrina
  `/showcase/*`, precio público nulo con «Precio a consultar», búsqueda `premium` por `high_end`.
- `ChargePurpose.COLLECTION_DEPOSIT`.
- Régimen legal de placas especiales y revisión técnica de vehículos de colección en Costa Rica: **pendiente de
  verificación por el dueño** (ver design D9). No se afirma ninguna norma; el texto es configurable y vacío.
