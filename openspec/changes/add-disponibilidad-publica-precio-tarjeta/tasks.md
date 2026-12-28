# Tareas · add-disponibilidad-publica-precio-tarjeta

## A. Disponibilidad para ver el vehículo, abierta y pública

- [x] `@PermitAll` en `GET /safe-points` y javadoc — `backend/src/main/java/ai/motoria/appointment/rest/SafePointResource.java:17`, `:30`
- [x] `@PermitAll` solo en `GET /appointments/listings/{listingId}/slots`; la clase sigue `@Authenticated` (POST de la
      cita incluido) — `backend/src/main/java/ai/motoria/appointment/rest/AppointmentResource.java:39` (`@Authenticated`),
      `:71` (`@PermitAll`); javadoc en `:35` y `:66`
- [x] Javadoc de `AvailabilityService.slots` (no lee el usuario actual) — `backend/src/main/java/ai/motoria/appointment/service/AvailabilityService.java:95`
- [x] Revisado: `SafePointResponse` y `AvailableSlotsResponse` sin datos de personas; sin `quarkus.http.auth.permission`
      por ruta en `application.properties` ni rutas protegidas en el gateway — `design.md` D1
- [x] Pruebas: anónimo 200 en ambos GET, anónimo 401 en `POST /appointments`, `/appointments/mine` y la disponibilidad
      del vendedor — `backend/src/test/java/ai/motoria/appointment/rest/AppointmentPublicReadsTest.java:83`, `:91`, `:100`
      (no había pruebas que esperaran 401 en esos GET)
- [x] Bloque a la vista sin botón de abrir ni cerrar, también sin sesión — `frontend/apps/portal-cliente/src/pages/appointments/BookingPanel.tsx:133`
- [x] Primer punto de la lista ordenada (`activePoints[0]`) elegido sin clics; la persona puede cambiarlo — `BookingPanel.tsx:178`
- [x] Sin sesión: «Iniciar sesión para confirmar la cita», guarda punto y hora en `sessionStorage` (clave con el id
      del anuncio) y vuelve a `#agendar` — `BookingPanel.tsx:47`, `:205`, `:386`
- [x] Al volver con sesión restaura y borra la elección — `BookingPanel.tsx:65`, `:162`
- [x] Ancla `#agendar`: desplaza y da foco al título, sin la lógica de abrir — `BookingPanel.tsx:111`
- [x] Selector de día y hora (pedido del dueño tras ver la demo): tira de días con horas libres y, debajo, solo las
      horas del día elegido agrupadas en mañana, tarde y noche, en vez de listar todos los días con todas sus horas.
      Sin elección vale el día de la hora elegida (o restaurada) o el primero; cambiar de día o de punto borra la hora —
      `BookingPanel.tsx:155`, `:215`, `:221`, `:249`, `:296`, `:309`; agrupación por parte del día en hora de Costa
      Rica — `frontend/apps/portal-cliente/src/pages/appointments/appointmentUtils.ts:30`, `:39`, `:49`; partes cortas
      del día («lun», «28», «dic») — `frontend/packages/ui/src/format.ts:95`; estilos de la tira y de las horas, con el
      radio invisible sobre toda la tarjeta — `appointments.css:184`, `:222`; la tira no se sale de la tarjeta
      (`min-width: 0` en el bloque y su fieldset, que por omisión mide lo que su contenido) — `:178`; desde 640 px los
      días bajan de fila en una cuadrícula en vez de desplazarse — `:346`
- [x] i18n del selector: `dayLegend`, `period.morning|afternoon|evening` y `slotsCount` ahora cuenta las horas del
      día elegido («… ese día») — `frontend/packages/i18n/src/locales/es.ts:3805`, `en.ts:3799`
- [x] Pruebas del selector: cambiar de día muestra solo las horas de ese día y su parte del día —
      `BookingPanel.test.tsx:133`; hora de Costa Rica, cortes de las 12 y las 18, orden sin grupos vacíos y día de Costa
      Rica — `frontend/apps/portal-cliente/src/pages/appointments/appointmentUtils.test.ts:10`, `:16`, `:23`, `:35`
- [x] `useApiClient` sin token cuando no hay sesión (solo agrega `Authorization` con token) — `frontend/packages/api/src/client.ts:243`
- [x] CSS del botón de abrir retirado — `frontend/apps/portal-cliente/src/pages/appointments/appointments.css`
- [x] i18n: retiradas `open`, `close`, `signIn`, `signInButton`; nuevas `signInHint` y `signInToConfirm` —
      `frontend/packages/i18n/src/locales/es.ts:3793`, `en.ts:3786`
- [x] Pruebas de frontend del bloque (no había pruebas que pulsaran el botón de abrir) —
      `frontend/apps/portal-cliente/src/pages/appointments/BookingPanel.test.tsx:89`, `:105`, `:120`, `:156`
- [x] e2e del comprador sin el clic en el botón de abrir el bloque, que ya no existe, y con el selector de día: elige el
      último día de la tira y su última hora, y compara «Mis citas» con el nombre del día de la tira —
      `frontend/e2e/tests/04-comprador.e2e.js:98`, `:106`

## B. Chip de precio justo en la tarjeta

- [x] V125 (número libre en la rama, en las ramas remotas y en los worktrees de `D:/motor.ai/*`): columnas, CHECK
      `listing_fair_price_position_ck` e índice parcial — `backend/src/main/resources/db/migration/V125__precio_justo_tarjeta.sql:12`, `:17`, `:21`
- [x] Entidad `Listing`: campos derivados y `clearFairPrice()` — `backend/src/main/java/ai/motoria/listing/domain/Listing.java:122`, `:1156`
- [x] Borrar el veredicto al cambiar el precio o la moneda — `Listing.java:617` (`updateDeclaredData`), `:845`
      (`changePublishedPrice`); `ListingPriceNormalizer` no cambia el precio declarado (design D3)
- [x] Puerto `ListingFairPricePort` con `Verdict(listingId, position, checkedAt, price, currency)` y la consulta de
      anuncios por refrescar — `backend/src/main/java/ai/motoria/common/port/ListingFairPricePort.java:13`, `:36`
- [x] Implementación en listing (UPDATE masivo sin auditoría, guardado por precio y moneda, `REQUIRES_NEW`) —
      `backend/src/main/java/ai/motoria/listing/service/ListingFairPricePortAdapter.java:32`, `:41`;
      `backend/src/main/java/ai/motoria/listing/repository/ListingRepository.java:167`, `:173`, `:187`, `:203`
- [x] La consulta del job excluye «Precio a consultar» y los anuncios sin precio o moneda (si no, nunca tendrían fecha
      y se recalcularían en cada corrida) — `ListingRepository.java:170`, `:176`
- [x] `FairPriceService` graba el veredicto tras calcular (posición solo con `ESTIMATED`/`REFERENCE_BASED` y confianza
      no `LOW`; un fallo no rompe la respuesta) y `refresh` fuera de la caché, que no calcula sin precio público o
      moneda — `backend/src/main/java/ai/motoria/ai/service/FairPriceService.java:103`, `:106`, `:147`, `:155`, `:172`
- [x] Job `FairPriceVerdictJob` (cada 1 h, retraso 5 min, SKIP, `enabled`, páginas de `batch-size` 200, tope
      `max-per-run` 500 por corrida, `max-age` 24 h, error por anuncio capturado) —
      `backend/src/main/java/ai/motoria/ai/service/FairPriceVerdictJob.java:39`, `:45`, `:61`, `:69`;
      configuración comentada en `backend/src/main/resources/application.properties:678`-`:683`
- [x] Job apagado en las pruebas, junto a los demás jobs — `backend/src/test/resources/application.properties:36`
- [x] `ListingSummaryResponse.fairPricePosition` y mapper — `backend/src/main/java/ai/motoria/listing/dto/ListingSummaryResponse.java:74`;
      `backend/src/main/java/ai/motoria/listing/mapper/ListingMapper.java:285`, `:292`
- [x] `ListingResourceTest` construye el resumen con el campo y lo verifica en el JSON —
      `backend/src/test/java/ai/motoria/listing/rest/ListingResourceTest.java:308`
- [x] Tipo en el frontend — `frontend/packages/api/src/types.ts:401`
- [x] Chip en `ResultCard` (vista dividida) con title explicativo; ABOVE sin chip —
      `frontend/apps/portal-cliente/src/pages/search/resultTags.ts:36`, `ResultCard.tsx:121`, `search.css:921`
- [x] Chip también en todas las tarjetas `ListingCard` (cuadrícula de la búsqueda, inicio, favoritos y vitrinas;
      decisión del coordinador) — `frontend/apps/portal-cliente/src/components/ListingCard.tsx:68`, `:165`;
      `listing-card.css:194`
- [x] i18n `searchSplit.tags.fairPrice`, `belowMarket`, `fairPriceTitle` — `es.ts:7023`, `en.ts:7012`
- [x] Pruebas unitarias del servicio y del job (puertos simulados) — `backend/src/test/java/ai/motoria/ai/service/FairPriceVerdictTest.java`:
      `:43` posición solo con estimación válida y confianza no `LOW`; `:58` el veredicto se envía con el precio y la
      moneda del cálculo; `:77` confianza baja envía posición nula con fecha; `:92` un fallo del puerto no rompe el
      precio justo; `:104` anuncio vendido o inexistente no se calcula; `:121` anuncio sin precio público o sin moneda
      no se calcula; `:140` el job recorre las páginas con cursor y sigue tras un fallo; `:169` el job se detiene en
      `max-per-run` y no pide la página siguiente
- [x] Pruebas de la entidad: cambiar el precio publicado, editar el precio o la moneda borran el veredicto; editar con
      el mismo precio lo conserva — `backend/src/test/java/ai/motoria/listing/domain/ListingFairPriceVerdictTest.java:39`, `:47`, `:61`
- [x] Pruebas sobre PostgreSQL real (etiqueta `postgres`, `backend/scripts/it-postgres.sh`) —
      `backend/src/test/java/ai/motoria/postgres/FairPriceVerdictPostgresTest.java`: `:57` `listFairPriceDue` devuelve
      el publicado con veredicto de 30 h y el publicado sin veredicto, y no el publicado de 2 h, el no publicado
      (EXPIRED) sin veredicto ni el publicado con «Precio a consultar»; `:78` el cursor por id no repite el id del cursor ni los
      anteriores y sí devuelve el siguiente; `:100` `updateFairPrice` escribe con precio (otra escala) y moneda iguales,
      devuelve 0 si cambió el precio o la moneda y acepta posición nula con fecha
- [x] Pruebas de frontend del chip — `frontend/apps/portal-cliente/src/pages/search/resultTags.test.ts:33`,
      `SearchPage.test.tsx:273`

## Pendiente del dueño

- [ ] CI: compilación, pruebas backend (incluidas las de PostgreSQL con V125) y frontend; no se ejecutó nada localmente
- [ ] Prueba manual: abrir una ficha sin sesión, elegir hora, iniciar sesión y confirmar que vuelve con la elección
- [ ] Vigilar el volumen de `ai_inference` tras el primer día del job (a lo sumo 500 cálculos por corrida, uno por
      anuncio publicado con precio al día)
