# Tasks

Fase F3. Marcas: (A) agente, (B) puerta del dueño. Una marca [x] significa "escrito", nunca "compilado ni probado"; eso lo confirma el CI. Migraciones reservadas: **V40 a V59** (usada V40). Base: `origin/master` `fea8805` (rama `feat/comparador-precio`). Este change se archiva solo después de la tarea 0.7 (archivar) de `define-plataforma-motoria`, porque su delta modifica la spec base.

Rutas de evidencia relativas a `backend/src/main/java/ai/motoria/` (código), `backend/src/main/resources/` (migraciones y configuración), `backend/src/test/java/ai/motoria/` (pruebas) y `frontend/` (portales).

## 0. Puertas del dueño

- [ ] 0.1 (B) Proveedor y clave del LLM para redactar las explicaciones del asistente (`MOTORIA_AI_PROVIDER`, `MOTORIA_AI_MODEL` y la clave en el gestor de secretos). Mientras siga `stub`, el asistente usa los textos fijos (design D7). `MOTORIA_RECOMMENDATION_LLM_ENABLED=false` lo apaga sin cambiar el proveedor de los demás casos.
- [ ] 0.2 (B) Fuente externa de precios de mercado con permiso de uso (puerta 3.1 de la base). El puerto `ExternalPriceSourcePort` existe y no está implementado (design D3).
- [ ] 0.3 (B) Coeficientes y mínimos del precio justo y pesos del asistente (`motoria.pricing.*` y `motoria.recommendation.*`): los valores por defecto son razonables pero no calibrados (design D4, D5 y D7).
- [ ] 0.4 (B) Carga inicial de precios de referencia (marca, modelo, año, fuente declarada, fecha y vigencia) desde el backoffice para el arranque en frío.
- [ ] 0.5 (B) Datos de consumo y mantenimiento por marca, modelo y años, con su fuente; sin ellos el comparativo muestra "Sin dato" (design D8).
- [ ] 0.6 (B) Apache APISIX: rutas de `/pricing` (públicas, salvo `POST /pricing/recommendations` con sesión), `/admin/pricing` (`ADMIN`) y `/backoffice/pricing` (`BACKOFFICE` y `ADMIN`).
- [ ] 0.7 (B) Revisión legal del rotulado de anuncios patrocinados y del texto "ningún anuncio sube por ser patrocinado", antes de que exista el módulo `promotion`.
- [ ] 0.8 (B) Archivar `define-plataforma-motoria` (su tarea 0.7) antes de archivar este change.

## 1. Plataforma (`common`, `listing`, `inspection`)

- [x] 1.1 (A) Puertos entre módulos (design D2). Evidencia: `common/port/ListingMarketPort.java:12`, `common/port/MarketListing.java:20` (`sponsored` en `:51`), `common/port/MarketQuery.java:18`, `common/port/InspectionDamagePort.java:11`, `common/port/DamageSummary.java`.
- [x] 1.2 (A) Mercado de anuncios con SQL nativo de fragmentos fijos y parámetros con nombre, con el literal de estado de los índices parciales. Evidencia: `listing/repository/ListingMarketSql.java:19` (`SELECT_SOLD`), `listing/repository/ListingRepository.java:48` (`marketIds`), `listing/service/ListingMarketPortAdapter.java:68` (búsqueda) y `:113` (`sponsored` siempre `false`).
- [x] 1.3 (A) Resumen de daños por inspección sin contar los descartados. Evidencia: `inspection/repository/DamageFindingRepository.java:23`, `inspection/service/InspectionDamagePortAdapter.java:29`.

## 2. Base de datos y configuración

- [x] 2.1 (A) V40 en el esquema `ai`: `reference_price` y `running_cost` con auditoría `NOT NULL`, CHECKs `_ck`, índices parciales de las consultas reales e índice de vendidos; ASCII, sin `UPDATE` ni FK entre esquemas (design D11). Evidencia: `db/migration/V40__comparador_precio.sql:11`, `:47`, `:56`, `:87` y `:96`.
- [x] 2.2 (A) Rango F3 V40 a V59 en la prueba de convención y prueba de V40. Evidencia: `backend/src/test/java/ai/motoria/common/persistence/MigrationVersionsTest.java:45` a `:58` y `:62`.
- [x] 2.3 (A) Bloque F3 de configuración con valores por defecto en código. Evidencia: `application.properties:346` (caché `fair-price` en `:390`, asistente desde `:394`), `ai/service/PricingSettings.java:11`, `ai/service/PricingParameters.java:72` (`defaults`).

## 3. Precio justo (`ai`, `PRICE_ESTIMATE`)

- [x] 3.1 (A) Casos de uso nuevos. Evidencia: `ai/domain/AiUseCase.java:12` (`PRICE_ESTIMATE`) y `:13` (`BUYER_RECOMMENDATION`).
- [x] 3.2 (A) Precios de referencia auditados, retiro sin edición y caché vaciada. Evidencia: `ai/domain/ReferencePrice.java:86` y `:113`, `ai/repository/ReferencePriceRepository.java:23`, `ai/service/ReferencePriceService.java:52`.
- [x] 3.3 (A) Puerto de fuente externa sin implementar (puerta 0.2). Evidencia: `ai/integration/ExternalPriceSourcePort.java:12`, `ai/integration/NoExternalPriceSource.java:13`.
- [x] 3.4 (A) Modelo `fair-price-v1`: ajustes, mediana y percentiles, peso de la referencia, rango y posición (design D4). Evidencia: `ai/service/FairPriceModel.java:51`, `:87` (peso), `:145` a `:204` (ajustes).
- [x] 3.5 (A) Confianza siempre presente y estados con baja confianza o sin rango (design D5). Evidencia: `ai/service/FairPriceModel.java:74` (sin rango), `:104` (confianza), `:117` (estados).
- [x] 3.6 (A) Factores principales, vendidos con último precio publicado y referencias con su peso. Evidencia: `ai/service/FairPriceModel.java:218`.
- [x] 3.7 (A) Servicio con comparables, daños, referencias, registro en `ai_inference` y caché. Evidencia: `ai/service/FairPriceService.java:70` (`@CacheResult`) y `:110` (registro).
- [x] 3.8 (A) Pruebas del modelo y de la confianza. Evidencia: `backend/src/test/java/ai/motoria/ai/service/FairPriceModelTest.java`.

## 4. Comparables y comparativo

- [x] 4.1 (A) Reglas `comparables-v1` con criterio visible, sin leer `sponsored`. Evidencia: `ai/service/ComparableRules.java:53` y `:96`, `ai/service/ComparablesService.java:30`.
- [x] 4.2 (A) Comparativo de 2 a 4 con daños, precio justo, consumo y mantenimiento cargados y seguro y crédito "No disponible todavía". Evidencia: `ai/service/ComparisonService.java:50` y `:90`, `ai/domain/RunningCost.java:77`, `ai/repository/RunningCostRepository.java:24`, `ai/service/RunningCostService.java:47`.
- [x] 4.3 (A) Pruebas de comparables y del SQL nativo. Evidencia: `backend/src/test/java/ai/motoria/ai/service/ComparableRulesTest.java`, `backend/src/test/java/ai/motoria/listing/repository/ListingMarketSqlTest.java`.

## 5. Asistente híbrido (`BUYER_RECOMMENDATION`)

- [x] 5.1 (A) Reglas `recommendation-rules-v1` con razones como códigos; orden independiente de `sponsored`. Evidencia: `ai/service/RecommendationRules.java:56` y `:101`.
- [x] 5.2 (A) Contrato del LLM y validación de su salida (design D7). Evidencia: `ai/service/AiPrompts.java:47` y `:49`, `ai/service/RecommendationExplanationValidator.java:70` y `:134`.
- [x] 5.3 (A) Textos fijos en español e inglés como respaldo; `stub` sin llamada al modelo; fallas descartadas. Evidencia: `ai/service/RecommendationTemplates.java:64`, `ai/service/RecommendationService.java:174` (`word`), `:184` (`stub`), `:193` y `:195` (falla del proveedor) y `:207` (validación); los textos `pricing.reason.*` del portal repiten los de `RecommendationTemplates` (`frontend/packages/i18n/src/locales/es.ts:2727`, `en.ts:2723`).
- [x] 5.4 (A) Registro en `ai_inference` con entradas por referencia, versión, salida, explicación entregada y confianza. Evidencia: `ai/service/RecommendationService.java:95` y `:149`.
- [x] 5.5 (A) Pruebas de reglas (incluye patrocinado no elevado y orden independiente), validación y respaldo con textos fijos. Evidencia: `backend/src/test/java/ai/motoria/ai/service/RecommendationRulesTest.java:79` y `:94`, `RecommendationExplanationValidatorTest.java`, `RecommendationServiceTest.java`.
- [x] 5.6 (A) El modelo nunca se llama con una transacción abierta: `recommend` no es `@Transactional` y cada colaborador abre la suya (design D7 punto 5). Evidencia: `ai/service/RecommendationService.java:91` a `:95`; ninguna prueba depende de la anotación (`RecommendationServiceTest.java` usa Mockito sin transacción).

## 6. API, roles y auditoría

- [x] 6.1 (A) Recursos con roles (design D10). Evidencia: `ai/rest/PricingResource.java:51` (`@PermitAll`) y `:75` (`@Authenticated`), `ai/rest/AdminPricingResource.java:32` (`ADMIN`), `ai/rest/BackofficePricingResource.java:24` (`BACKOFFICE`, `ADMIN`).
- [x] 6.2 (A) Consulta de estimaciones y recomendaciones y parámetros en solo lectura. Evidencia: `ai/service/PricingInferenceQueryService.java:37`, `ai/repository/AiInferenceRepository.java:20`.
- [x] 6.3 (A) DTOs y códigos de error. Evidencia: `ai/dto/PricingViews.java:25`, `ai/dto/PricingRequests.java:35`, `ai/exception/AiErrorCodes.java:16`.
- [x] 6.4 (A) Pruebas REST de roles y contratos. Evidencia: `backend/src/test/java/ai/motoria/ai/rest/PricingResourceTest.java`.

## 7. Frontend

- [x] 7.1 (A) Tipos y hooks. Evidencia: `frontend/packages/api/src/pricing.ts:340` (`useFairPrice`) y `:371` (`useRecommend`), exportado en `frontend/packages/api/src/index.ts`.
- [x] 7.2 (A) Textos en español e inglés con paridad y catálogos vigilados. Evidencia: `frontend/packages/i18n/src/locales/es.ts:2594` y `en.ts:2590` (`pricing`), errores nuevos, `nav.compare`, `nav.assistant` y `backoffice.nav`; `frontend/packages/ui/src/i18nCoverage.ts:98`; plurales `considered_one`/`_other` (`es.ts:2698`, `en.ts:2694`) y `featuresValue_one`/`_other` (`es.ts:2677`, `en.ts:2673`).
- [x] 7.3 (A) Portal: precio justo, alternativas, botón y bandeja de comparar, comparador y asistente. Evidencia: `frontend/apps/portal-cliente/src/pages/ListingDetailPage.tsx:116`, `:120` y `:270`, `frontend/apps/portal-cliente/src/pages/search/SearchPage.tsx:111`, `frontend/apps/portal-cliente/src/App.tsx:61` y `:63`, `frontend/apps/portal-cliente/src/pages/pricing/` (`FairPricePanel.tsx`, `ComparablesPanel.tsx`, `CompareToggle.tsx`, `compareList.ts`, `ComparePage.tsx`, `AssistantPage.tsx`, `pricing.css`).
- [x] 7.4 (A) Backoffice: precios de referencia y consumo y mantenimiento (`ADMIN`), estimaciones, recomendaciones y parámetros (`BACKOFFICE`, `ADMIN`). Evidencia: `frontend/apps/backoffice/src/App.tsx:121` a `:123`, `frontend/apps/backoffice/src/pages/ReferencePricesPage.tsx`, `RunningCostsPage.tsx`, `PricingInferencesPage.tsx` (parámetros con `common.yes`/`common.no` y `format.number`, `:204` y `:220`).

## 8. Pendiente

- [ ] 8.1 (A) Calibrar los coeficientes con datos reales cuando haya volumen (depende de 0.3 y 0.4).
- [ ] 8.2 (A) Implementar `ExternalPriceSourcePort` con la fuente aprobada (depende de 0.2).
- [ ] 8.3 (A) Costo de seguro y cuota de crédito en el comparativo (F4 y F6).
