# Propuesta · add-lectura-tive-dekra

## Por qué
La revisión técnica vehicular (RTV) del anuncio hoy es solo declarada por el vendedor (`inspection_current`). En Costa
Rica la hace DEKRA y entrega la tarjeta TIVE («Tarjeta de Inspección Técnica Vehicular») con la placa, el VIN, el
odómetro, la vigencia, los defectos con su calificación (LEVE, GRAVE, MUY GRAVE), las mediciones y el resultado. Leerla
y verificarla da al comprador evidencia de la RTV y a Motoria señales de fraude (odómetro, placa, VIN) y de riesgo
mecánico.

## Qué cambia
- **Solo el vendedor** sube la tarjeta (foto JPG/PNG/WEBP/HEIC, PDF o copia en texto): al publicar, en el paso de
  datos declarados y RTV, y después desde «Mis anuncios». El taller aliado no la sube: la ve como referencia en la
  captura de la inspección.
- Lectura agnóstica al medio: texto del PDF con PDFBox y un parser tolerante a OCR; foto o PDF escaneado por el puerto
  de IA (caso de uso `TIVE_READING`, prompt `tive-reading-v1`; en demo y pruebas el stub devuelve una tarjeta ficticia).
- Validaciones OK / ALERTA / ERROR con mensajes en «usted»: placa, VIN, marca, modelo y año contra el anuncio;
  vigencia y antigüedad; odómetro actual ≥ anterior y contra el km declarado y el de la inspección Motoria (más km en
  DEKRA ⇒ alerta de posible alteración); coherencia del resultado con los defectos y fecha de reinspección.
- Clasificación configurable por calificación: LEVE ámbar (observación); GRAVE rojo y «Requiere nueva inspección
  DEKRA» con la fecha máxima; MUY GRAVE rojo y suspensión del sello por el motivo existente `MECHANICAL_RISK`.
- Revisión humana en el backoffice (bandeja «Tarjetas TIVE»): imagen y datos lado a lado, corrección, validación al
  momento, confirmación o rechazo con nota. Solo lo confirmado cuenta; al confirmar, la RTV del anuncio pasa a
  «verificada con tarjeta TIVE» y el sello se recalcula.
- Se muestra en la ficha del anuncio (sin placa, VIN ni número de tarjeta), en la revisión del anuncio del backoffice,
  en la captura del taller y en el informe impreso (PDF) con «Fuente: tarjeta TIVE de DEKRA», sin logos de DEKRA, MOPT
  ni COSEVI.
- V84: tabla `inspection.tive_card` con el archivo original como evidencia en el bucket privado.

## Fuera de alcance
- Consultar a DEKRA o al MOPT en línea; leer los códigos de inspectores, firmas u observaciones; guardar datos del
  dueño (la tarjeta no los trae).
