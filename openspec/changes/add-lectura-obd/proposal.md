# Lectura OBD

Parte de la rama `feat/catalogo-vehiculos`. El taller aliado ya puede escribir códigos OBD a mano en la captura certificada. Con este cambio puede importar el reporte de **cualquier escáner**. Motoria interpreta cada código con un catálogo propio por marca y el resultado se ve en el semáforo, en el sello y en un informe OBD impreso.

## Why

Hoy un código OBD es solo texto. Motoria no sabe qué tan grave es, de qué sistema es ni si está pendiente o activo, así que no puede pesar en el semáforo ni en el sello «Motoria Trust Verified». Además, el taller tiene que copiar a mano lo que su escáner ya exportó. Y no sabemos qué escáneres usan los talleres: puede ser una app de un adaptador, un escáner de mano, un equipo de taller o una foto de la pantalla.

## What Changes

- **Catálogo de códigos de falla por marca** en el esquema `catalog`:
  - cuelga de la tabla de marcas del catálogo de vehículos (FK a `catalog.make`);
  - protocolo `OBD_I` u `OBD_II`; la marca es NULL solo para los genéricos OBD-II;
  - años opcionales;
  - resolución: primero la marca y el año, después el genérico (genérico solo en OBD-II).
  - No hay nivel de modelo.
  - Semilla demo: 46 genéricos OBD-II con descripciones propias en español («Motoria (demo)») y algunos de fabricante OBD-II y OBD-I marcados «Motoria (demo) — ilustrativo, no oficial».
- **Corte OBD-I/OBD-II** por año del modelo:
  - 1996 por defecto, configurable;
  - una marca puede tener su propio año de corte en `catalog.obd_make_setting`;
  - el taller corrige el protocolo en la vista previa.
- **Reglas de gravedad propias**:
  - fallo de encendido P030x → alta;
  - chasis C0xxx → alta;
  - bolsas de aire B00xx → crítica;
  - red U0xxx → media;
  - emisiones → media;
  - código del fabricante sin descripción → media;
  - un código pendiente es como mucho baja; uno en historial es informativo.
  - La gravedad del catálogo prevalece sobre las reglas.
- **Importar reporte del escáner**, en la captura del taller aliado:
  - 100 % agnóstico, sin lector por marca ni por app; una sola extracción genérica sobre el texto;
  - acepta archivo (PDF con texto, CSV, TXT), texto pegado o foto (JPG, PNG, WEBP, HEIC); un PDF escaneado sin texto se trata como foto;
  - fotos, PDF escaneados y textos donde las reglas no encuentran códigos van al **puerto de IA** existente (stub determinista por defecto);
  - lo que propone la IA pasa por las mismas validaciones de formato que las reglas;
  - vista previa con la descripción del catálogo, la gravedad, el sistema, la fuente, el origen (REGLAS / IA / MANUAL) y la descripción del propio escáner;
  - alertas de VIN y kilometraje;
  - el taller corrige el estado y el protocolo, quita líneas y confirma. Sin códigos dice «No se encontraron códigos en el reporte» y permite guardar «sin códigos» de forma explícita;
  - el archivo original se guarda en S3 privado como evidencia.
- **Captura manual** se mantiene. Un código escrito a mano también se resuelve contra el catálogo y lleva estado.
- **Semáforo y sello**:
  - un código crítico activo es rojo y suspende el sello con el motivo existente `MECHANICAL_RISK`;
  - alta, media o baja activo es ámbar (observación);
  - pendiente, historial o informativo es solo informativo.
- **Informe OBD impreso** (PDF): botón «Imprimir informe OBD» en la revisión del backoffice y en el informe del portal, con el mismo acceso que el informe de inspección y el aviso «Las descripciones son orientativas; el diagnóstico final corresponde al taller.».
- **Backoffice «Códigos de falla OBD»** (ADMIN):
  - búsqueda y filtros por marca, protocolo y fuente;
  - edición puntual de la descripción y la gravedad, y desactivar o reactivar;
  - importación CSV con vista previa y «reemplazar los códigos de la misma fuente»;
  - acceso desde cada marca del catálogo de vehículos.

## Impact

- Specs: capacidad nueva `lectura-obd`.
- Base de datos: **V83**:
  - `catalog.dtc_code`;
  - `catalog.obd_make_setting`;
  - `inspection.obd_report`;
  - columnas nuevas en `inspection.obd_code`: protocolo, estado, byte de falla, gravedad, sistema, descripción y fuente del catálogo, regla, origen y reporte.
- Código:
  - `catalog`: `CatalogDtcService` implementa el puerto `DtcCatalogPort`;
  - `inspection`: `ObdReportParser`, `DtcSeverityPolicy`, `ObdReportService`, `ObdPdfRenderer`, y la extensión de `InspectionTrustSealPortAdapter`;
  - `ai`: caso `OBD_REPORT_READING`, prompt `obd-report-reading-v1` y `ObdReportReadingService`, que implementa `ObdReportReaderPort`;
  - `listing`: marca, código de catálogo y año en `ListingInspectionSnapshot`;
  - paquetes `api`, `ui` e `i18n`, y ambos portales.
- API nueva:
  - `POST /inspections/{id}/obd-report/preview` (PARTNER);
  - `POST /inspections/{id}/obd-report` (PARTNER);
  - `GET /inspections/{id}/obd-report.pdf`;
  - `GET /backoffice/inspections/{id}/obd-report/file` (BACKOFFICE, ADMIN);
  - `GET|POST|PUT /admin/catalog/dtc-codes…`.
- Las descripciones son textos propios. No se copia SAE J2012 ni ISO 15031-6 ni listas de internet.
