# «Informe Motoria» del vehículo, kilometraje saludable y comparación de precios

## Why

Quien compra un usado en Costa Rica no tiene dónde ver, junto, lo que se sabe de un vehículo: lo registral, si es importado y qué dice su VIN, qué pasó con él en anuncios anteriores y si su kilometraje y su precio son razonables. Motoria ya tiene casi todas las piezas (consulta registral por Credid o PDF, «Verificar otro carro», inspecciones con hallazgos, tarjeta de revisión técnica, precio justo, Mi garaje, tipo de cambio, sello), pero repartidas.

Este cambio las **compone** en un informe por vehículo y agrega dos fuentes gratuitas de la NHTSA de Estados Unidos (decodificación del VIN y retiros de fábrica). No inventa fuentes: lo que no existe se dice.

**Regla dura de producto:** el informe jamás afirma «sin accidentes» ni «libre de choques». Cada sección lleva su FUENTE, la FECHA de la consulta y un estado explícito: `DISPONIBLE`, `SIN_DATOS` («Sin datos disponibles de esta fuente») o `NO_CONSULTADO`, y explica qué no cubre.

## What Changes

- **Módulo `vehiclereport`** (backend) que lee de los demás módulos solo por puertos de `common/port`:
  1. **Registro**: lo que ya trae la consulta (atributos públicos, gravámenes, bloqueo de traspaso, fecha). Traspasos, fecha de inscripción, anotación por colisión y anotaciones salen de nombres de campo **configurables y vacíos por defecto** (`motoria.vehicle.registry.credid.*-field`): hasta confirmarlos con Credid se muestran «Sin datos». El texto de las anotaciones se muestra tal cual; solo se marca «menciona una colisión» por palabras clave configurables (vacías por defecto).
  2. **VIN**: validación (17 caracteres y dígito verificador), decodificación con vPIC y retiros por marca, modelo y año con `api.nhtsa.gov`, con caché en base de datos, tope diario, URL por configuración e interruptor. Un VIN de otro mercado queda «Sin datos».
  3. **Historial en Estados Unidos** (salvage/título): puerto `UsHistoryProvider` sin implementación; «No consultado».
  4. **Multas y partes (COSEVI) y RTV (DEKRA)**: «No consultado»; se muestra lo que Motoria sí tiene (marchamo y RTV declarados, tarjeta TIVE confirmada).
  5. **Historial en Motoria**: anuncios del mismo vehículo, precios, inspecciones, sello y kilometrajes, con detección de **inconsistencia de kilometraje**.
  6. **Precio justo y costo de tenerlo**, solo con lo que tiene fuente.
- **Kilometraje saludable**: ubica el kilometraje del vehículo frente al rango esperado para su edad (p10–p90 y mediana) calculado con los anuncios publicados y vendidos de Motoria, del grupo más específico al más general; si no alcanza la muestra, promedio anual configurable. Dice con qué se comparó y con cuántos.
- **Comparación de precios**: barra de posición (del precio justo existente) y dispersión precio/año y precio/kilometraje con puntos anónimos (`GET /pricing/listings/{id}/market-points`).
- **Página SEO de modelo**: precio promedio, rango y kilometraje promedio con el número de anuncios usados.
- **REST**: `GET /vehicle-reports/listings/{id}` (público, solo anuncios publicados), `/listings/{id}/healthy-mileage` (público), `/verification-orders/{id}` y `/garage-cars/{id}` (del usuario), `/backoffice/vehicle-reports/vehicles/{id}` (BACKOFFICE/ADMIN, auditado).
- **Portal**: página «Informe Motoria» imprimible, enlazada desde el anuncio, el informe de una verificación y Mi garaje; gráficas SVG propias; chip de kilometraje y comparación de precios en la página del anuncio.
- **Migración V115**, semilla del demo y capturas.

## Fuentes que NO existen (y qué se necesitaría)

| Dato | Estado | Para activarlo |
|---|---|---|
| Multas, partes de tránsito y colisiones de COSEVI/MOPT | No hay servicio consultable | Convenio o API oficial; hoy no se hace scraping ni se enlaza (no hay URL oficial en el repositorio) |
| RTV vigente en DEKRA | No hay API | Convenio con DEKRA; hoy solo la tarjeta que sube el vendedor |
| Número de traspasos / dueños anteriores | Sin confirmar que Credid lo entregue | Confirmar el nombre del campo y configurar `MOTORIA_CREDID_TRANSFER_COUNT_FIELD` |
| Fecha de inscripción | Ídem | `MOTORIA_CREDID_REGISTRATION_DATE_FIELD` |
| Anotación por colisión | Ídem | `MOTORIA_CREDID_COLLISION_ANNOTATION_FIELD` y, si se quiere marcar, `MOTORIA_REPORT_COLLISION_KEYWORDS` |
| Anotaciones (texto) | Ídem | `MOTORIA_CREDID_ANNOTATIONS_FIELD` |
| Salvage / título en EE. UU. | No hay API gratuita | Contratar un proveedor (NMVTIS u otro) e implementar `UsHistoryProvider` |
| Monto del marchamo, precio del combustible, seguro, tarifa de RTV | Sin fuente | No se muestran |

## Impact

- Código nuevo: `backend/.../vehiclereport`, puertos `Vehicle*Port` en `common/port` con adaptadores en `vehicle`, `listing`, `inspection` y `ai`; `MarketPointsService` en `ai`; tres cifras en `SeoPageService.model`.
- Código tocado: `CredidVehicleRegistryAdapter`, `VehicleRegistryRecord` y `VehicleRegistryLookupApplier` (datos opcionales), `FairPricePanel`, `ListingDetailPage`, `MyReportPage`, `MyGaragePage`.
- Sin cambios en pagos ni en el control de acceso existente: lo que hoy es privado o de pago sigue siéndolo.
