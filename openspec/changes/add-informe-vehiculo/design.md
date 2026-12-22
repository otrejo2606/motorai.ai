# Design

## D1. Componer, no duplicar
`vehiclereport` no guarda nada de otros módulos. Lee por puertos nuevos de `common/port`: `VehicleRegistryReportPort` (vehicle), `VehicleListingHistoryPort` (listing), `VehicleInspectionHistoryPort` (inspection) y `VehiclePricingPort` (ai), más los existentes de verificación, garaje y sello. Lo único propio es la caché del VIN (`vehiclereport.vin_lookup`).

## D2. Estado, fuente y fecha por sección
Cada sección devuelve `Meta(status, source, checkedAt, reason)`. `status` es `DISPONIBLE`, `SIN_DATOS` (se consultó o se pudo consultar y no hay dato) o `NO_CONSULTADO` (no hay fuente, está apagada o el lector no tiene derecho). `reason` es un código que el portal traduce. El servidor nunca manda frases; ninguna frase del portal afirma ausencia de accidentes (hay pruebas en backend y vitest que lo vigilan).

## D3. Datos opcionales del Registro
Motoria **no ha confirmado** que Credid entregue traspasos, fecha de inscripción, anotación por colisión ni anotaciones, ni con qué nombres. Igual que el valor fiscal, cada uno se lee de una ruta con puntos dentro de `Dato` configurada en `motoria.vehicle.registry.credid.{transfer-count,registration-date,collision-annotation,annotations}-field`, **vacías por defecto**. `RegistryExtrasReader` guarda el valor como texto, sin interpretar; se persiste en `vehicle.registry_extra` (fuente `CREDID` o `DEMO`). Sin fila: `SIN_DATOS`. La marca «menciona una colisión» solo aparece si `motoria.vehicle-report.registry.collision-keywords` tiene palabras (vacío por defecto).

**Pendiente con Credid:** nombres y tipos de esos cuatro campos, y si el contrato permite mostrarlos al comprador.

## D4. Acceso (sin IDOR)
- **Por anuncio**: solo `PUBLISHED` para el público; borrador, en revisión o vendido → 404 salvo vendedor o backoffice. El visitante recibe el último dígito de la placa (como hoy), el VIN enmascarado (3 caracteres), solo atributos públicos y **nunca** el texto de gravámenes o anotaciones (puede traer nombres). El vendedor solo ve datos registrales si la consulta es suya (`ownsRegistryData`).
- **Por verificación**: solo la orden entregada del solicitante (`findDelivered(orderId, usuario)`), si no 404. Igual que el informe entregado: atributos públicos, sin VIN completo.
- **Por Mi garaje**: solo carros del dueño. Anotar una placa no prueba titularidad: el Registro y el VIN solo se muestran si la consulta registral es suya o tiene una verificación entregada de esa placa; si no, `NO_CONSULTADO` y solo cuentan sus propios anuncios.
- **Backoffice**: `BACKOFFICE`/`ADMIN`, `@Audited`, VIN y placa completos.
- Lo ajeno responde 404 (`VEHICLE_REPORT_NOT_FOUND`), nunca 403. Respuestas `Cache-Control: no-store`. Cuota diaria `vehicle-reports` (120) por lector.

## D5. NHTSA
`GET {vpic-url}/{VIN}?format=json` y `GET {recalls-url}?make=&model=&modelYear=`. Respuestas reales (curl del 2026-12-22) recortadas en `backend/src/test/resources/nhtsa/`. Decisiones:
- La URL sale solo de configuración, se exige http(s) absoluta sin query, fragmento ni usuario; no se siguen redirecciones; cuerpo máximo 2 MB; tiempo límite 8 s. El VIN se valida (17 caracteres, alfabeto, dígito verificador) **antes** de cualquier llamada y los parámetros van codificados. El VIN no se escribe en logs.
- Un VIN con dígito verificador incorrecto (típico de otros mercados) no se consulta: `SIN_DATOS`, motivo `VIN_NOT_US_MARKET`.
- Los retiros son por marca/modelo/año, no por VIN: el portal dice que son del mercado de EE. UU., que pueden no aplicar en Costa Rica y que no indican si el vehículo fue reparado. Lista vacía = `SIN_DATOS` («no confirma que no tenga pendientes»). La API responde HTTP 400 con lista vacía para un modelo desconocido: se trata como vacío.
- `ReportReceivedDate` viene día/mes/año (la respuesta real trae «27/06/2019»).
- Caché `vehiclereport.vin_lookup`: `vin.cache-days` (30); un fallo se guarda `failure-retry` (1 h) y conserva la respuesta anterior; `vin.daily-budget` (2000) VIN nuevos por día.
- `motoria.vehicle-report.vin.provider`: `nhtsa` o `demo` (nunca sale a internet). En pruebas `nhtsa.enabled=false`.

## D6. Historial e inconsistencia de kilometraje
Entran los anuncios que alguna vez fueron públicos más el actual; el público solo ve inspecciones que terminaron en certificado. Puntos de kilometraje: declarado en cada anuncio (fecha de publicación), odómetro confirmado de inspecciones (IA o analista) y tarjeta TIVE confirmada. Un punto menor que el máximo anterior menos `mileage-tolerance-km` (1000) es una inconsistencia; se muestra con sus dos lecturas y un consejo, sin acusar. No existe tabla de historial de precios: solo `previous_price`/`price_dropped_at` del anuncio.

## D6b. Kilometraje declarado frente a la tarjeta de revisión técnica
Motoria pide al vendedor la tarjeta de revisión técnica (DEKRA, «TIVE»). Es un documento que sube el vendedor: no hay consulta en línea a DEKRA ni a COSEVI. Se reutiliza lo que ya guarda `inspection` (`tive_card`: `odometer_km`, `inspection_date` y, en el JSON confirmado, `previousOdometerKm`); sin tabla ni migración nueva. El lector de la tarjeta ya entrega kilómetros (convierte millas).
- **Qué cuenta**: solo la tarjeta CONFIRMADA por un analista es una lectura de la trayectoria (fuente `TECHNICAL_REVIEW`, rombo en la gráfica) y puede dejar el kilometraje «por verificar». Una tarjeta pendiente (leída por reglas, por IA o digitada) se muestra solo al vendedor y al backoffice, marcada «leída automáticamente, sin confirmar», y nunca cuenta como hecho.
- **Evaluación** (`ReviewMileageCheck`, pura): (a) declarado menor que la tarjeta más allá de `mileage-tolerance-km` → `DECLARED_BELOW_REVIEW`; (b) declarado igual o mayor dentro de lo que el vehículo pudo recorrer desde la fecha de la revisión hasta hoy → `CONSISTENT`; (c) por encima de tolerancia + `mileage-max-km-per-year` × años transcurridos → `UNUSUAL_INCREASE`, aviso suave «revise el dato» que no deja el kilometraje por verificar; (d) odómetro actual menor que el anterior en la misma tarjeta → `previousHigher`; (e) sin tarjeta → `NO_CARD`, `SIN_DATOS` con fuente `TARJETA_REVISION_TECNICA`.
- **SUPUESTO**: `motoria.vehicle-report.mileage-max-km-per-year=40000` es una referencia general por calibrar con datos reales; 0 lo apaga. El tiempo se cuenta hasta hoy (lo más favorable al vendedor), porque el anuncio no guarda cuándo se declaró el kilometraje.
- **Odómetro anterior**: la tarjeta no imprime su fecha, así que se muestra como dato y no se dibuja en la gráfica (no se inventa una fecha).
- **Dónde se ve**: `HealthyMileageView.review` y `verify` (`REVIEW_DECLARED_BELOW`, `REVIEW_ODOMETER_ORDER`, `HISTORY_INCONSISTENCY`). Con `verify` el chip del anuncio y el informe dicen «Kilometraje por verificar» en lugar de la clasificación; el backoffice ve la alerta en la revisión del anuncio; el vendedor ve el aviso en su informe y en los avisos de la tarjeta (`ODOMETER_DECLARED`), que le piden corregir o explicar.
- **Efecto**: la inconsistencia NO bloquea la publicación ni suspende el sello de confianza: el sello no tiene hoy una señal de odómetro de la tarjeta (`TiveSealSignals` solo lleva defectos MUY GRAVE) y no se inventa una; queda como alerta para el analista, que decide. Ver Pendientes.
- **Redacción**: siempre «dato por verificar»; nunca «odómetro alterado». Se corrigieron los avisos de `TivePolicy` que decían «posible alteración del odómetro».

## D7. Kilometraje saludable
Tasa km/año de cada anuncio publicado o vendido (`edad = año de publicación − año modelo + 0,5`), percentiles p10/p50/p90. Orden: (1) misma marca + modelo + año; (2) misma carrocería y año modelo ±1; (3) todo el segmento (auto, moto, comercial); (4) promedio configurable. Se usa el primer grupo con `min-sample` (30) anuncios, sin contar el anuncio propio. Los precios de referencia de `ai.reference_price` no tienen kilometraje, así que no entran. Solo datos propios de Motoria.

**SUPUESTO a calibrar** (no es estadística oficial y el portal lo dice como «estimación general»): 11 000 km/año autos y SUV, 13 000 pickups y comerciales (medianas de una muestra de mercado de unos 9 700 anuncios de Costa Rica de diciembre de 2026, usada solo como calibración interna), 6 000 motos (sin muestra: sigue siendo supuesto); rango 0,5× a 1,5×. «Sospechosamente bajo»: menos de 0,4× del límite inferior en vehículos de 3+ años; el texto es una advertencia para verificar. Vehículo del año en curso: nunca «bajo». Sin año o sin kilometraje: sin conclusión.

La gráfica es SVG propio (sin librerías): banda, línea típica, el vehículo, trayectoria del historial y bajas en rojo punteado; un solo eje, leyenda, texto alternativo con la conclusión y tabla de datos. Se dibuja en píxeles con el ancho medido (legible a 390 px).

## D8. Costos
Solo `RunningCost` (rendimiento y mantenimiento con su fuente) y el precio justo. `withoutSource` nombra lo que no se calcula: monto del marchamo, combustible, seguro, tarifa de RTV.

## D9. Comparación de precios
- **Barra**: usa el rango del `FairPriceModel` y la misma función `fairPricePosition` del buscador (rango en el tercio central). No hay cálculo nuevo. El desplegable «¿Qué significa esta barra?» dice cuántos comparables y que es referencia, no avalúo.
- **Dispersión**: `GET /pricing/listings/{id}/market-points` (público, solo anuncios publicados) devuelve `price` en colones, `modelYear`, `mileage` y `converted`; sin id, placa, vendedor ni provincia, ordenados por precio. Misma marca y modelo, año ± `market-points.year-window` (3), tope `max-points` (150), mínimo `min-sample` (5): por debajo no se dibuja y se dice cuántos había. Los anuncios en USD se convierten con `CurrencyConversionPort` y se informa cuántos y a qué tasa.

## D10. SEO
`SeoPageService.model` agrega precio promedio, rango y kilometraje promedio con el número de anuncios (solo colones para precios). **No existen páginas SEO por año**: no se crean aquí; queda pendiente.

## Pendientes
- Confirmar con Credid los cuatro campos (D3).
- Vista en backoffice (el endpoint existe; falta la pantalla).
- Usar el kilometraje que el dueño anota en Mi garaje como punto del historial.
- Páginas SEO por marca/modelo/año.
- Calibrar los promedios de D7 con datos reales.
- Decidir con negocio si una inconsistencia de kilometraje abierta (tarjeta confirmada frente al declarado) debe impedir el sello de confianza: hoy no hay señal para ello y queda como alerta al analista.
- Guardar la explicación del vendedor sobre una diferencia de kilometraje (hoy la da por los canales existentes con el analista) y la fecha en que declaró el kilometraje.
- Calibrar `mileage-max-km-per-year` con datos reales.
