# Design: inspección IA, certificación y red de aliados (F2)

**Base (2026-12-04):** rama `feat/inspeccion-certificacion` sobre `origin/master` `b1d915e` (F1, captura guiada de fotos, características del vehículo, notarios, búsqueda dinámica y citas con compraventa ya integrados). Lo que cambió respecto del primer borrador sobre F1 está en D13.

## D1. Flujo

1. El vendedor tiene un anuncio activo (`DRAFT`, `PENDING_REVIEW` o `PUBLISHED`) de un vehículo `REGISTRY_VERIFIED`. En "Certificar" ve las opciones con su tarifa (`GET /inspections/options`) y elige el modo:
   - **`REMOTE`** (fotos del vendedor): exige las tomas obligatorias del protocolo, entre ellas el tablero con el odómetro y el VIN. La inspección copia las fotos del anuncio y pasa a `ANALYZING`.
   - **`PARTNER`** (sesión en un aliado): la inspección queda en `AWAITING_APPOINTMENT`; el vendedor elige un aliado activo y un horario libre y la reserva la pasa a `SCHEDULED` (`inspection.scheduled`).
2. En el aliado, el operador (rol `PARTNER`, operador activo del aliado) registra la llegada (`CAPTURING`), toma cada foto del protocolo con la cámara del dispositivo; cada foto se firma con su identidad (sujeto de Keycloak) y la ubicación del dispositivo. Si el aliado ofrece revisión mecánica, llena la lista configurable y los códigos OBD. Al cerrar la captura la inspección pasa a `ANALYZING`.
3. Al pasar a `ANALYZING` se publica `inspection.photos.submitted`. El consumidor, fuera de la transacción de la petición:
   1. Integridad: huella perceptual de cada foto contra las de otros vehículos (D5); una coincidencia rechaza la foto con `PHOTO_REUSED`.
   2. Peritaje IA (D4) con las fotos aceptadas.
   3. Reglas (D6): odómetro, consistencia con la ficha, captura en el aliado, lista mecánica, nivel propuesto, nivel máximo y motivos de revisión.
4. Si hay motivos, la inspección pasa a `IN_REVIEW` (`inspection.review.required`). Mientras `motoria.inspection.manual-review-default=true` (hasta medir con el conjunto dorado, puerta 0.2) todas van al analista. Sin motivos y con la revisión por defecto apagada, se cierra sola con el nivel propuesto.
5. El analista corrige lecturas, confirma o descarta daños y alertas (cada cambio recalcula el nivel máximo) y aprueba con un nivel menor o igual al máximo, o rechaza con motivo. La inspección pasa a `COMPLETED` o `REJECTED` y se publica `inspection.completed`.
6. `certification` consume `inspection.completed`: si hay nivel, emite el certificado con su vigencia, reemplaza el anterior del anuncio y publica `listing.certification.completed`; `listing` copia nivel, rango y vigencia al anuncio.

Significado de los eventos (como D1 paso 5 de F1):

| Evento | Se publica | Lo consume |
|---|---|---|
| `inspection.scheduled` | al reservar el cupo en el aliado | `notification` (confirmación a vendedor y aliado) |
| `inspection.photos.submitted` | cuando el juego de fotos está completo (`REMOTE` al crear, `PARTNER` al cerrar la captura, o al pedir un reanálisis) | `inspection` (análisis) |
| `inspection.ai.completed` | cuando el resultado de la IA y de las reglas quedó guardado, haya o no revisión | sin consumidor en F2 (auditoría y métricas futuras) |
| `inspection.review.required` | cuando la inspección pasa a `IN_REVIEW`, con los motivos | `notification` (bandeja del backoffice) |
| `inspection.completed` | solo cuando la inspección se cierra con decisión (`COMPLETED` con nivel o `REJECTED`) | `certification`, `notification` |
| `listing.certification.completed` | al emitir, revocar o vencer un certificado | `listing`, `notification` |
| `partner.quality.alert` | cuando un aliado supera el umbral de fotos rechazadas | `notification` (aviso al administrador) |

## D2. Migraciones

- Numeración reservada para F2: **V20 a V39** (F1 reservó V1 a V19 en su D2 y usó V1 a V7). Un archivo por módulo: V20 `media` (huella), V21 `vehicle` (fuente de la diferencia), V22 `partner`, V23 `inspection` (con la semilla de la lista mecánica de CR), V24 `certification`, V25 `listing`.
- Sin claves foráneas entre esquemas; las referencias entre módulos son UUID validados por el servicio. Columnas de auditoría en toda tabla nueva. Las tablas existentes que se alteran (`media.media_object`, `vehicle.registry_discrepancy`, `listing.listing`) ya las tienen.
- Índices únicos parciales: una inspección activa por anuncio; una cita activa (`BOOKED`, `CHECKED_IN`) por inspección; un certificado `ACTIVE` por anuncio y uno por inspección.
- No se borran ni cambian datos existentes y **ninguna migración hace `UPDATE`**:
  - V20 agrega `perceptual_hash` y las bandas como columnas nulas sin `DEFAULT` (las fotos viejas se calculan al primer uso o con el trabajo por lotes, D5).
  - V21 agrega `source varchar(30) NOT NULL DEFAULT 'SELLER_DECLARED'`: un `DEFAULT` constante no reescribe la tabla desde PostgreSQL 11 y deja las filas existentes en `SELLER_DECLARED`. Enseguida quita el `DEFAULT` (toda fila nueva debe traer su fuente; `RegistryDiscrepancy.open` y `.observed` siempre la asignan) y agrega `registry_discrepancy_source_ck` con los valores de `DiscrepancySource` (`SELLER_DECLARED`, `PHOTO_OBSERVED`).
  - V25 agrega `certification_rank integer NOT NULL DEFAULT 0` (sin certificar), también constante y sin reescritura; las demás columnas de certificación son nulas.
- Master ya usa V1 a V14 (V13 búsqueda dinámica, V14 citas y compraventa); V15 a V19 quedan para otras ramas de la base (crédito). V20 a V25 no chocan con ninguna rama ni worktree (revisado el 2026-12-04) y son ASCII puro (`MigrationVersionsTest`).
- **V25 e índices de la búsqueda:** la relevancia ahora ordena primero por nivel vigente (D9), así que V25 reemplaza el índice parcial `ix_listing_published_relevance` de V13 por `(certification_rank DESC, trust_level DESC, published_at DESC NULLS LAST, id) WHERE status = 'PUBLISHED'`, igual al `ORDER BY` de `RELEVANCE` en `ListingSearchSql`. Agrega `ix_listing_published_certification (certification_rank, certified_until) WHERE status = 'PUBLISHED'` para el filtro y la faceta de certificación. El predicado del índice es solo `status = 'PUBLISHED'`: la consulta compara `certification_rank >= :minCertificationRank` con un parámetro, y con un plan genérico PostgreSQL no puede probar que eso implica un predicado extra sobre el rango (por ejemplo rango mayor que cero), así que un índice con ese predicado podría no usarse.
- **V22 y las citas de master:** las tablas de V22 viven en el esquema `partner` (`partner.appointment`) y sus restricciones e índices llevan el prefijo `partner_appointment_`; no tocan `appointment.*` de V14 (cita comprador-vendedor en un punto seguro).

## D3. Modelo de datos

- `partner.partner`: datos legales (`legal_name`, `legal_id`), `kind` (`CAR_WASH`, `WORKSHOP`, `PHOTO_CENTER`), país, provincia, dirección, `latitude` y `longitude`, `geofence_radius_m`, contacto, `services` (`PHOTO_SESSION`, `MECHANICAL_CHECK`), `daily_capacity`, `bays` (sesiones simultáneas), `slot_minutes`, `opening_time`, `closing_time`, `working_days`, `status` (`PENDING`, `ACTIVE`, `SUSPENDED`), `documents_verified`, `protocol_trained_at`, aprobación, motivo de suspensión, `quality_alert`, `applicant_id`.
- `partner.partner_operator`: aliado, usuario (sub de Keycloak), activo.
- `partner.appointment`: aliado, inspección, vendedor, vehículo, inicio y fin, servicio, `status` (`BOOKED`, `CHECKED_IN`, `COMPLETED`, `CANCELLED`, `NO_SHOW`), llegada, cierre, fotos totales y rechazadas, alerta de captura. Es la **cita de inspección en un aliado** y se mantiene separada del módulo `appointment` de master (cita comprador-vendedor en un punto seguro, add-citas-y-compraventa): entidad JPA `PartnerAppointment` (`partner/domain/Appointment.java`), puerto `PartnerAppointmentSnapshot`, tipo de frontend `PartnerAppointmentStatus`, hooks `useBookPartnerAppointment` y `useCancelPartnerAppointment`, textos `partnerAppointmentStatus.*` y códigos `PARTNER_APPOINTMENT_*`; ningún evento, código, rol ni clave de i18n se comparte con las citas de master.
- `inspection.inspection`: anuncio, vehículo, vendedor, país y placa (para el historial del odómetro), `mode`, `status` (`AWAITING_APPOINTMENT`, `SCHEDULED`, `CAPTURING`, `ANALYZING`, `IN_REVIEW`, `COMPLETED`, `REJECTED`, `CANCELLED`), kilometraje declarado, tarifa aceptada, aliado y cita, sello de aliado, inferencia (id, proveedor, modelo, versión del prompt, confianza), lecturas observadas (odómetro, VIN, placa, color, cada una con confianza y resultado `MATCH`, `MISMATCH`, `UNREADABLE`, `UNKNOWN`), `proposed_level`, `max_level`, `review_reasons`, `final_level`, analista, notas y motivo de rechazo.
- `inspection.inspection_photo`: toma, media, fuente (`SELLER_UPLOAD`, `PARTNER_CAPTURE`), operador, ubicación y precisión, distancia al aliado, fuera de la zona, `status` (`ACCEPTED`, `REJECTED`), motivo, media parecida y distancia de huella.
- `inspection.damage_finding`: panel, tipo (`SCRATCH`, `DENT`, `CRACK`, `CORROSION`, `NON_ORIGINAL_PAINT`, `PANEL_MISALIGNMENT`), severidad (`MINOR`, `MODERATE`, `SEVERE`, `STRUCTURAL`), toma, caja normalizada (x, y, ancho, alto entre 0 y 1), confianza, rango de costo y moneda, fuente (`AI`, `ANALYST`), `status` (`PROPOSED`, `CONFIRMED`, `DISMISSED`).
- `inspection.inspection_alert`: código (D6), severidad (`LOW`, `MEDIUM`, `HIGH`), `fraud_signal`, detalle sin datos personales, `status` (`OPEN`, `CONFIRMED`, `DISMISSED`) y resolución del analista.
- `inspection.odometer_reading`: historial por país y placa: kilometraje, fuente (`SELLER_DECLARED`, `AI_PHOTO`, `ANALYST`), `confirmed` (la inspección se cerró con decisión).
- `inspection.checklist_item` (configurable por país, semilla de CR: motor, transmisión, frenos, suspensión, dirección, llantas, batería, luces, aire acondicionado y escáner OBD; `fail_effect` `NONE` o `CAP_LEVEL`), `inspection.checklist_result` (`PASS`, `ATTENTION`, `FAIL`, `NOT_CHECKED`) e `inspection.obd_code`.
- `certification.certification`: inspección, anuncio, vehículo, nivel, `status` (`ACTIVE`, `SUPERSEDED`, `REVOKED`, `EXPIRED`), emisión, vigencia y revocación.
- `listing.listing`: se agregan `certification_id`, `inspection_id`, `certification_level`, `certification_rank` y `certified_until`.
- `media.media_object`: se agregan `perceptual_hash` y las bandas `phash_b0` a `phash_b5`.
- `vehicle.registry_discrepancy`: se agregan `source` (`SELLER_DECLARED`, `PHOTO_OBSERVED`) e `inspection_id`; `declared_value` guarda el valor observado.

## D4. Peritaje por visión (`INSPECTION_VISION`) con un modelo local, sin proveedor externo

- **Sin LLM ni proveedor externo.** El peritaje lo hace un servicio de inferencia propio de Motoria en la red privada, con el mismo patrón que el clasificador de ángulo de la captura guiada (`ml/photo-classifier`, `HttpPhotoAngleClassifierAdapter`). Las fotos del vehículo no salen de la infraestructura de Motoria. `HttpLlmAdapter`, `LlmRequest`, `StubLlmAdapter` y `AiPrompts` quedan idénticos a master: F2 no agrega prompt ni imágenes al `LlmPort`.
- `InspectionVisionPort` en `common.port`, implementado por `ai` (`InspectionVisionService`). Lee cada foto por `MediaPort.readContent` (acceso auditado con el propósito `AI_INSPECTION_VISION`), la reduce con `VisionImageEncoder` a `motoria.ai.inspection-vision.max-image-side` píxeles (1024) en JPEG, envía hasta `motoria.ai.inspection-vision.max-photos` fotos (14) por `InspectionVisionModelPort` y valida la respuesta con `InspectionVisionValidator`.
- **Adaptadores** (`InspectionVisionModelPortProducer`, `motoria.ai.inspection-vision.provider`):
  - `stub` (por defecto): no llama a nada ni mira las fotos; responde sin daños, sin lecturas y con confianza 0, así que toda inspección va al analista, que puede agregar daños a mano.
  - `http`: `HttpInspectionVisionModelAdapter` contra `MOTORIA_INSPECTION_VISION_URL`, con `MOTORIA_INSPECTION_VISION_TOKEN` opcional (Bearer) y `motoria.ai.inspection-vision.timeout` (60 s; conexión 3 s). Las imágenes nunca se escriben en el log.
- **Contrato HTTP del servicio** (versión `inspection-vision-http-v1`; el servicio en Python no es parte de este change y se escribe aparte, como `ml/photo-classifier`):
  - Petición: `POST {url}` (por ejemplo `http://10.90.0.10:8001/v1/inspect`), `Content-Type: application/json`, cuerpo `{"photos": [{"slot": "FRONT", "mimeType": "image/jpeg", "imageBase64": "..."}]}`. Solo van la toma y la imagen; ni la ficha registral, ni la placa, ni el vendedor. Con 14 fotos de 1024 px el cuerpo ronda 3 a 5 MB; el servicio debe aceptar al menos 8 MB.
  - Respuesta 200: un objeto JSON con `modelVersion` (obligatorio, hasta 60 caracteres), `overallConfidence` (0 a 1), `damages[]` (`panel`, `damageType`, `severity`, `slot`, `confidence`, `box` con `x`, `y`, `width`, `height` entre 0 y 1), `color` (`value` en familias D6, `slot`, `confidence`), `otherVehicleSlots[]`, `editSuspectedSlots[]` y, solo si el servicio tiene OCR, `odometer` (`value` en dígitos, `unit` `KM` o `MI`, `slot`, `confidence`), `vin` y `plate` (`value`, `slot`, `confidence`). Un campo ausente o nulo es "no leído".
  - Errores: 400, 415 o 422 (no pudo leer una foto) dan `AI_DOCUMENT_UNREADABLE`; 401 o 403 y la URL vacía o inválida dan `AI_NOT_CONFIGURED`; otro estado fuera de 2xx, falta de conexión o tiempo agotado dan `AI_UNAVAILABLE`; un cuerpo que no es objeto JSON o sin `modelVersion` da `AI_OUTPUT_INVALID`. Cualquiera de ellos deja la inspección en manos del analista con la alerta `AI_ANALYSIS_FAILED` (nunca falla el mensaje).
- **OCR del odómetro y del VIN:** es una puerta del dueño (tasks 0.3). Mientras el servicio no lea odómetro ni VIN, esos campos llegan nulos y las reglas dan `ODOMETER_UNREADABLE` y `VIN_UNREADABLE` (alertas medias que van al analista, que corrige las lecturas a mano en `PUT /backoffice/inspections/{id}/readings`).
- No se envían al modelo los valores de la ficha registral: el modelo lee VIN, placa y color y el sistema compara (así el modelo no "confirma" lo que se le sugiere).
- Esquema de salida validado por `InspectionVisionValidator`: paneles, tipos y severidades de catálogo, toma entre las enviadas, caja dentro de la foto, confianzas entre 0 y 1; lo inválido se descarta y se cuenta. El rango de costo no lo da el modelo: sale de la tabla configurable por severidad (`motoria.inspection.cost.*`, puerta 0.4), para no presentar como estimado un número inventado.
- `ai_inference` (caso `INSPECTION_VISION`) guarda proveedor (`stub` o `http`), la `modelVersion` que devolvió el servicio como modelo (o `unknown` si falló antes), la versión del contrato `inspection-vision-http-v1` en la columna de versión del prompt, referencias de las fotos (ids de media y toma), salida validada, confianza global y latencia; costo 0 y sin tokens (modelo propio). La decisión del analista se escribe en `human_decision` (`APPROVED_AS_PROPOSED`, `LEVEL_CHANGED`, `REJECTED`). Un reanálisis del analista crea otra inferencia.

## D5. Integridad de las fotos

- sha256 y metadatos de captura ya los guarda `media` (F1). Para la captura en el aliado se agregan la ubicación del dispositivo, su precisión, la hora del dispositivo y el operador.
- **Huella perceptual dHash de 64 bits** en Java puro (`media/service/PerceptualHash`): la imagen ya orientada se reduce por promedio de áreas a 9 x 8 en luminancia y cada bit compara dos vecinos horizontales. Se calcula en `MediaUploadService.confirm` para toda foto de vehículo (`MediaKind.isVehiclePhoto()`: `LISTING_PHOTO` e `INSPECTION_PHOTO`), sobre la misma imagen decodificada que da la copia pública. Convive con la captura guiada de master (add-captura-guiada-fotos): la foto guiada también se confirma por ese camino, así que obtiene su huella antes de que corra la validación de ángulo (`MediaPort.checkPhotoAngle`), que no cambia; las fotos confirmadas antes de F2 se calculan al primer uso (`MediaPort.perceptualHash`) y con el trabajo programado `PerceptualHashBackfillJob`, que cada 10 minutos procesa un lote de las más antiguas sin huella (`motoria.media.phash.backfill.enabled`, `.every`, `.batch-size`).
- **Búsqueda por bandas:** los 64 bits se parten en 6 bandas (11, 11, 11, 11, 10 y 10 bits) indexadas; dos huellas a distancia de Hamming 5 o menos comparten al menos una banda (principio del palomar), así que la consulta por bandas no pierde ninguna coincidencia dentro del umbral por defecto (`motoria.inspection.phash.max-distance=5`). La distancia exacta se calcula en Java sobre los candidatos.
- **Regla de reutilización:** una foto parecida es reutilizada si pertenece a otro usuario y no es una foto de este mismo vehículo en otra inspección, o si es una foto de otra inspección de otro vehículo. Así no se marcan las fotos del vendedor frente a las del aliado del mismo carro. La foto se rechaza (`PHOTO_REUSED`, alta, señal de fraude) y el caso va al analista, que puede descartar un falso positivo con nota.
- **Manipulación:** F2 cubre fotos reutilizadas, fotos de otro vehículo (lo dice la IA), sospecha de edición señalada por la IA (alerta media) y foto sin metadatos EXIF (alerta baja). El análisis forense avanzado (niveles de error, ruido, procedencia C2PA) queda diferido (D11).

## D6. Reglas de nivel (`inspection/domain`)

Niveles, de menor a mayor rango: `NOT_CERTIFIED` (0), `AI_INSPECTED` (1, "Inspección IA"), `PARTNER_INSPECTED` (2, "Inspección en aliado"), `MOTORIA_CERTIFIED` (3, "Certificado Motoria"). Coinciden con los cuatro niveles visibles de la base (`publicacion-anuncios`), donde "datos registrales verificados" sigue siendo el `trust_level` de F1.

Nivel máximo (`CertificationLevelPolicy`):
- Con una alerta bloqueante abierta (`VIN_MISMATCH`, `PLATE_MISMATCH`) el máximo es `NOT_CERTIFIED`.
- `REMOTE`, o `PARTNER` sin sello de aliado: máximo `AI_INSPECTED`.
- `PARTNER` con sello (todas las fotos dentro de la zona del aliado y con ubicación): `PARTNER_INSPECTED`.
- `MOTORIA_CERTIFIED` exige además: el aliado ofrece revisión mecánica, todos los puntos obligatorios revisados, ningún punto `FAIL` con efecto `CAP_LEVEL`, códigos OBD activos no más que `motoria.inspection.level.obd-max-active-for-certified` (0) y ningún daño `STRUCTURAL` confirmado o propuesto.

Motivos de revisión (`review_reasons`): `MANUAL_REVIEW_DEFAULT`, `LOW_CONFIDENCE` (confianza global bajo `motoria.inspection.min-confidence`), `AI_ANALYSIS_FAILED`, `STRUCTURAL_DAMAGE` y toda alerta abierta de severidad alta. El nivel propuesto es el máximo; el analista puede aprobar uno menor, nunca uno mayor (`INSPECTION_LEVEL_ABOVE_MAXIMUM`), ni aprobar con alertas bloqueantes abiertas ni revisar una inspección propia (vendedor u operador).

Alertas (`AlertCode`, severidad por defecto): `AI_ANALYSIS_FAILED` (media), `LOW_CONFIDENCE` (media), `ODOMETER_UNREADABLE` (media), `ODOMETER_ROLLBACK` (alta, fraude), `ODOMETER_BELOW_DECLARED_HISTORY` (media), `ODOMETER_DECLARED_MISMATCH` (media), `VIN_MISMATCH` (alta, fraude, bloquea), `VIN_UNREADABLE` (media), `PLATE_MISMATCH` (alta, fraude, bloquea), `COLOR_MISMATCH` (media), `PHOTO_REUSED` (alta, fraude), `PHOTO_OTHER_VEHICLE` (alta, fraude), `PHOTO_EDIT_SUSPECTED` (media), `PHOTO_METADATA_MISSING` (baja), `STRUCTURAL_DAMAGE` (alta), `CAPTURE_OUTSIDE_PARTNER` (media), `CAPTURE_LOCATION_MISSING` (baja), `OBD_ACTIVE_CODES` (media), `CHECKLIST_FAILED` (media), `CHECKLIST_INCOMPLETE` (baja).

**Odómetro** (`OdometerPolicy`): la lectura en millas se convierte a km. Sin lectura o con confianza bajo `motoria.inspection.odometer.min-confidence`: `ODOMETER_UNREADABLE`. Menor que la mayor lectura confirmada de la misma placa (país y placa normalizada) menos la tolerancia (`tolerance-km`): `ODOMETER_ROLLBACK`. Menor que un kilometraje declarado antes en Motoria: `ODOMETER_BELOW_DECLARED_HISTORY`. Diferencia con el declarado de este anuncio mayor que `declared-tolerance-pct`: `ODOMETER_DECLARED_MISMATCH`. Cada inspección guarda el declarado y la lectura en `odometer_reading`; se marcan confirmadas al cerrar la inspección con decisión.

**Consistencia** (`ConsistencyPolicy`): VIN y placa se normalizan (mayúsculas, solo letras y números); el VIN leído con confianza bajo `vin-min-confidence` es `UNREADABLE`. Color: el color registral (texto del informe) y el leído se llevan a familias (`WHITE`, `BLACK`, `GRAY`, `SILVER`, `RED`, `BLUE`, `GREEN`, `YELLOW`, `ORANGE`, `BROWN`, `BEIGE`, `GOLD`, `PURPLE`) por palabras clave en español e inglés; distinto es `COLOR_MISMATCH` (media: un repintado no es fraude). VIN y color distintos se registran en `vehicle.registry_discrepancy` con fuente `PHOTO_OBSERVED` por `VehicleRegistryPort`.

**Captura en el aliado** (`CaptureLocationPolicy`): distancia de Haversine entre la ubicación de la foto y la del aliado; fuera si supera el radio del aliado más la precisión informada (hasta 100 m de holgura). Sin ubicación: `CAPTURE_LOCATION_MISSING`; fuera: `CAPTURE_OUTSIDE_PARTNER`. Cualquiera de las dos quita el sello de aliado.

## D7. Red de aliados

- Registro: cualquier usuario autenticado registra su negocio (`POST /partners`) y queda `PENDING`. El `ADMIN` lo aprueba solo con documentos verificados y capacitación en el protocolo (`POST /admin/partners/{id}/approve`), lo suspende con motivo o lo reactiva. El rol `PARTNER` se asigna en Keycloak (puerta 0.5); el backend exige además ser operador activo del aliado.
- Agenda: franjas de `slot_minutes` entre apertura y cierre en los días hábiles, en la zona `motoria.partner.zone`; cupo por franja = `bays`, tope diario = `daily_capacity`; reserva con al menos `booking.min-lead` de anticipación y hasta `booking.max-days-ahead` días. La reserva bloquea la fila del aliado (`PESSIMISTIC_WRITE`) para que dos reservas simultáneas no excedan el cupo.
- Solo un aliado `ACTIVE` recibe citas; suspender no cancela las citas ya reservadas (el administrador decide).
- Calidad: por ventana (`quality.window`, 30 días) se calculan sesiones completadas, ausencias, cancelaciones, duración promedio y proporción de fotos rechazadas. Si la proporción supera `quality.max-rejected-ratio` con al menos `quality.min-sessions`, se marca `quality_alert` y se publica `partner.quality.alert`; la suspensión la decide el administrador.

## D8. Certificado e informe

- Vigencia: `motoria.certification.validity` (90 días por defecto, puerta 0.4). Un trabajo periódico (cada hora por defecto, `motoria.certification.expiry.every`; se apaga con `motoria.certification.expiry.enabled`) vence los certificados y avisa al anuncio; además la búsqueda y la ficha comparan la vigencia con la hora actual, así que un certificado vencido nunca se muestra aunque el trabajo no haya corrido.
- Un certificado nuevo del mismo anuncio deja el anterior en `SUPERSEDED`. La revocación (`BACKOFFICE` o `ADMIN`) exige motivo.
- Informe: `GET /inspections/{id}/report` (JSON) y `.../report.pdf` (PDFBox, fuente Helvetica). Público solo con certificado activo; el vendedor dueño y el backoffice lo ven siempre. Contenido para el comprador: nivel, vigencia, fecha de análisis y de decisión, versión del modelo (proveedor, modelo y prompt), revisado por analista, modo y aliado, daños confirmados o propuestos con su rango de costo, resultado del odómetro, consistencia de VIN, placa y color (resultado, nunca el VIN ni la placa), lista mecánica y códigos OBD. No lleva datos del propietario ni alertas de fraude. Los textos del PDF salen de `inspection/report-labels.json` (español e inglés, `?language=`).
- Verificación pública: `GET /certifications/{id}` devuelve nivel, estado y vigencia; su id va impreso en el PDF.

## D9. Contrato de API (JSON; errores con `code` estable)

Público:
- `GET /listings?...&certification=AI_INSPECTED|PARTNER_INSPECTED|MOTORIA_CERTIFIED`: nivel mínimo con certificado vigente, un filtro más de la búsqueda dinámica de master (add-busqueda-dinamica): va en la URL del portal, se lee en `ListingSearchParser` como valor único de catálogo (`LISTING_SEARCH_VALUE_UNKNOWN` si no existe) y llega a `ListingFilter.certification`. En el SQL nativo (`ListingSearchSql`) es un fragmento fijo con parámetro con nombre, nunca un valor concatenado: `AND l.certification_rank >= :minCertificationRank AND l.certified_until > CURRENT_TIMESTAMP`. Se usa `CURRENT_TIMESTAMP` de la base y no un parámetro con la hora, para que `ListingFilter` (clave de la caché de facetas) no cambie a cada petición. `ListingSummary` agrega `certificationLevel` y `certifiedUntil` (nulos si no hay certificado vigente). `ListingDetail` agrega `certification` (`certificationId`, `inspectionId`, `level`, `validUntil`) o `null`. `sort=RELEVANCE` ordena primero por `certification_rank` (D2, índice de V25).
- `GET /listings/facets` agrega `certificationLevels`: siempre los tres niveles, cada uno con los anuncios que tienen certificado vigente de **al menos** ese nivel, contados con todos los filtros menos el de certificación (regla de master: cada grupo sin su propio filtro; `ListingFacetGroup.CERTIFICATION`). Es una sola consulta con `count(*) FILTER (...)` y parámetros `:certificationRankAi`, `:certificationRankPartner`, `:certificationRankMotoria`. El portal lo muestra como un grupo de opción única con su conteo, un chip de filtro aplicado y el sello en la tarjeta del resultado.
- La bandera `certified` de master sigue filtrando `trust_level = REGISTRY_VERIFIED`; solo cambia el texto de su atajo (`search.quick.certified`) de «Certificado Motoria» a «Registro verificado» / «Registry verified» (en el panel ya decía «Datos registrales verificados»). «Certificado Motoria» queda reservado para el nivel `MOTORIA_CERTIFIED`. El filtro de inspección y el título del bloque de la ficha (`listing.certificationTitle`) se rotulan «Inspección certificada» / «Certified inspection».
- `GET /inspections/{id}/report?language=es|en` devuelve `InspectionReport`; `GET /inspections/{id}/report.pdf?language=` devuelve `application/pdf`.
- `GET /certifications/{id}` devuelve `CertificationVerification`.
- `GET /partners?province&service&page&size` (solo `ACTIVE`) y `GET /partners/{id}/availability?date=YYYY-MM-DD` devuelve `{partnerId, date, zone, slots: [{startsAt, endsAt, remaining}]}`.

Vendedor (`SELLER`, `DEALER`, `ADMIN`):
- `GET /inspections/options?listingId` devuelve `{listingId, eligible, blockers[], missingSlots[], remoteFee, partnerFee, validityDays}`.
- `POST /inspections` (`listingId`, `mode`, `acceptedFee` opcional) responde 201 con `Inspection`.
- `GET /inspections?listingId&page&size` (las propias). `GET /inspections/{id}` acepta `SELLER`, `DEALER`, `PARTNER`, `BACKOFFICE` y `ADMIN`; el servicio exige ser el vendedor dueño, operador activo del aliado de la cita o del backoffice.
- `POST /inspections/{id}/appointment` (`partnerId`, `startsAt`); `DELETE /inspections/{id}/appointment`; `POST /inspections/{id}/cancel`.

Operador del aliado (`PARTNER`):
- `GET /partner-portal/partners` (aliados donde es operador activo) y `GET /partner-portal/appointments?date` (citas del día de sus aliados, página).
- `POST /inspections/{id}/check-in`; `POST /inspections/{id}/no-show`; `GET /inspections/{id}/capture` devuelve `CaptureSession`.
- `PUT /inspections/{id}/captured-photos/{slot}` (`mediaId`, `latitude`, `longitude`, `accuracyMeters`, `capturedAt`); la media es `INSPECTION_PHOTO` del propio operador.
- `PUT /inspections/{id}/checklist` (`items[]` con `code`, `result`, `notes`; `obdCodes[]` con `code`, `description`).
- `POST /inspections/{id}/capture-complete`.

Usuario autenticado:
- `POST /partners` (registro del aliado, queda `PENDING`); `GET /partners/mine`.
- `GET /inspections/checklist?country=CR` (lista mecánica activa).

Backoffice (`BACKOFFICE`, `ADMIN`):
- `GET /backoffice/inspections?status=IN_REVIEW&page&size`; `GET /backoffice/inspections/{id}` devuelve `InspectionReviewDetail`.
- `PUT /backoffice/inspections/{id}/readings` (`odometerKm`, `vin`, `plate`, `color`, todos opcionales).
- `POST /backoffice/inspections/{id}/findings` (`panel`, `damageType`, `severity`, `slot`, `notes`); `PUT /backoffice/inspections/{id}/findings/{findingId}` (`status` `CONFIRMED` o `DISMISSED`).
- `PUT /backoffice/inspections/{id}/alerts/{alertId}` (`status` `CONFIRMED` o `DISMISSED`, `note` obligatoria para descartar una señal de fraude).
- `POST /backoffice/inspections/{id}/approve` (`level`, `notes`); `POST /backoffice/inspections/{id}/reject` (`reason`); `POST /backoffice/inspections/{id}/reanalyze`.
- `POST /backoffice/certifications/{id}/revoke` (`reason`).

Administrador (`ADMIN`):
- `GET /admin/partners?status&page&size`; `GET /admin/partners/{id}` (con operadores y métricas); `PUT /admin/partners/{id}`; `POST /admin/partners/{id}/approve` (`documentsVerified`, `protocolTrained`); `POST /admin/partners/{id}/suspend` (`reason`); `POST /admin/partners/{id}/reactivate`; `POST /admin/partners/{id}/operators` (`userId`); `DELETE /admin/partners/{id}/operators/{userId}`.
- `GET /admin/inspection-checklist/{country}` (todos los puntos, también los inactivos) y `PUT /admin/inspection-checklist/{country}/{code}` (`category`, `required`, `order`, `labelKey`, `failEffect`, `active`).

Toda lista devuelve `{items, page, size, total}` desde 0 (D9.1 de F1). Las fechas van en ISO 8601 UTC; los horarios del aliado se presentan en la zona del aliado.

## D10. Decisiones de implementación (2026-11-23)

- **Puertos nuevos en `common.port`:** `ListingInspectionPort` (`listing`: anuncio, vendedor, vehículo, kilometraje y fotos por toma), `InspectionVisionPort` (`ai`), `PartnerSchedulingPort` (`partner`: reservar, cancelar, llegada, ausencia, cierre, contexto del operador y resultado de la captura; devuelve `PartnerAppointmentSnapshot`, nombre distinto del `AppointmentSnapshot` de las citas de master; corre dentro de la transacción de `inspection`, así la cita y la inspección cambian juntas), `CertificationStatusPort` (`certification`). Se amplían `MediaPort` (huella y fotos parecidas) y `VehicleRegistryPort` (diferencia observada). Los módulos siguen sin importarse entre sí.
- **Toda transición de la cita pasa por `inspection`**, que llama al puerto del aliado; el portal del aliado solo lista citas. Así no hay eventos en sentido contrario ni estados que se desincronicen.
- **Consumidor heredado reemplazado:** la versión F1 de `certification/event/CertificationEventConsumer.java` y de `certification/service/CertificationService.java` solo escribía un log al recibir `listing.certification.requested`; ambos archivos se reescriben (el consumidor ahora escucha `inspection.completed` y el servicio hace verificación, revocación y vencimiento). Se borran `certification/dto/CertificationRequestedCommand.java` y `CertificationEventConsumerTest.java`, y se retira el canal `listing-certification-requested-in`. `PATCH /listings/{id}/request-certification` (F1) sigue publicando el evento para `notification`, sin otro efecto; el portal usa `POST /inspections`.
- **`trust_level` no cambia:** sigue siendo `NONE` o `REGISTRY_VERIFIED` (dato registral). El nivel de certificación va en columnas propias del anuncio con su rango numérico para ordenar; ampliar `trust_level` habría roto el orden alfabético que usa la relevancia de F1 y mezclado dos verificaciones distintas. `ListingRepository.markVehicleVerified` (F1) sigue tocando solo `trust_level`. Un evento atrasado de un certificado más viejo no reemplaza uno más nuevo (gana el de mayor vigencia), así el orden de entrega de `listing.certification.completed` no importa.
- **Mappers de los módulos nuevos:** clases simples (`PartnerMapper`, `InspectionMapper`) en lugar de MapStruct, porque las vistas son records anidados armados con datos de varios puertos.
- **Concurrencia del análisis:** cada paso que escribe bloquea la fila de la inspección (`PESSIMISTIC_WRITE`), así el análisis y el analista nunca escriben a la vez.
- **Señal de fraude:** se guarda como alerta con `fraud_signal = true` (índice parcial por código); la bandeja del oficial de cumplimiento queda para la base 1.3 y 1.4.
- **Fotos de otro vehículo y reutilizadas:** la foto se rechaza solo dentro de la inspección (no se borra del anuncio); el analista puede descartar la alerta con nota y la foto vuelve a contar.
- **Costos:** tabla por severidad en configuración (CRC), no del modelo (D4).
- **Análisis asíncrono e idempotente:** el consumidor de `inspection.photos.submitted` solo actúa si la inspección sigue en `ANALYZING` y sin `analyzed_at`; el modelo corre fuera de transacciones; el resultado se aplica en una transacción que relee la inspección. Un fallo del modelo se absorbe (`AI_ANALYSIS_FAILED`); lo demás va a la DLQ.
- **Concurrencia:** índices únicos parciales (D2) traducidos a 409 con código estable (`INSPECTION_ALREADY_ACTIVE`, `PARTNER_APPOINTMENT_CONFLICT`); la reserva bloquea la fila del aliado; una foto por toma con `UNIQUE (inspection_id, slot)`.
- **Tarifa:** se muestra y se compara con la aceptada como en F1 (`INSPECTION_FEE_MISMATCH`); vacía significa sin cargo en el piloto. El cobro no está en F2; lo agrega `add-cobros-motoria` (2026-12-12): con tarifa, la inspección espera su pago en `AWAITING_PAYMENT`.
- **Fotos del aliado:** `INSPECTION_PHOTO`, solo rol `PARTNER`, JPEG o PNG, resolución mínima de F1, copia pública sin metadatos (para mostrarlas en el informe) y original privado.
- **Textos del PDF:** recurso `inspection/report-labels.json` leído como UTF-8; el resto del i18n sigue en el frontend.

## D11. Diferido y por qué

| Tema | Fase | Motivo |
|---|---|---|
| Kilometraje de la RTV | F7 | No hay fuente ni convenio (base D8.3); el antifraude usa el historial propio |
| Desgaste visible (volante, pedales, asiento) como señal del odómetro | Tras el conjunto dorado (puerta 0.2) | Sin fotos etiquetadas no se puede medir el falso positivo |
| Forense avanzado de manipulación (niveles de error, ruido, C2PA) | Fuera del roadmap D6; decisión del dueño (puerta 0.9) | Requiere librería o servicio y medición; F2 cubre reutilización, otro vehículo, sospecha de la IA y metadatos |
| Estilo frente a la ficha | F8 (decodificador VIN) | No hay catálogo de estilos para comparar |
| API del informe para aseguradoras y bancos con consentimiento y auditoría | F4 y F6 | Depende de los contratos de NEXUS y de los bancos; el informe público ya existe |
| Recordatorios de la cita por correo o SMS | Cuando se elija proveedor de notificaciones | `notification` solo registra en F2 como en F1 |
| Liquidación del aliado | F5 (pagos y custodia) | No hay cobro de la certificación todavía |
| Reclamos como métrica de calidad | Fuera del roadmap D6; decisión del dueño (puerta 0.10) | No existe módulo de reclamos |
| Aprobación automática sin analista | Tras medir con el conjunto dorado | `manual-review-default=true` hasta entonces |

## D12. Riesgos

- **Precisión del modelo de visión** desconocida hasta tener el conjunto dorado; por eso todo pasa por el analista y el costo es una tabla, no una estimación del modelo.
- **Ubicación del dispositivo** falsificable desde el navegador; la geocerca es un control disuasivo, no una prueba. El sello de aliado se apoya también en el operador identificado y en la cita.
- **Huella perceptual:** fotos muy parecidas de carros distintos del mismo modelo y color (por ejemplo el VIN de cerca) podrían coincidir; por eso la coincidencia va al analista y no rechaza el anuncio.
- **Fotos anteriores a F2** no tienen huella hasta su primer uso; una foto robada de un anuncio de F1 que nunca se inspeccionó no se detecta hasta que esa foto se calcule. Mitigación: el trabajo programado `PerceptualHashBackfillJob` (cada 10 minutos, lotes de `motoria.media.phash.backfill.batch-size`) recorre esas fotos desde el despliegue (tasks 3.4).
- **Carga del modelo:** hasta 14 fotos por análisis (`motoria.ai.inspection-vision.max-photos`); el servicio local corre en la VM de IA y un análisis lento solo demora el consumidor, que corre fuera de la petición.
- **Sin modelo de visión entrenado todavía:** con `provider=stub` (por defecto) el peritaje depende del analista. El valor del producto en el piloto viene de la captura en el aliado, la huella perceptual, las reglas y la revisión humana; el modelo se agrega sin tocar el backend cuando el servicio cumpla el contrato de D4.
- **Rótulos en la búsqueda (decidido por el dueño):** el atajo de master pasa a «Registro verificado» para que «Certificado Motoria» nombre solo el nivel `MOTORIA_CERTIFIED` (D9). Quien tenga guardado un enlace con `certified=true` sigue obteniendo lo mismo.

## D13. Integración con master `b1d915e` (2026-12-04)

- **Visión local:** se retira el uso del LLM con imágenes del primer borrador (prompt `INSPECTION_VISION`, imagen en `LlmRequest`, cambios en `HttpLlmAdapter` y `StubLlmAdapter`); esos archivos quedan como en master y el peritaje va por el servicio HTTP propio (D4). La configuración `motoria.ai.vision.*` pasa a `motoria.ai.inspection-vision.*`.
- **Puertos y nombres:** `AppointmentSnapshot` de F2 pasa a `PartnerAppointmentSnapshot`; la entidad `partner.domain.Appointment` se registra como `PartnerAppointment` (había dos entidades JPA llamadas `Appointment`); en el frontend `AppointmentStatus`/`APPOINTMENT_STATUSES` de F2 pasan a `PartnerAppointmentStatus`/`PARTNER_APPOINTMENT_STATUSES`, `useBookAppointment`/`useCancelAppointment` a `useBookPartnerAppointment`/`useCancelPartnerAppointment` y el catálogo `appointmentStatus.*` a `partnerAppointmentStatus.*`; `WEEK_DAYS` se toma de `notary.ts` de master.
- **Búsqueda:** `HomePage.tsx` ya no existe; el filtro y el sello de certificación se llevan a `pages/search` (estado en la URL, grupo de faceta, chip y tarjeta) y al backend como filtro y faceta (D9). `ListingRepository` y `ListingSearchService` quedan como en master.
- **Media:** `MediaPort`, `MediaPortAdapter`, `MediaKind` y `MediaUploadService` combinan la validación de ángulo y `NOTARY_DOCUMENT` de master con la huella y `INSPECTION_PHOTO` de F2. `MediaSnapshot` agrega `exifPresent` al final; sus llamadores de master (pruebas de notarios) pasan `null`.
- **Horas del aliado en el portal:** el selector de horarios y la agenda del operador muestran la hora de Costa Rica con `useFormat().crTime` y `crDateTime`, como las citas de master.
