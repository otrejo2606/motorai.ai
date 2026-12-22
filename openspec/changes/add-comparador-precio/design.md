# Design: add-comparador-precio

Rutas relativas a `backend/src/main/java/ai/motoria/` salvo que se indique otra cosa.

## D1. Decisiones del dueño (2026-12-05)

1. **Fuente del precio justo:** anuncios propios publicados y vendidos (precio de cierre si es confiable; si no, el último precio publicado, y se dice) más precios de referencia que carga un `ADMIN` (marca, modelo, año, versión o rango de kilometraje, fuente declarada, fecha y vigencia), combinados con un peso configurable que baja cuando hay más comparables propios. Se audita quién cargó qué. Puerto para una fuente externa futura (puerta 3.1) sin implementar. Modelo simple y trazable (mediana y percentiles ajustados por kilometraje, año, equipamiento y daños con coeficientes configurables); siempre con confianza; bajo el mínimo, "estimación con baja confianza" o sin rango; nunca una cifra sin confianza; `BELOW`, `WITHIN`, `ABOVE` y factores principales.
2. **Asistente híbrido:** las reglas deciden recomendaciones, orden y razones (códigos estructurados); el LLM, por el `LlmPort` existente, solo redacta la explicación, no puede cambiar el orden ni agregar hechos; su salida se valida (solo anuncios y datos entregados) y si falla se descarta. `stub` por defecto; textos fijos de respaldo en español e inglés. Patrocinados rotulados y nunca elevados; como el concepto no existe, una regla y una prueba fijan que el orden no depende de él. Cada recomendación y estimación se registra en `ai_inference` (entradas por referencia, versión de reglas o modelo, salida, explicación entregada y confianza) y el analista la consulta en el backoffice.
3. **Comparativo:** de 2 a 4 anuncios con ficha, equipamiento, nivel de certificación y daños, precio frente al rango justo y diferencias resaltadas; seguro y crédito "No disponible todavía"; consumo y mantenimiento solo si el vendedor los declaró o los cargó un `ADMIN`, si no "Sin dato"; lista armada desde la búsqueda y el detalle (almacenamiento del navegador).
4. **Comparables en el detalle:** hasta N alternativas publicadas del mismo segmento y rango de precio, año y kilometraje, con el criterio visible y configurable.

Hoy el anuncio no tiene campos de consumo ni de costo de mantenimiento declarados por el vendedor (la ficha de V11 no los trae); por eso el comparativo solo muestra los cargados por el `ADMIN` (D8).

## D2. Límites entre módulos

El módulo `ai` no lee tablas de otros esquemas. Dos puertos nuevos en `common.port`:

- `ListingMarketPort` (`listing/service/ListingMarketPortAdapter.java`): un anuncio por id (solo `PUBLISHED` o `SOLD`), varios publicados por id y una búsqueda de mercado (`MarketQuery`) que devuelve `MarketListing` (copia inmutable con ficha, equipamiento, certificación vigente, id de la inspección y foto de portada). El SQL nativo (`listing/repository/ListingMarketSql.java`) son fragmentos fijos con parámetros con nombre y el literal de estado (`'PUBLISHED'` o `'SOLD'`) que piden los índices parciales; nunca concatena valores. Se usa la misma vía `ListingRepository.nativeQuery` de la búsqueda dinámica.
- `InspectionDamagePort` (`inspection/service/InspectionDamagePortAdapter.java`): resumen de daños por severidad (`DamageSummary`) de las inspecciones dadas, contando solo hallazgos que cuentan (no descartados). Solo se piden inspecciones detrás de una certificación vigente, así que "sin inspección" significa "daños desconocidos", no "sin daños".

`sponsored` existe en `MarketListing` y siempre vale `false`: no hay anuncios pagados (módulo `promotion` vacío). Es solo una etiqueta para el comprador; ninguna regla la lee (D7).

## D3. Precios de referencia y fuente externa

`ai.reference_price` (`ai/domain/ReferencePrice.java`). Un valor nunca se edita: se retira (`active = false`, `deactivated_at`, `deactivated_by`) y se carga otro, así las columnas de auditoría guardan quién cargó y quién retiró. Vigente = activo y `valid_from <= hoy <= valid_until`. El rango de kilometraje es opcional (los dos o ninguno). Cargar o retirar vacía la caché `fair-price` (D9).

`ai/integration/ExternalPriceSourcePort.java` define la fuente externa futura (puerta 3.1); `NoExternalPriceSource` devuelve una lista vacía y se registra su nombre (`none`) en las entradas de cada estimación.

## D4. Modelo de precio justo `fair-price-v1`

Clase pura `ai/service/FairPriceModel.java` con `PricingParameters` (valores por defecto en código, configurables en `motoria.pricing.*`).

Comparables propios: mismo país, moneda, marca y modelo (sin distinguir mayúsculas), años dentro de `year-window`, publicados en los últimos `lookback-days`, estado `PUBLISHED` y, si `include-sold`, `SOLD`; hasta `max-comparables` de cada estado; nunca el propio anuncio. Para cada comparable C frente al anuncio S:

- `fKm = clamp(1 + rKm * (kmC - kmS) / 10000)`; `fYear = clamp(1 + rYear * (yearS - yearC))`; `fEquip = clamp(1 + rEquip * (equipS - equipC))`, con `clamp` en `[factor-floor, factor-ceiling]`; sin dato el factor vale 1.
- Daños: `d(X) = min(cap, minor*wMinor + moderate*wModerate + severe*wSevere + structural*wStructural)`, y 0 si los daños son desconocidos. `fDamage = (1 - d(S)) / (1 - d(C))`.
- Precio ajustado `aC = precioC * fKm * fYear * fEquip * fDamage`.

Sobre los `n` precios ajustados: mediana `M` y percentiles 25 y 75 (interpolación lineal). Precios de referencia vigentes (`m`, mismo país, marca, modelo, moneda y años en la ventana) ajustados por año, por el punto medio de su rango de kilometraje y por los daños del anuncio; su mediana `R`.

- Peso de la referencia: `w = 0` si `m = 0`; `w = 1` si `n = 0`; si no `w = min(max-weight, k / (k + n))` con `k = reference.decay`.
- Centro `c = w * R + (1 - w) * M`.
- Rango: si `n >= min-for-percentiles`, `[c * P25 / M, c * P75 / M]`; si no, `c * (1 +- default-spread)`; nunca más angosto que `c * (1 +- min-spread)`.
- Posición: `BELOW` si el precio es menor que el límite inferior, `ABOVE` si es mayor que el superior, `WITHIN` en otro caso; desviación `(precio - c) / c`.

Factores (`PriceFactor`): los que mueven el precio (`MILEAGE`, `YEAR`, `EQUIPMENT` frente a la mediana del mercado, `DAMAGE`) ordenados por su efecto absoluto, y los descriptivos (`DAMAGE_UNKNOWN`, `OWN_COMPARABLES`, `SOLD_LAST_PRICE`, `REFERENCE_PRICES` con su peso, `MARKET_SUPPLY`). La demanda no se modela: Motoria no registra visitas ni contactos por anuncio; `MARKET_SUPPLY` informa la oferta publicada.

## D5. Confianza y estados

- Confianza propia: `min(1, n / target-comparables) * dispersión`, con `dispersión = clamp(1 - (P75 - P25) / M, 0.3, 1)` cuando hay percentiles, 0.6 si no.
- Confianza de la referencia: `reference.trust * min(1, m / reference.target)`.
- Confianza total `= (1 - w) * propia + w * referencia`, en `[0, 1]`; nivel `HIGH` desde `confidence.high`, `MEDIUM` desde `confidence.medium`, si no `LOW`.
- Estados: `NO_DATA` (sin marca o modelo, o sin ningún dato), `INSUFFICIENT_DATA` (`n < min-comparables` y sin referencias: no hay rango), `LOW_CONFIDENCE` (`n < min-comparables` con referencias: hay rango y el nivel es siempre `LOW`), `ESTIMATED`.
- `REFERENCE_BASED` (dic. 2026): `n < min-comparables` pero hay al menos `motoria.pricing.reference.medium-min` (8)
  precios de referencia del mismo modelo y año (± `medium-year-window`, 0) con coeficiente de variación (desviación
  estándar / media, tras el ajuste por km) de a lo sumo `max-variation` (0,25): la confianza llega como máximo a
  `MEDIUM`, nunca `HIGH` sin comparables propios suficientes. La respuesta trae `referenceSources` y el texto explica de
  dónde sale la estimación (anuncios de Motoria y precios de referencia de crautos u otra fuente importada).
- Toda respuesta trae `confidence` y `confidenceLevel`, también las que no tienen rango; el portal siempre los muestra junto al rango.

## D6. Comparables del detalle `comparables-v1`

`ai/service/ComparableRules.java`. Criterio: misma categoría y carrocería, moneda del anuncio, precio `+- alternatives.price-band`, años `+- alternatives.year-window` y kilometraje `+- alternatives.mileage-band`; solo `PUBLISHED`; se leen hasta `alternatives.pool` y se ordenan por distancia (diferencia de precio, año y kilometraje, cada una dividida por su banda, más 0.25 si es otra marca o modelo); desempate por precio e id; se muestran `alternatives.limit`. El criterio viaja en la respuesta y el portal lo muestra. No se registra en `ai_inference` porque no es una estimación ni una recomendación.

## D7. Asistente híbrido `recommendation-rules-v1`

`ai/service/RecommendationRules.java`, `RecommendationService.java`, `RecommendationExplanationValidator.java`, `RecommendationTemplates.java`.

1. **Candidatos:** anuncios publicados en el presupuesto (máximo y mínimo), moneda, carrocería, combustible y transmisión elegidos, año mínimo y kilometraje máximo; hasta `candidate-pool` (20). A cada uno se le calcula su precio justo (D4, por la caché).
2. **Puntaje:** suma de contribuciones con signo por razón (`RecommendationReason`): precio bajo, dentro o sobre el rango (a la mitad si la confianza es `LOW`), certificado (según el nivel) o sin inspección, datos registrales verificados, sin daños o con daños moderados o mayores, modelo reciente o antiguo, kilometraje por año bajo o alto, margen en el presupuesto, adecuación al uso (por carrocería, asientos, tracción y uso declarado), equipamiento buscado presente o ausente y combustible eficiente. Una prioridad del comprador multiplica sus razones por `priority-boost`. Orden: puntaje, luego precio, luego id. Se devuelven `limit` (5). Ninguna regla lee `sponsored`.
3. **Redacción:** si `motoria.ai.provider` es `stub` o `motoria.recommendation.llm-enabled=false`, textos fijos. Si no, `LlmPort.complete` con `AiPrompts.RECOMMENDATION_SYSTEM` (versión `recommendation-explanation-v1`) y un JSON de entrada con el idioma, los criterios y, por anuncio, una referencia opaca `L1..Ln` (nunca el id), el puesto, marca, modelo, año, kilometraje, precio y los códigos a favor y en contra. Contrato de salida: `{"summary": "...", "items": [{"ref": "L1", "text": "..."}, ...]}`.
4. **Validación** (`RecommendationExplanationValidator`): JSON objeto con `summary` texto e `items` arreglo del mismo largo; cada ítem con su `ref` en el mismo orden (si no, `ORDER_CHANGED`); textos no vacíos de hasta 500 caracteres; sin palabras de patrocinio, publicidad, enlaces ni correos (`FORBIDDEN_WORD`); sin referencias a otros ítems (`UNKNOWN_REF`) ni marca o modelo de otro anuncio (`OTHER_LISTING`); todo número (sin separadores de miles) debe ser uno entregado: puesto, año, kilometraje, precio, presupuesto o cantidad (`NEW_NUMBER`). Cualquier falla, o una excepción del proveedor, descarta el texto del modelo y se usan los textos fijos; el código de la falla queda en la salida registrada (`modelFailure`).
5. **Sin transacción alrededor del modelo (regla):** `RecommendationService.recommend` no es `@Transactional`. Nunca se llama al modelo de lenguaje con una transacción abierta: su tiempo de espera (90 s) supera el de la transacción (60 s) y una `NotFoundException` capturada de un colaborador marcaría la transacción solo para deshacer. Cada colaborador abre la suya (`ListingMarketPortAdapter.search`, `InspectionDamagePortAdapter.summarize`, `FairPriceService.estimate`) y el registro usa `AiInferenceRecorder` (`REQUIRES_NEW`).
6. **Patrocinados:** se rotulan "Patrocinado" en el portal; el resumen fijo lo dice ("ningún anuncio sube por ser patrocinado"); el validador rechaza textos que hablen de patrocinio. La prueba `RecommendationRulesTest.orderShouldNotDependOnTheSponsoredFlag` fija que el orden no cambia al marcar anuncios como patrocinados.

## D8. Comparativo lado a lado

`ai/service/ComparisonService.java`. De 2 a 4 ids distintos (si no, `COMPARE_SIZE_INVALID`), todos publicados (si no, `PRICING_LISTING_NOT_FOUND`). Por columna: tarjeta, ficha (tracción, puertas, asientos, cilindrada, origen, estado, impuesto, RTV, negociable), equipamiento, daños de la inspección vigente (o nulo: "Sin inspección vigente"), precio justo (D4), consumo y mantenimiento de `ai.running_cost` si una fila activa cubre marca, modelo y año (si no, "Sin dato"), y `insuranceStatus` y `creditStatus` = `NOT_AVAILABLE_YET`. El portal resalta las filas cuyos valores difieren. La lista para comparar vive en `localStorage` (`motoria.compare`, hasta 4 ids) y la URL `/compare?ids=...` permite compartirla.

## D9. Trazabilidad y caché

- `PRICE_ESTIMATE`: proveedor `motoria`, modelo `fair-price-v1`, `prompt_version` = huella de los parámetros vigentes (`params-...`), `subject_ref` = anuncio; entradas por referencia (ids y estado de los comparables, refs de los precios de referencia, fuente externa, parámetros); salida = estimación completa; explicación = traza corta (estado, posición, nivel, conteos, factores).
- `BUYER_RECOMMENDATION`: proveedor `motoria` (o el del LLM si redactó), modelo `recommendation-rules-v1` (más el modelo del LLM), `prompt_version` `recommendation-explanation-v1`; entradas = criterios y candidatos con el id del registro de su precio justo; salida = orden, puntajes, razones, patrocinio, fuente de la explicación y falla del modelo; explicación = resumen y textos exactamente como se entregaron; confianza = promedio de las confianzas de los precios justos con rango; tokens y costo si se usó el LLM.
- Se registra con `AiInferenceRecorder` (`REQUIRES_NEW`), así el registro queda aunque la respuesta falle después.
- `FairPriceService.estimate` usa `@CacheResult(cacheName = "fair-price")` (Caffeine, 10 minutos por defecto): cada estimación calculada se registra una vez por anuncio y ventana, y todas las vistas de esa ventana muestran la misma estimación registrada (su `inferenceId` viaja en la respuesta).
- El backoffice lista por caso de uso y anuncio (`ix_ai_inference_use_case`, `ix_ai_inference_subject` de V5) y muestra el detalle completo.

## D10. API y roles

| Método y ruta | Rol |
|---|---|
| `GET /pricing/listings/{id}/fair-price` | `@PermitAll` (como el detalle del anuncio) |
| `GET /pricing/listings/{id}/comparables` | `@PermitAll` |
| `GET /pricing/compare?id=..&id=..` | `@PermitAll` |
| `POST /pricing/recommendations` | `@Authenticated` (puede usar el LLM y se registra) |
| `GET, POST /admin/pricing/reference-prices`, `POST .../{id}/deactivate` | `ADMIN` |
| `POST /admin/pricing/reference-prices/import` (carga masiva: hasta 1000 filas por llamada, todo o nada; `replaceSource` retira antes los precios vigentes de esa fuente, para refrescar la carga mensual) | `ADMIN` |
| `GET, POST /admin/pricing/running-costs`, `POST .../{id}/deactivate` | `ADMIN` |
| `GET /backoffice/pricing/inferences`, `/inferences/{id}`, `/parameters` | `BACKOFFICE`, `ADMIN` |

Errores nuevos en `ai/exception/AiErrorCodes.java` con texto en `es.ts` y `en.ts`. Los parámetros se exponen solo en lectura: se cambian en la configuración (puerta 0.3).

## D11. Esquema y migración V40

F3 abre el rango **V40 a V59** (F2 conserva V26 a V39 para sus correcciones; Flyway aplica en orden y master ya tenía V25). V40 usa el esquema `ai` de V5 y no crea uno nuevo: F3 es parte del módulo `ai` en el roadmap D6, el proyecto mantiene un esquema por módulo y las estimaciones y recomendaciones ya van a `ai.ai_inference` (su `use_case` es `varchar` sin CHECK, así que los dos casos nuevos no requieren cambio). No hay tabla propia de estimaciones ni de recomendaciones: duplicaría `ai_inference`.

- `ai.reference_price` y `ai.running_cost`: columnas de auditoría `NOT NULL`, CHECKs con sufijo `_ck` (año, precio, moneda, rango de kilometraje, vigencia, al menos un dato, desactivación coherente), sin FK entre esquemas, sin `UPDATE`.
- Índices de consultas reales: `ix_reference_price_lookup` y `ix_running_cost_lookup` (país, `lower(marca)`, `lower(modelo)`, año) parciales `WHERE active`, que la consulta implica con el literal `active = true`; `ix_*_country` para los listados del backoffice; `ix_listing_sold_brand_model` en `listing.listing (lower(brand), lower(model), model_year) WHERE status = 'SOLD'` para los vendidos (los publicados usan `ix_listing_published_brand_model` de V13).

## D12. Riesgos

- **Pocos datos al inicio:** con pocos anuncios casi todo será `INSUFFICIENT_DATA` o `LOW_CONFIDENCE` hasta la carga inicial de precios de referencia (puerta 0.4) o la fuente externa (puerta 0.2).
- **Precio publicado de vendidos:** sobreestima el valor de mercado si los vendedores negocian rebajas; se informa con `SOLD_LAST_PRICE` y se puede apagar con `include-sold=false`.
- **Coeficientes por defecto:** son razonables pero no calibrados (puerta 0.3); cambian sin desplegar código.
- **Costo y abuso del asistente:** requiere sesión, `candidate-pool` acotado, estimaciones en caché y el LLM solo si está configurado.
- **Validación estricta:** puede descartar textos correctos (por ejemplo un número redondeado); entonces se usan los textos fijos, que siempre son correctos.
- **Escala:** cada vista del detalle hace una consulta de comparables acotada por índices; la caché evita repetir la estimación.
