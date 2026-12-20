# Tasks

Catálogo canónico de vehículos. Marcas: (A) agente, (B) puerta del dueño, (C) lo confirma el CI. Una marca [x] significa "escrito y revisado leyendo", nunca "compilado ni probado". Migraciones del rango F3 (V40 a V59): V41 y V42, sin colisión con master, las ramas remotas ni los worktrees de `D:/motor.ai` al 2026-12-06. Base: `origin/feat/comparador-precio` `566587a` (rama `feat/catalogo-vehiculos`); el PR va contra master después de mergear F3.

Rutas de evidencia relativas a `backend/src/main/java/ai/motoria/` (código), `backend/src/main/resources/` (migraciones y configuración), `backend/src/test/java/ai/motoria/` (pruebas) y `frontend/` (portales).

## 0. Puertas del dueño

- [x] 0.1 (B) Completar las marcas y modelos de Costa Rica que vPIC no trae (Hilux, Fortuner, Land Cruiser Prado, Rush, Yaris Cross, Creta, Picanto, Jimny, D-Max, Navara; Chery, Geely, Great Wall/Haval, Changan, DFSK, BAIC, MG, SsangYong, Jetour, Foton, Seat, Skoda, Citroen; y los pocos modelos de BYD, Peugeot, Renault, Dongfeng y Mahindra) desde el backoffice o la bandeja. No se inventaron datos (design D12). **Hecho en V70 (design D13):** 41 fabricantes con país ISO 3166-1, 36 marcas, 349 modelos, 107 alias de grafías locales y país ISO 3780 de cada WMI. Seat y Skoda no se cargaron porque no aparecen en el mercado medido.
- [ ] 0.2 (B) Fuente de las versiones (vPIC no trae ninguna): elegir de dónde salen y cargarlas con la importación CSV (design D10).
- [ ] 0.3 (B) Actualización periódica desde vPIC: autorizar e implementar `VpicCatalogSourcePort` y su corrida en `catalog.sync_run` (design D8).
- [ ] 0.4 (B) Revisar los pendientes iniciales que deje el primer paso del job sobre los anuncios existentes (`/catalog/pending` del backoffice).
- [ ] 0.5 (B) Aceptar la excepción de los tipos de vehículo y listas de versión con los códigos en español de OMNIA (design D1).
- [ ] 0.6 (B) Apache APISIX: `/catalog` público, `/admin/catalog` solo `ADMIN` y `PUT /listings/{id}/catalog` con sesión.
- [ ] 0.7 (B) Decidir si `ComparableRules.VERSION` sube a `comparables-v2` (design D7).
- [ ] 0.8 (B) Mergear F3 (`feat/comparador-precio`) antes de abrir este PR.

## 1. Base de datos

- [x] 1.1 (A) V41: esquema `catalog`, tablas de OMNIA con auditoría `NOT NULL`, CHECKs `_ck`, FKs internas, sin RLS ni GRANT, ASCII, sin función SQL. Evidencia: `db/migration/V41__catalogo_vehiculos.sql:18`, `:21`, `:39`, `:61`, `:86`, `:111`, `:149`.
- [x] 1.2 (A) Bandeja `pending` y uso `pending_listing` con estados, origen y decisión. Evidencia: `db/migration/V41__catalogo_vehiculos.sql:177` y `:211`.
- [x] 1.3 (A) Columnas nulas de códigos en `listing.listing` y `ai.reference_price` con sus índices, sin FK entre esquemas. Evidencia: `db/migration/V41__catalogo_vehiculos.sql:227`, `:235` a `:245`, `:249` y `:253`.
- [x] 1.4 (A) V42: carga de V2251 (76, 801, 138 y 221 grupos de modelos), `'system'`, `ON CONFLICT DO NOTHING`, acentos con `chr()`. Evidencia: `db/migration/V42__catalogo_vehiculos_carga.sql:12`, `:21`, `:44`, `:105`, `:236`, `:915`, `:1065`.
- [x] 1.4.1 (A) V42 igual a V2251 de OMNIA valor por valor (2026-12-12, con el archivo `V2251__catalogo_vehiculos_iso_carga.sql` entregado por el dueño): ambas cargadas en PostgreSQL 16 y comparadas columna por columna (código, nombre, fabricante, país, tipo, tipos de la marca, `source_ref` y tipo de origen del modelo): 76 fabricantes, 801 WMI, 138 marcas y 4845 modelos, 0 diferencias, incluidos los textos con acento. Los códigos de Motoria son los de OMNIA y NEXUS.
- [x] 1.5 (A) Pruebas de convención de V41 y V42. Evidencia: `common/persistence/MigrationVersionsTest.java:91` y `:132`.
- [x] 1.6 (A) Configuración del job y de la caché. Evidencia: `application.properties:255` a `:266`.
- [x] 1.7 (C) V1 a V42 aplicadas en orden sobre PostgreSQL 16 vacío (psql, una transacción por archivo, 2026-12-12): sin errores; carga 76 fabricantes, 801 WMI, 138 marcas, 4845 modelos (4847 nombres de 221 listas; 2 normalizan al mismo código) y 0 versiones. Las columnas de las entidades JPA del catálogo, `listing.listing` y `ai.reference_price` coinciden con el esquema creado. Falta la corrida del propio Flyway en el CI. Ahora también con el Flyway real (V1 a V43) en `common/persistence/PostgresIntegrationTest.java` (Flyway real sobre PostgreSQL 16; corre cuando existe `MOTORIA_IT_DB_URL` hacia una base `*_it`).

## 2. Módulo `catalog`

- [x] 2.1 (A) Normalización idéntica a OMNIA y sus pruebas. Evidencia: `catalog/domain/VehicleCatalogCodes.java:58`, `:93`, `:102`; `catalog/domain/VehicleCatalogCodesTest.java:25`.
- [x] 2.2 (A) Puerto `CatalogPort` y adaptador con emparejamiento por nivel, alias y pendientes. Evidencia: `common/port/CatalogPort.java:12`, `catalog/service/CatalogMatcher.java:63`, `:101`, `:189`; `catalog/service/CatalogPendingRecorder.java:30`; prueba `catalog/service/CatalogMatcherTest.java:84`.
- [x] 2.3 (A) WMI desde el VIN (sugerencia y consistencia). Evidencia: `catalog/service/CatalogWmiService.java:32` y `:63`; prueba `catalog/service/CatalogWmiServiceTest.java:51`.
- [x] 2.4 (A) Listas públicas con caché y escrituras del `ADMIN` que la vacían. Evidencia: `catalog/rest/CatalogResource.java:25`, `catalog/service/CatalogQueryService.java:37` a `:55`, `catalog/service/CatalogAdminService.java:64` a `:178`.
- [x] 2.5 (A) Importación CSV con informe por línea y revisión sin cargar. Evidencia: `catalog/service/CatalogCsvImportService.java:32`, `:52`; `catalog/service/CatalogVersionRules.java:41`; pruebas `catalog/service/CatalogCsvImportServiceTest.java:53` y `catalog/service/CatalogVersionRulesTest.java:22`.
- [x] 2.6 (A) Bandeja: listado, uso y decisión `APPROVED`, `MAPPED`, `REJECTED`. Evidencia: `catalog/service/CatalogPendingService.java:57`, `:72`, `:81`.
- [x] 2.7 (A) REST público y de `ADMIN` con roles y pruebas. Evidencia: `catalog/rest/AdminCatalogResource.java:35`, `catalog/rest/CatalogResource.java:23`; prueba `catalog/rest/CatalogResourceTest.java:73`.
- [x] 2.8 (A) Puerto de vPIC sin implementar. Evidencia: `catalog/integration/VpicCatalogSourcePort.java:11`, `catalog/integration/NoVpicCatalogSource.java:17`.
- [x] 2.9 (A) Códigos de error. Evidencia: `catalog/exception/CatalogErrorCodes.java:8`.

## 3. Anuncio y venta

- [x] 3.1 (A) Códigos en la entidad y en la respuesta. Evidencia: `listing/domain/Listing.java:201`, `listing/mapper/ListingMapper.java:106`, `listing/dto/ListingCatalogResponse.java`.
- [x] 3.2 (A) Emparejamiento al crear, editar y verificar, sin bloquear. Evidencia: `listing/service/ListingCatalogService.java:46` y `:64`; `listing/service/ListingPersistenceService.java:113` y `:144`; `listing/service/ListingPublicationGuard.java:58`; prueba `listing/service/ListingCatalogServiceTest.java:73`.
- [x] 3.3 (A) Job por lotes. Evidencia: `listing/service/ListingCatalogMatchJob.java:45` y `:75`; `listing/repository/ListingRepository.java:124` y `:134`.
- [x] 3.4 (A) Elección del vendedor en borradores. Evidencia: `listing/rest/ListingResource.java:116`, `listing/service/ListingCatalogService.java:93`; pruebas `listing/rest/ListingResourceTest.java:392`, `:414`, `:426`.
- [x] 3.5 (A) Tarjeta de catálogo en el paso de datos declarados. Evidencia: `apps/portal-cliente/src/pages/sell/CatalogChoiceCard.tsx:50`, `apps/portal-cliente/src/pages/sell/DeclaredDataStep.tsx:231`.

## 4. Búsqueda

- [x] 4.1 (A) Parámetros `make`, `modelCode`, `version` y validación de códigos. Evidencia: `listing/service/ListingSearchParser.java:85`, `:151`, `:159`.
- [x] 4.2 (A) Filtro por código con respaldo por slug y facetas dependientes con la regla de master. Evidencia: `listing/repository/ListingSearchSql.java:77`, `:80`, `:176`, `:189`, `:208`, `:339`; pruebas `listing/repository/ListingSearchSqlTest.java:293` a `:362`.
- [x] 4.3 (A) Facetas con todas las entradas activas y cuenta 0. Evidencia: `listing/service/ListingFacetService.java:106`, `:122`, `:137`; `listing/dto/ListingFacetsResponse.java:21`.
- [x] 4.4 (A) Portal: filtros dependientes, chips y URLs viejas convertidas. Evidencia: `apps/portal-cliente/src/pages/search/searchState.ts:262`, `apps/portal-cliente/src/pages/search/SearchFilters.tsx:226`, `:293`, `:354`; `apps/portal-cliente/src/pages/search/SearchPage.tsx:128`.

## 5. Precio justo (F3)

- [x] 5.1 (A) Códigos en el puerto de mercado y en el SQL con respaldo por texto. Evidencia: `common/port/MarketQuery.java:17`, `listing/repository/ListingMarketSql.java:27`; pruebas `listing/repository/ListingMarketSqlTest.java:53` y `:69`.
- [x] 5.2 (A) Comparables por código. Evidencia: `ai/service/ComparableRules.java:61` y `:137`; prueba `ai/service/CatalogPricingRulesTest.java:39`.
- [x] 5.3 (A) Precios de referencia con códigos, búsqueda por modelo y preferencia por versión. Evidencia: `ai/domain/ReferencePrice.java:81`, `ai/repository/ReferencePriceRepository.java:44`, `ai/service/FairPriceService.java:125` y `:137`, `ai/service/ReferencePriceService.java:84`.
- [x] 5.4 (A) Backoffice: selección del catálogo en precios de referencia. Evidencia: `apps/backoffice/src/pages/ReferencePricesPage.tsx:227` y `:264`.

## 6. Backoffice e i18n

- [x] 6.1 (A) Cliente API del catálogo. Evidencia: `packages/api/src/catalog.ts:263` (público) y `:326` (`ADMIN`).
- [x] 6.2 (A) Página de mantenimiento con importación CSV. Evidencia: `apps/backoffice/src/pages/CatalogPage.tsx:59`, `:152`, `:430`.
- [x] 6.3 (A) Bandeja de pendientes con uso y decisión. Evidencia: `apps/backoffice/src/pages/CatalogPendingPage.tsx:35` y `:139`.
- [x] 6.4 (A) Rutas y menú solo `ADMIN`. Evidencia: `apps/backoffice/src/App.tsx:77`, `:128`.
- [x] 6.5 (A) Textos es/en con paridad y errores. Evidencia: `packages/i18n/src/locales/es.ts:300` y `:2832`; `packages/i18n/src/locales/en.ts:301` y `:2828`.
- [x] 6.6 (A) Guardas de tipos. Evidencia: `packages/ui/src/i18nCoverage.ts:120` y `:175`.

## 7. Verificación (C)

- [x] 7.1 (C) `mvn test` local (2026-12-12): 653 pruebas, 0 fallos, incluidos los `@QuarkusTest`. Se corrigieron `CatalogMatcherTest` (faltaba un stub), el comentario de V41 que contenía la palabra prohibida y 5 pruebas REST que ya fallaban en la base 566587a (ver 8.1). Semgrep y gitleaks quedan para el CI.
- [x] 7.2 (C) Frontend: `npm run typecheck` y `npm run build` limpios en los 5 workspaces; `npm test` (Vitest, nuevo) 23 pruebas. Se corrigieron 2 errores de tipos que ya existían en la base (8.1). El repositorio no tiene lint configurado.
- [ ] 7.3 (B) Prueba manual: vender un vehículo con marca fuera del catálogo, decidir el pendiente y ver el anuncio emparejado tras el job.

## 8. Cierre: seguridad (OWASP Top 10 2021, ISO/IEC 27001:2022 anexo A) e i18n

- [x] 8.1 (A) Errores previos a este change: `GlobalExceptionMapper` convertía en 500 los 404/405/415 del framework (ahora conserva el estado con el cuerpo estable y sin el mensaje interno, A05); `UserResourcesTest` y `VehicleResourceTest` mandan JSON; `lng` es opción reservada de i18next (cambiaba el idioma del texto) y pasa a `lon` en `backoffice.partnerDetail.location`; comparación muerta en `NotaryTransfersPage`.
- [x] 8.2 (A) A04, integridad: la marca del registro manda sobre la elección del vendedor; con otra marca se descartan modelo y versión. Evidencia: `listing/service/ListingCatalogService.java` (`merge`); pruebas `ListingCatalogServiceTest` (`theRegistryMakeOverridesTheChoiceOfTheSellerUnderAnotherMake`).
- [x] 8.3 (A) A04, abuso de la bandeja: tope configurable de nombres nuevos del vendedor abiertos por anuncio (`motoria.catalog.pending.max-seller-names-per-listing`, 5). Evidencia: `catalog/service/CatalogPendingRecorder.java`, `CatalogPendingListingRepository.countOpenSellerNames`; prueba `CatalogPendingRecorderTest`.
- [x] 8.4 (A) A04/A05, límite de peticiones: el contador es por endpoint (clase y método) y no por ruta concreta; la IP del cliente la resuelve Quarkus y solo acepta `X-Forwarded-For` de proxies de confianza (`quarkus.http.proxy.trusted-proxies`, redes privadas por defecto, `MOTORIA_TRUSTED_PROXIES`). Evidencia: `common/security/RateLimitingFilter.java`, `application.properties`.
- [x] 8.5 (A) A03/A04, entrada: códigos, VIN, tipo y año validados en `/catalog` y `/admin/catalog` (400 antes de consultar o crear una clave de caché); `vehicleTypes` con tamaño máximo. Evidencia: `catalog/rest/CatalogCodeParam.java`, `CatalogResource.java`, `AdminCatalogResource.java`, `catalog/dto/CatalogRequests.java`; prueba `CatalogResourceTest` (`malformedCodesAreRejectedBeforeTheyReachTheCatalog`).
- [x] 8.6 (A) A09 / ISO A.8.15: una línea `catalog.audit` por escritura del ADMIN (alta, renombre, activar, importación CSV y decisión de pendientes) con el `sub` del token, sin datos personales. Evidencia: `catalog/service/CatalogAudit.java`.
- [x] 8.7 (A) ISO A.8.15, integridad de la decisión: bloqueo de fila (`PESSIMISTIC_WRITE`) al decidir un pendiente. Evidencia: `catalog/service/CatalogPendingService.java` (`decide`).
- [x] 8.8 (A) A01 / ISO A.5.15: pruebas negativas de vendedor ajeno y de anuncio fuera de borrador en `PUT /listings/{id}/catalog`. Evidencia: `ListingCatalogServiceTest`.
- [x] 8.9 (A) i18n: 2554 claves en es y en, mismos marcadores, sin textos en duro en las páginas del catálogo y traducción de todos los códigos de error de `catalog` y `listing`.
- [x] 8.10 (A) ISO A.8.11 / Ley 8968: el portal solo envía la clave WMI (posiciones 1 a 3, más 12 a 14 si la tercera es 9), nunca el VIN completo. Evidencia: `packages/api/src/catalog.ts` (`wmiKey`), `catalog/domain/VehicleCatalogCodes.java` (`wmiCandidates`); pruebas `packages/api/src/catalog.test.ts` y `catalog/domain/VehicleCatalogCodesTest.java`.
- [ ] 8.11 (B) A04, rendimiento: el filtro por marca y modelo con respaldo por texto (`ListingSearchSql.MAKE_KEY`, `MODEL_KEY`) no puede usar índice porque la tabla de acentos viaja como parámetro (`:slugFrom`, `:slugTo`). Opciones: escribir esas constantes en el SQL y crear un índice de expresión idéntico, o una columna generada con el slug; o aceptar el recorrido mientras el job deja todos los anuncios con código. El SQL ya corre contra el esquema real (8.13).
- [x] 8.12 (A) ISO A.8.15: bitácora `catalog.change_log` (V43, solo inserción) con acción, código, `sub` del token y fecha de cada escritura del ADMIN, en la misma transacción del cambio, además de la línea de log. Evidencia: `db/migration/V43__catalogo_bitacora.sql`, `catalog/domain/CatalogChangeLog.java`, `catalog/service/CatalogAuditTrail.java`; prueba `PostgresIntegrationTest` (`everyActionOfTheAuditTrailFitsTheChangeLog`).
- [x] 8.13 (A) Integración contra PostgreSQL: Flyway real aplica V1 a V43; existen todos los CHECK e índices con nombre declarados en las migraciones; carga del catálogo y `make_code_ck`; el SQL nativo de la búsqueda, todas sus facetas y los comparables del precio justo corre contra el esquema real. Evidencia: `common/persistence/PostgresIntegrationTest.java` (Flyway real sobre PostgreSQL 16; corre cuando existe `MOTORIA_IT_DB_URL` hacia una base `*_it`). En el CI: servicio `postgres:16` y `MOTORIA_IT_DB_URL=jdbc:postgresql://localhost:5432/motoria_it`.
- [x] 8.14 (A) Sincronía de las listas de valores del portal (`types.ts`) con 29 enums del backend. Evidencia: `common/domain/FrontendEnumSyncTest.java` (`REGISTRY_PAGE_IMAGE` es solo del servidor).
