# Tasks

Marcas: (A) agente, (B) puerta del dueño. Una marca [x] significa «escrito», nunca «compilado ni probado»; eso lo confirma el CI. Migración: **V13**, dentro del rango de F1 (V1 a V19); V11 (`listing_vehicle_features`) y V12 (`notary`) ya están en esta rama.

Rutas de evidencia relativas a `backend/src/main/java/ai/motoria/` (código), `backend/src/main/resources/` (migraciones y configuración), `backend/src/test/java/ai/motoria/` (pruebas) y `frontend/` (web).

## 0. Puertas del dueño

- [ ] 0.1 (B) Correr el CI completo de la rama (`mvn verify`, typecheck y build del frontend, Semgrep, gitleaks, trivy) y la prueba rápida del broker si aplica.
- [ ] 0.2 (B) Confirmar que ninguna otra rama o worktree usa V13 antes de fusionar.
- [ ] 0.3 (B) Revisar en un navegador la búsqueda en escritorio y en celular (hoja inferior, foco, Escape, modo oscuro) y con lector de pantalla.
- [ ] 0.4 (B) Tras desplegar, mirar los planes de `GET /listings` y `GET /listings/facets` con datos reales (`EXPLAIN ANALYZE`) y ajustar `MOTORIA_LISTING_FACETS_CACHE_TTL` si hace falta.
- [ ] 0.5 (B) Confirmar que el job del dígito de placa terminó de rellenar los anuncios existentes (`plate_last_digit IS NULL` en publicados con placa numérica).

## 1. Catálogo y datos del anuncio (design D7, D8, D13)

- [x] 1.1 (A) 4 códigos nuevos con categoría: `listing/domain/VehicleFeature.java`; etiquetas para la IA: `listing/domain/EquipmentLabels.java`; regla de la tarjeta de pesos: `listing/domain/ListingEquipmentPolicy.java` (`COMMERCIAL_DOCUMENT_FEATURES`).
- [x] 1.2 (A) Espejo del catálogo y regla: `frontend/packages/api/src/equipment.ts`; glifos: `frontend/packages/ui/src/icons/FeatureIcon.tsx`; textos: `frontend/packages/i18n/src/locales/es.ts` y `en.ts` (`features`).
- [x] 1.3 (A) Conteo 125 a 129 en `openspec/changes/add-caracteristicas-vehiculo/` (proposal, design D1, tasks 1.1, spec).
- [x] 1.4 (A) Sinónimos: `featureKeywords` y `drivetrainKeywords` en es/en; cobertura en `frontend/packages/ui/src/i18nCoverage.ts`; búsqueda en `frontend/apps/portal-cliente/src/pages/sell/equipmentPresets.ts` (`featureMatches`, `drivetrainMatches`) usada por `pages/sell/EquipmentStep.tsx` y `pages/search/SearchFilters.tsx`.
- [x] 1.5 (A) `VehicleCondition`: `listing/domain/VehicleCondition.java`; campos `acceptsTradeIn`, `condition` y `plateLastDigit` en `listing/domain/Listing.java`, `listing/dto/CreateListingRequest.java`, `UpdateListingRequest.java`, `ListingResponse.java`, `ListingSummaryResponse.java` y `listing/mapper/ListingMapper.java`; error `LISTING_CONDITION_UNKNOWN` en `listing/exception/ListingErrorCodes.java`.
- [x] 1.6 (A) Dígito de placa: `listing/domain/PlateDigit.java`; al crear y actualizar en `listing/service/ListingPersistenceService.java`; relleno de los existentes en `listing/service/ListingPlateDigitBackfillJob.java` con su configuración en `application.properties` (apagado en `backend/src/test/resources/application.properties`).
- [x] 1.7 (A) Portal: selectores en `pages/sell/DeclaredDataStep.tsx`, reenvío en `pages/sell/EquipmentStep.tsx`, insignias y filas en `pages/ListingDetailPage.tsx`, tipos en `frontend/packages/api/src/types.ts`.

## 2. Backend: búsqueda y facetas (design D1 a D6)

- [x] 2.1 (A) Filtro multivalor: `listing/domain/ListingFilter.java`, `listing/domain/ListingSort.java` (7 órdenes), `listing/domain/ListingFacetGroup.java`, `listing/dto/ListingSearchRequest.java` (`@BeanParam`).
- [x] 2.2 (A) Validación y códigos `LISTING_SEARCH_TOO_MANY_VALUES`, `LISTING_SEARCH_VALUE_UNKNOWN`, `LISTING_SEARCH_VALUE_INVALID`, `LISTING_SEARCH_RANGE_INVALID`: `listing/service/ListingSearchParser.java`, `listing/exception/ListingErrorCodes.java`; textos de error en es/en.
- [x] 2.3 (A) SQL de fragmentos fijos con parámetros nombrados: `listing/repository/ListingSearchSql.java`; ejecución en dos pasos: `listing/repository/ListingRepository.java`; servicio: `listing/service/ListingSearchService.java`.
- [x] 2.4 (A) Facetas con la regla «todos menos el propio grupo» y caché `listing-facets`: `listing/service/ListingFacetService.java`, `listing/dto/ListingFacetsResponse.java`, `application.properties` (`MOTORIA_LISTING_FACETS_CACHE_TTL`).
- [x] 2.5 (A) Endpoints `GET /listings` multivalor y `GET /listings/facets`: `listing/rest/ListingResource.java`; servicio de fachada: `listing/service/ListingService.java`.
- [x] 2.6 (A) Migración: `db/migration/V13__listing_search.sql` (columnas con CHECK, índices parciales, sin DROP ni UPDATE, auditoría sin tocar).

## 3. Frontend: búsqueda (design D9 a D12)

- [x] 3.1 (A) Cliente: listas repetidas en `frontend/packages/api/src/client.ts` (`QueryParam`, `buildQuery`) y `index.ts`; tipos de búsqueda y facetas en `types.ts`; `useListingFacets` en `hooks.ts`.
- [x] 3.2 (A) Estado en la URL: `frontend/apps/portal-cliente/src/pages/search/searchState.ts` (lectura tolerante, escritura corta, conteo de filtros activos, limpiar).
- [x] 3.3 (A) Rango doble: `pages/search/RangeSlider.tsx`.
- [x] 3.4 (A) Panel de filtros: `pages/search/SearchFilters.tsx` (marcas con buscador y «Ver todas», modelos por marca, moneda, precio, año, kilometraje, cilindrada, carrocería, tracción, combustible, transmisión, «Más filtros» con provincia, dígito de placa, colores, asientos, estado, equipamiento, condiciones de venta, uso y bloque comercial condicional; atajos `QuickChips`).
- [x] 3.5 (A) Página: `pages/search/SearchPage.tsx` (espera de 300 ms, resultados previos visibles, chips activos, orden, paginación, tarjeta con insignias, hoja inferior con foco atrapado y Escape) y `pages/search/search.css` (44 px, modo oscuro por tokens, movimiento reducido); ruta `/` en `App.tsx`; `pages/HomePage.tsx` eliminada.
- [x] 3.6 (A) Textos es (usted) y en con paridad, plurales con base, `_one` y `_other`: bloques `search`, `sort`, `condition`, `errors`, `fields`, `listing` y `sell.data` de `frontend/packages/i18n/src/locales/es.ts` y `en.ts`; insignias en `frontend/packages/ui/src/styles.css`.

## 4. Pruebas (escritas, no ejecutadas)

- [x] 4.1 (A) `listing/service/ListingSearchParserTest.java`: multivalor, pares marca:modelo, topes, valores desconocidos, rangos invertidos, texto sin tildes ni comodines.
- [x] 4.2 (A) `listing/repository/ListingSearchSqlTest.java`: fragmentos fijos, valores solo como parámetros (marca hostil), exclusión del propio grupo.
- [x] 4.3 (A) `listing/domain/PlateDigitTest.java`; `listing/service/ListingPersistenceServiceEquipmentTest.java` (condiciones de venta, dígito de placa, estado desconocido).
- [x] 4.4 (A) `listing/domain/VehicleFeatureCatalogTest.java` (129), `ListingEquipmentPolicyTest.java`, `EquipmentLabelsTest.java`; `listing/rest/ListingResourceTest.java` y `listing/service/ListingServiceTest.java` con las firmas nuevas.
- [x] 4.5 (A) `common/persistence/MigrationVersionsTest.java`: V13 presente, columnas, CHECK, índices, sin DROP, UPDATE ni cambios de auditoría.
- [ ] 4.6 (A) Pendiente: pruebas de `ListingFacetService` contra la base (Testcontainers) y de `ListingPlateDigitBackfillJob`. Avance 2026-12-12: el SQL de `ListingSearchSql` (búsqueda y todas las facetas) corre contra el esquema real en `common/persistence/PostgresIntegrationTest.java` (Flyway real sobre PostgreSQL 16; corre cuando existe `MOTORIA_IT_DB_URL` hacia una base `*_it`); faltan las pruebas del servicio y del job con datos.
- [x] 4.7 (A) Prueba de sincronía de `VEHICLE_CONDITIONS` (y otras 28 listas) entre `types.ts` y los enums. Evidencia: `backend/src/test/java/ai/motoria/common/domain/FrontendEnumSyncTest.java`.

## 5. Fuera de este cambio

- Búsquedas guardadas y alertas (sin consumidor de notificaciones), orden por precio justo, logos de marcas, conteos por característica (design D14).
