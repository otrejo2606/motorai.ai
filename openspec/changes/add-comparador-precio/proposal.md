# Comparador, precio justo y asistente de compra (F3)

Implementa la fase **F3** del roadmap (design D6 de `define-plataforma-motoria`, módulo `ai`): comparables, precio justo explicado, comparativo lado a lado y asistente de compra con trazabilidad en `ai_inference`. Parte de `origin/master` `fea8805` (rama `feat/comparador-precio`), que ya entrega F1, la búsqueda dinámica, las citas con compraventa, los notarios aliados y F2 (inspección IA, certificación y aliados, migraciones V20 a V25). Aplica las decisiones del dueño del 2026-12-05 (design D1).

## Why

Con F1 y F2 el comprador sabe que los datos vienen del registro y en qué estado está el carro, pero no si el precio es razonable ni cuál de varios anuncios le conviene. Crautos no lo ofrece y Kavak lo resuelve con su propio inventario. F3 agrega ese juicio con reglas trazables: un rango de precio justo con su confianza y sus factores, alternativas parecidas con el criterio a la vista, una tabla para comparar de 2 a 4 anuncios y un asistente que recomienda según presupuesto, uso y prioridades. La IA solo redacta la explicación; las reglas deciden, y cada estimación y recomendación queda registrada para auditoría.

## What Changes

- **Precio justo (`ai`, caso `PRICE_ESTIMATE`):** modelo simple y trazable `fair-price-v1` sobre los anuncios propios publicados y vendidos (de los vendidos se usa el último precio publicado porque Motoria todavía no conoce el precio de cierre, y se dice), ajustados por kilometraje, año, equipamiento declarado y daños de la inspección vigente con coeficientes configurables; mediana y percentiles 25 y 75; combinado con **precios de referencia** que carga un `ADMIN` con un peso que baja cuando hay más comparables propios. Siempre con confianza (`HIGH`, `MEDIUM`, `LOW`); bajo el mínimo de comparables muestra "estimación con baja confianza" (si hay precios de referencia) o ningún rango. Posición `BELOW`, `WITHIN`, `ABOVE` y factores principales.
- **Precios de referencia:** tabla `ai.reference_price` (marca, modelo, año, versión o rango de kilometraje, fuente declarada, fecha y vigencia) con auditoría de quién cargó y quién retiró cada valor. Puerto `ExternalPriceSourcePort` para una fuente externa futura (puerta 3.1 de la base), **sin implementar**: el adaptador vacío no aporta precios.
- **Comparables en el detalle:** hasta N alternativas publicadas del mismo segmento (categoría y carrocería) y rango de precio, año y kilometraje, con el criterio visible; configurables.
- **Comparativo lado a lado:** de 2 a 4 anuncios con ficha técnica, equipamiento, certificación, daños de la inspección, precio frente al rango justo y diferencias resaltadas; seguro (F4) y crédito (F6) como "No disponible todavía"; consumo y mantenimiento solo si un `ADMIN` los cargó (`ai.running_cost`), si no "Sin dato". La lista para comparar vive en el navegador y se arma desde la búsqueda y el detalle.
- **Asistente híbrido (caso `BUYER_RECOMMENDATION`):** las reglas `recommendation-rules-v1` eligen, ordenan y dan las razones como códigos; el modelo de lenguaje, por el `LlmPort` existente, solo redacta la explicación y su salida se valida (orden, referencias, números, otros anuncios, palabras de patrocinio); si falla se usan textos fijos en español e inglés. Con el `stub` (por defecto) no se llama al modelo. Los patrocinados se rotulan y nunca suben: hoy no existe el concepto (el módulo `promotion` está vacío), así que la regla y una prueba fijan que el orden no depende de esa marca.
- **Trazabilidad:** cada estimación y cada recomendación se registran en `ai.ai_inference` con entradas por referencia, versión de reglas o modelo, salida, explicación entregada y confianza; el analista las consulta en el backoffice.
- **Frontend:** portal (bloque de precio justo en el detalle, alternativas, botón y bandeja de comparar, página del comparador y asistente) y backoffice (precios de referencia y consumo y mantenimiento para `ADMIN`, consulta de estimaciones y recomendaciones y parámetros vigentes para `BACKOFFICE` y `ADMIN`), en español e inglés.

### Requirements de la base cubiertos por F3

| Capacidad | Implementa en F3 | Difiere |
|---|---|---|
| `comparador-ia` Rango comparable | Alternativas del mismo segmento y rango de precio, año y kilometraje, con criterio visible y parámetros configurables | Segmento por "estilo" (no hay catálogo de estilos; F8 con decodificador VIN) |
| `comparador-ia` Precio justo explicado | Modelo trazable con factores de kilometraje, año, equipamiento y daños; posición y confianza; baja confianza o sin rango bajo el mínimo | Demanda (no hay datos de visitas ni contactos por anuncio; solo se informa la oferta publicada como factor descriptivo) y fuente externa de mercado (puerta 3.1) |
| `comparador-ia` Comparativo lado a lado | Ficha, certificación, daños, consumo y mantenimiento cargados por el `ADMIN` | Costo de seguro (F4) y cuota de crédito (F6): se muestran como "No disponible todavía" |
| `comparador-ia` Recomendación al comprador | Asistente con presupuesto, uso y preferencias; razones a favor y en contra; patrocinados rotulados y nunca favorecidos | Anuncios pagados reales (módulo `promotion`, sin fase en el roadmap) |
| `comparador-ia` Trazabilidad | `ai_inference` con entradas, versión, salida y explicación; consulta en el backoffice | — |

## Impact

- Specs: delta en `comparador-ia` de este change.
- Código: módulos `ai` (servicios, reglas, recursos REST, entidades), `listing` (adaptador de mercado y SQL nativo de fragmentos fijos), `inspection` (resumen de daños) y `common` (puertos `ListingMarketPort` e `InspectionDamagePort`); frontend `portal-cliente`, `backoffice`, paquetes `api`, `ui` e `i18n`.
- Base de datos: rango reservado **V40 a V59** para F3; usa **V40** (tablas `ai.reference_price` y `ai.running_cost` en el esquema `ai` de V5, índice parcial de anuncios vendidos). `MigrationVersionsTest` acepta el rango nuevo.
- API nueva: `GET /pricing/listings/{id}/fair-price`, `GET /pricing/listings/{id}/comparables`, `GET /pricing/compare?id=...` (públicos), `POST /pricing/recommendations` (usuario autenticado), `/admin/pricing/*` (`ADMIN`) y `/backoffice/pricing/*` (`BACKOFFICE` y `ADMIN`). Ningún contrato existente cambia.
- Puertas del dueño (tasks sección 0): proveedor y clave del LLM, fuente externa 3.1, coeficientes y mínimos, carga inicial de precios de referencia, datos de consumo y mantenimiento, rutas y roles en APISIX y revisión legal del rotulado de patrocinados.
- Archivo: este change se archiva solo después de la tarea 0.7 (archivar) de `define-plataforma-motoria`, porque su delta modifica la spec base.
