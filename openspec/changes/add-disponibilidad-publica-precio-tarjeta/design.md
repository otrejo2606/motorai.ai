# Design: disponibilidad pública para ver el vehículo y precio justo en la tarjeta

## D1. Lecturas públicas de la agenda

- `SafePointResource.listActive` y `AppointmentResource.slots` llevan `@PermitAll` a nivel de método (como
  `ai/rest/PricingResource`); la anotación de clase `@Authenticated` sigue cubriendo todo lo demás, incluido
  `POST /appointments`. `quarkus.security.jaxrs.deny-unannotated-endpoints=true` no cambia.
- `application.properties` no tiene permisos HTTP por ruta (`quarkus.http.auth.permission.*`) y el gateway no
  protege esas rutas, así que no hace falta nada más.
- Datos expuestos, revisados: `SafePointResponse` (id, nombre, provincia, cantón, dirección, horario, activo,
  `updatedAt`) y `AvailableSlotsResponse` (anuncio, punto, zona, minutos por franja, inicio y fin de cada franja). Ni
  vendedor, ni teléfonos, ni correos. `AvailabilityService.slots` no lee el usuario actual.
- Abuso: `RateLimitingFilter` limita por cliente y endpoint también las peticiones anónimas; no se agrega nada.

## D2. Bloque de citas siempre a la vista

- `BookingPanel` deja de tener estado abierto/cerrado: título, introducción y formulario siempre. El anuncio propio
  sigue mostrando solo el aviso «Este es su anuncio».
- El punto efectivo se deriva sin efectos: el que la persona eligió (si sigue en la lista) o, si no, `activePoints[0]`
  de la lista ordenada por cercanía. Así, si la ubicación del comprador llega después, el primero se actualiza solo
  mientras la persona no haya elegido. La hora elegida guarda su punto y solo vale si sigue entre las horas libres de
  ese punto (una hora ocupada entre tanto deja de estar marcada).
- Sin sesión, enviar guarda `{pointId, startsAt}` en `sessionStorage` con la clave `motoria.booking.<id del anuncio>`
  y llama a `useSignIn` con la ruta actual más `#agendar`. Al volver con sesión, un efecto lee la clave, la borra y
  restaura la elección; la persona confirma con «Solicitar la cita». Si `sessionStorage` no está disponible solo se
  pierde la elección.
- El ancla `#agendar` (al llegar desde la búsqueda, al volver de iniciar sesión o al pulsar «Contactar al vendedor»)
  desplaza el bloque bajo la cabecera y da el foco al título.
- Selector de día y hora (pedido del dueño al ver la demo, tomado de la comparativa): antes se listaban todos los días
  con todas sus horas, uno debajo del otro. Ahora hay una tira de días (solo los que tienen horas libres, con «lun / 28 /
  dic» en hora de Costa Rica, desplazable a lo ancho en móvil) y debajo solo las horas del día elegido, agrupadas en
  mañana (antes de las 12), tarde (12 a 18) y noche (desde las 18). El día efectivo también se deriva sin efectos: el
  elegido en la tira, o el de la hora elegida o restaurada, o el primero. Cambiar de día o de punto quita la hora. Día y
  hora son radios nativos (teclado y lectores de pantalla); el radio queda invisible sobre toda la tarjeta, que marca
  el foco. Sin cambios en el backend: la misma respuesta de franjas se agrupa en el cliente.
- `useApiClient` solo agrega `Authorization` cuando hay token (`client.ts`), así que las lecturas anónimas van sin
  token.
- Claves i18n retiradas: `appointments.booking.open`, `close`, `signIn`, `signInButton`. Nuevas: `signInHint`,
  `signInToConfirm` y, para el selector de día, `dayLegend` y `period.morning|afternoon|evening`. `slotsCount` cambia de
  texto: cuenta las horas del día elegido («… ese día»).

## D3. Veredicto guardado (V125)

- Número: la última migración de la rama era V124; las ramas remotas (`origin/master` llega a V25, la mayor otra rama
  a V40) y los worktrees de `D:/motor.ai/*` (máximo V42 fuera de esta rama) no usan V125.
- `listing.listing.fair_price_position varchar(10)` con CHECK `listing_fair_price_position_ck` (BELOW, WITHIN,
  ABOVE o nulo) y `fair_price_checked_at timestamptz`; índice parcial `ix_listing_published_fair_price_checked` sobre
  `fair_price_checked_at` con `status = 'PUBLISHED'` para el job. Columnas derivadas como `catalog_*_code` y
  `price_crc`: sin columnas de auditoría nuevas (la tabla ya las tiene) y sin RLS (ninguna migración del repositorio
  la usa).
- `ListingFairPricePort` (common/port), implementado en listing por `ListingFairPricePortAdapter`:
  `listingsToRefresh(checkedBefore, afterId, max)` y `saveVerdict(Verdict)`. El UPDATE masivo no toca la auditoría y
  solo escribe si el anuncio conserva el precio y la moneda con que se calculó (`price = ? and currency = ?`), así un
  veredicto calculado justo antes de un cambio de precio no queda pegado al precio nuevo. `saveVerdict` corre en su
  propia transacción (`REQUIRES_NEW`).
- `FairPriceService.compute` llama a `recordVerdict` después de grabar `ai_inference`. Posición: la de la estimación
  solo con estado `ESTIMATED` o `REFERENCE_BASED` y confianza distinta de `LOW`; si no, nula, siempre con fecha. Un
  error al grabar solo se registra en el log: la respuesta del precio justo no cambia.
- `Listing.changePublishedPrice` y `Listing.updateDeclaredData` (si cambia el monto o la moneda) llaman a
  `clearFairPrice()`. `ListingPriceNormalizer` no cambia el precio declarado (solo sus equivalentes en colones y
  dólares), por eso no borra el veredicto.

## D4. Job de refresco

- `FairPriceVerdictJob` (módulo ai), patrón de `ListingCatalogMatchJob`: `@Scheduled(every = 1h, delayed = 5m,
  SKIP)`, `motoria.pricing.verdict.enabled`, `batch-size` (200, tamaño de página), `max-per-run` (500, máximo de
  anuncios calculados por corrida, es decir, por hora) y `max-age` (`PT24H`). Recorre por id (cursor) los anuncios
  PUBLISHED con precio público con `fair_price_checked_at` nulo o anterior a `ahora - max-age`; cada anuncio se calcula
  en su propia transacción con `FairPriceService.refresh`, fuera de la caché, y un error solo cuenta como fallo y se
  reintenta en la siguiente corrida. El cursor evita repetir en la misma corrida un anuncio que falla. Al llegar a
  `max-per-run` la corrida termina; la siguiente empieza otra vez desde el primer id vencido.
- Tras desplegar V125 todos los anuncios publicados están sin veredicto: el catálogo se completa en varias corridas
  (500 por hora con los valores por omisión, unos 12 000 al día).
- Precio público: la consulta exige `priceOnRequest = false`, `price` y `currency` no nulos, y `refresh` tampoco
  calcula si el `MarketListing` llega sin precio o moneda (el puerto de mercado entrega el precio público, nulo con
  «Precio a consultar»). Sin esta regla esos anuncios nunca tendrían fecha (el UPDATE guardado por precio no
  escribe) y se recalcularían, con su `ai_inference`, en cada corrida.
- Costo: cada refresco graba un `ai_inference` (como la ficha): a lo sumo 500 por corrida y uno por anuncio publicado
  con precio al día, más los de las visitas fuera de la ventana de caché.
- El job está apagado en las pruebas (`backend/src/test/resources/application.properties`), como los demás.

## D5. Tarjetas

- `ListingSummaryResponse.fairPricePosition` (nulo si no hay veredicto, si el anuncio no está publicado o si es
  «Precio a consultar»). Se conserva el constructor sin el campo.
- `resultTags` (tarjeta de la vista dividida) pone el veredicto primero: `fairPrice` (WITHIN) o `belowMarket` (BELOW),
  con `title` «Según el precio justo de Motoria: anuncios parecidos y precios de referencia».
- `ListingCard` (cuadrícula de la búsqueda, inicio, favoritos y vitrinas) muestra el mismo chip primero en sus
  etiquetas y conserva el máximo de dos. Es la tarjeta que ve la mayoría en la búsqueda; `ResultCard` solo aparece con
  un vehículo abierto en pantalla ancha. Decisión del coordinador: el chip se mantiene en todas las `ListingCard`.
- ABOVE no muestra etiqueta: la ficha y el panel siguen explicando el detalle.
