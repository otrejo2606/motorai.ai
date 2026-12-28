# Diseño · add-lectura-obd

## D1. Catálogo por marca en el esquema `catalog`

- `catalog.dtc_code` tiene: `protocol`, `make_code` (FK a `catalog.make`), `year_from`, `year_to`, `code`, `system`, `description_es`, `severity`, `source`, `active` y auditoría.
- Restricciones:
  - la marca es NULL solo en OBD-II (genérico del estándar);
  - el formato del código depende del protocolo: OBD-II `[PBCU][0-3][0-9A-F]{3}`, OBD-I de 2 a 4 dígitos;
  - unicidad por `(protocolo, marca, código, rango de años)`.
- No hay nivel de modelo: el dueño pidió el catálogo por marca.
- El catálogo vive en `catalog` porque las FK entre esquemas solo pueden apuntar al catálogo de marcas. `inspection` lo lee por el puerto `DtcCatalogPort`; no hay FK de `inspection` a `catalog`.
- Resolución (`CatalogDtcService.pick`): primero la entrada de la marca que cubre el año (una con rango gana a una sin rango) y después la genérica. En OBD-I no hay genérico.
- La marca del vehículo sale del `catalogMakeCode` del anuncio; si no hay, de la marca escrita convertida en código (sin tildes, mayúsculas, guiones).
- El año sale del anuncio; si no hay, del Registro.
- Corte OBD-I/OBD-II: `motoria.inspection.obd.obd2-from-year` (1996). Excepción por marca en `catalog.obd_make_setting`; por ahora se mantiene por SQL, no tiene pantalla.

## D2. Lectura agnóstica del reporte

- Se acepta:
  - PDF con texto (PDFBox: máximo 5 MB y 30 páginas; uno cifrado se rechaza);
  - CSV o TXT (UTF-8 estricto y, si falla, Windows-1252);
  - texto pegado;
  - fotos (JPEG, PNG, WEBP, HEIC, reconocidas por su firma).
- Un PDF sin texto se convierte en imágenes PNG de sus primeras 5 páginas.
- `ObdReportParser` hace una sola pasada por líneas, sin lectores por marca ni por app:
  - código `[PBCU]-?[0-3][ -]?[0-9A-F]{3}`, en minúscula o mayúscula y con límites de palabra;
  - no se toman números de parte (`12345-P0420X`), hexadecimales (`#C0035A`), series (`P03011`) ni URL;
  - sufijo UDS `-00`, `:00` o ` 87`: se guarda el código base de 5 caracteres y el sufijo en `fault_byte`;
  - el estado sale de la palabra más cercana en la línea (activo, confirmado, almacenado, stored, confirmed, current, pendiente, pending, permanente, permanent, historial, history), de una línea «Estado:» siguiente o del encabezado de la sección;
  - sin dato el estado es `UNKNOWN`; cuenta como activo y el taller lo corrige;
  - un código repetido se guarda una vez y queda el estado más grave (activo > permanente > pendiente > historial > sin dato);
  - la descripción del escáner es la celda más larga después del código; si el código es la única celda con texto después, la de antes (columnas en otro orden);
  - VIN de 17 caracteres válidos (gana el que tiene etiqueta);
  - odómetro con etiqueta, convirtiendo millas a km;
  - OBD-I solo si el vehículo es OBD-I, y solo números que siguen a una etiqueta («código 21») o números del catálogo de la marca al inicio de una línea o celda. Se descartan las unidades (V, km, mi, rpm, kPa, psi, %, °).
- **IA como respaldo**:
  - fotos y PDF escaneados siempre van a la IA; un texto también va si las reglas no encuentran códigos (`motoria.inspection.obd.ai-fallback`);
  - usa el `LlmPort` existente con el caso `OBD_REPORT_READING` y el prompt `obd-report-reading-v1`, que trata el reporte como dato y responde un JSON;
  - el resultado pasa por las mismas validaciones (`ObdReading.withAi`): formato del código, OBD-I solo con protocolo OBD-I, estado conocido o `UNKNOWN`, VIN válido y km positivo;
  - cada código lleva su origen `RULES`, `AI` o `MANUAL`;
  - con el proveedor `stub` (por defecto) una imagen devuelve una lectura de muestra (P0301 activo y P0420 pendiente) y un texto no devuelve códigos;
  - nunca se llama a un host externo en pruebas ni en demo.

## D3. Vista previa y confirmación

- `preview` no guarda nada.
- `confirm` lee el archivo otra vez (solo reglas, para VIN y km). Después:
  - guarda la evidencia en `generated/inspection-obd/{inspección}/{reporte}.{ext}` (S3 privado), con SHA-256;
  - registra `inspection.obd_report`;
  - reemplaza los códigos de la inspección con los confirmados.
- Una lista vacía exige `noCodes = true`.
- Alertas en la vista previa:
  - el VIN del reporte frente al del Registro (o al observado);
  - el km del reporte frente al de la inspección o del anuncio, con tolerancia de 1000 km configurable.

## D4. Gravedad

`DtcSeverityPolicy` decide en este orden:

1. la gravedad del catálogo;
2. en OBD-II, las reglas por prefijo:
   - B00xx: crítica;
   - P030x y P031[0-2]: alta;
   - C0xxx: alta;
   - U0xxx: media;
   - P01[3-7]x y P04xx: media;
3. un código del fabricante sin catálogo: media («Código del fabricante sin descripción»);
4. el valor por defecto configurable (media).

Después se aplica el estado: un código pendiente queda como mucho en baja y uno en historial queda informativo.

## D5. Captura manual

El taller sigue escribiendo códigos. Cada uno se valida con el formato y se resuelve contra el catálogo de la marca.

- Elige el estado (activo por defecto).
- Un código que ya vino de un reporte conserva su origen, su byte de falla y su reporte.

## D6. Semáforo y sello (coherente con V80)

En V80 el rojo significa «suspende el sello». Por eso:

| Situación del código | Resultado |
|---|---|
| Activo y de gravedad crítica (umbral `motoria.inspection.obd.seal-critical-min-severity`, por defecto `CRITICAL`) | Rojo. Entra a `mechanicalCritical` de la última inspección PARTNER como `OBD_<código>` y suspende el sello con el motivo existente `MECHANICAL_RISK` |
| Activo de gravedad alta, media o baja | Observación ámbar (`OBD_<código>`); no suspende |
| Pendiente, historial o informativo | Solo informativo; no cambia el tono |

- **Decisión sobre la gravedad alta**: es ámbar y no rojo, para no suspender el sello por un fallo de encendido sin diagnóstico del taller. El dueño puede bajar el umbral a `HIGH` por configuración.
- El nivel de certificación (`obd-max-active-for-certified`) cuenta solo los códigos activos, permanentes o sin dato.

## D7. Informe OBD impreso

`GET /inspections/{id}/obd-report.pdf` usa el mismo acceso que `report.pdf`: público con certificado vigente; el vendedor y el backoffice siempre.

- **Versión pública**: sin placa ni VIN, como el informe al comprador.
- **Vendedor y backoffice**: con placa, VIN y notas del analista.
- **Contenido**:
  - encabezado en petróleo con acento lima;
  - vehículo, fecha, taller, km y protocolo;
  - tabla de códigos con gravedad en color y texto;
  - resumen por gravedad de los códigos activos;
  - fuentes de las descripciones.
- Un código sin catálogo muestra la descripción del escáner marcada «(del escáner)». Un código leído con IA lo dice.
- Cierra con el aviso «Las descripciones son orientativas; el diagnóstico final corresponde al taller.».
- `PdfWriter` es el escritor común con el informe de inspección.

## D8. Backoffice

- `GET /admin/catalog/dtc-codes` (búsqueda, marca `-` = solo genéricos, protocolo, fuente, activos) y `/sources`: BACKOFFICE y ADMIN.
- `POST /import` y `PUT /{id}`: solo ADMIN.
- La importación es todo o nada, con detalles «row N: problema». Si se reemplaza una fuente, primero se desactivan sus códigos activos; los que vuelven en la carga se actualizan y reactivan.
- El archivo original del reporte se ve con un enlace temporal (`/backoffice/inspections/{id}/obd-report/file`).

## D9. Fuera de alcance

- Lectura directa del adaptador OBD (Bluetooth o USB).
- Datos en vivo (PID).
- Nivel de modelo.
- Descripciones oficiales SAE o ISO: son tareas del dueño.
