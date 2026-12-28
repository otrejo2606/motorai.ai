# Diseño · add-lectura-tive-dekra

## D1. Módulo y datos
La tarjeta vive en el módulo `inspection` (es una inspección técnica del vehículo) pero pertenece al **anuncio**, no a
una inspección de Motoria. Tabla `inspection.tive_card` (V84): anuncio, vehículo, vendedor, estado
(`PENDING_REVIEW`, `CONFIRMED`, `REJECTED`, `SUPERSEDED`), archivo (clave en S3 privado construida con ids, nombre
solo para mostrar, tipo, tamaño, SHA-256), origen de la lectura (`RULES` o `AI`), `extracted` (lo leído) y `confirmed`
(lo confirmado por el analista) como JSON de `TiveData`, y columnas del dato confirmado para consultas (resultado, peor
calificación, fechas, odómetro). Índices únicos parciales: una confirmada y una pendiente por anuncio. Los datos del
anuncio y del registro se leen por `ListingInspectionPort` y `VehicleRegistryPort`.

## D2. Lectura agnóstica al medio
`TiveFileExtractor` reconoce el archivo por su firma (PDF, JPEG, PNG, WEBP, HEIC) o lo toma como texto (UTF-8 o
Windows-1252). PDF con texto → PDFBox → `TiveCardParser`; foto o PDF escaneado (páginas en PNG) → `TiveReaderPort`
(módulo `ai`, `TiveReadingService`, prompt fijo; el contenido es dato, nunca instrucciones). Lo que propone la IA pasa
por los mismos normalizadores del parser (`fromFields`). La vista previa no guarda nada; al enviar, si fue una foto se
manda lo ya leído para no preguntar dos veces a la IA, y un PDF con texto se vuelve a leer con las reglas.

`TiveCardParser`: etiquetas sin tildes y en cualquier caja, valor en la misma línea (cortado en la siguiente etiqueta)
o en la siguiente; campos vacíos con guiones; km con separadores y en millas; VIN de 17 sin I/O/Q (O y Q se leen como
0 e I como 1); placa costarricense; fechas dd/mm/aaaa o ISO; «válida hasta» como mes y año en español o inglés;
defectos por sección (código del manual, grupo, detalle y calificación en la misma línea o en las siguientes);
mediciones por prefijo (Opa., Susp., Alin., Fren.); resultado y tipo de servicio.

## D3. Clasificación
`TivePolicy.assess`: efecto configurable por calificación (`motoria.inspection.tive.effect.*`): `OBSERVATION`,
`REINSPECTION` o `SUSPEND_SEAL` (por defecto LEVE, GRAVE y MUY GRAVE). Resultado global: Peligroso si algún defecto
suspende; Desfavorable si alguno pide reinspección (o la tarjeta dice desfavorable sin defectos); Favorable con defectos
leves; Favorable. La RTV cuenta como vigente si «válida hasta» no pasó y el resultado es favorable.

## D4. Flujo y revisión humana
Solo el dueño del anuncio (o ADMIN) sube; un envío nuevo reemplaza la pendiente; la confirmada sigue contando hasta que
se confirme otra. El analista del backoffice no puede ser el vendedor. Al confirmar: se normalizan los datos
corregidos, se reemplaza la confirmada anterior, y `ListingInspectionPort.recordVerifiedRtv` actualiza
`inspection_current` del anuncio y recalcula el sello.

## D5. Validaciones
`TivePolicy.validate` devuelve `{code, level, message, params}`; el portal traduce por `code.level_N` (N parámetros) y
usa el mensaje del servidor (español, con «usted») si falta la traducción. Códigos: PLATE, VIN, BRAND, MODEL, YEAR,
VALIDITY, INSPECTION_AGE, ODOMETER_ORDER, ODOMETER_DECLARED, ODOMETER_INSPECTION, RESULT_COHERENCE, REINSPECTION_DATE,
DEFECT_RATING. Tolerancia de km y antigüedad máxima configurables.

## D6. Sello
`TiveSealSignals` entrega los códigos `TIVE_<punto>` de los defectos que suspenden; `InspectionTrustSealPortAdapter`
los suma a los riesgos mecánicos (también sin inspecciones de Motoria), y el anuncio los ve como `MECHANICAL_TIVE_6.2`
→ motivo existente `MECHANICAL_RISK`. No se agrega un motivo nuevo.

Texto del motivo: cuando el riesgo mecánico viene de la tarjeta (`MECHANICAL_TIVE_*`), la notificación al vendedor y
el texto visible dicen «La tarjeta TIVE de DEKRA reporta un defecto muy grave», no «el taller marcó…». La respuesta del
sello trae `mechanicalRiskSources` (`WORKSHOP`, `TIVE_DEKRA`), sin códigos, para que el público también lo lea; si hay
riesgo del taller y de la tarjeta, se muestran los dos. Se mantiene: solo el analista corrige los datos leídos, solo
MUY GRAVE suspende el sello, antigüedad máxima 12 meses y tolerancia de 1000 km (valores por defecto).

## D7. Dónde se muestra
Ficha pública (solo la confirmada, sin placa, VIN ni número de tarjeta, y solo si el anuncio está publicado o
vendido); vendedor (pendiente, confirmada y rechazo con nota); taller (referencia, marcada si aún no está verificada);
backoffice (bandeja, revisión lado a lado y tarjeta en la revisión del anuncio); informe impreso de la inspección
(sección con resultado, vigencia, reinspección, odómetro, defectos, mediciones, «Fuente: tarjeta TIVE de DEKRA»; sin
placa ni VIN y sin logos de terceros).

## Endpoints
- `GET /listings/{id}/tive` (público; más datos al dueño y al backoffice)
- `POST /listings/{id}/tive/preview`, `POST /listings/{id}/tive` (SELLER, DEALER, ADMIN; solo el dueño)
- `GET /inspections/{id}/tive` (taller de la cita, vendedor, backoffice)
- `GET /backoffice/tive-cards?status=`, `GET /backoffice/tive-cards/{id}`, `GET .../{id}/file`,
  `POST .../{id}/check`, `POST .../{id}/confirm`, `POST .../{id}/reject` (BACKOFFICE, ADMIN)
