# Tareas · add-lectura-tive-dekra

- [x] V84: `inspection.tive_card` (estado, archivo como evidencia, lectura y confirmación en JSON, índices únicos parciales)
- [x] `TiveCardParser` tolerante a OCR y `TiveFileExtractor` (PDF con texto, PDF escaneado, foto, texto)
- [x] IA: `TIVE_READING`, prompt `tive-reading-v1`, `TiveReadingService` y stub con tarjeta ficticia
- [x] `TivePolicy`: clasificación configurable y validaciones OK / ALERTA / ERROR en «usted»
- [x] `TiveCardService` y endpoints del vendedor, del taller, público y del backoffice
- [x] RTV del anuncio verificada al confirmar (`ListingInspectionPort.recordVerifiedRtv`) y sello recalculado
- [x] Sello: defecto que suspende → `MECHANICAL_TIVE_*` → `MECHANICAL_RISK` (sin motivo nuevo)
- [x] Informe impreso: sección TIVE con la fuente, sin placa ni VIN
- [x] Portal: subida en el paso de equipamiento (RTV) y en «Mis anuncios»; sección en la ficha; referencia en la captura del taller
- [x] Backoffice: bandeja «Tarjetas TIVE», revisión lado a lado y tarjeta en la revisión del anuncio
- [x] i18n es/en, fixtures ficticios (pruebas y demo) y pruebas backend y vitest
