# Design: catálogo canónico de vehículos

## Context

Motoria guarda la marca y el modelo de cada anuncio como texto (`listing.listing.brand` y `model`), copiado de Credid o escrito por el vendedor, y no conoce la versión. La búsqueda arma las facetas de marca y modelo con ese texto y el precio justo de F3 compara por ese texto. OMNIA (V2250 y V2251, `VehicleCatalogCodes`) y el broker NEXUS ya tienen un catálogo canónico con datos de NHTSA vPIC. Este change lo trae a Motoria sin cambiar sus códigos.

## D1. Misma fuente y mismos códigos que OMNIA y NEXUS

- Fuente decidida por el dueño: NHTSA vPIC (dominio público, descarga del 2026-11-21), país del fabricante en ISO 3166-1 alfa-2.
- Códigos canónicos idénticos: marca `TOYOTA`, modelo `TOYOTA.COROLLA`, versión `TOYOTA.COROLLA.2024.LE-1-8L-CVT`. Un cambio de nombre nunca cambia el código.
- La normalización vive solo en Java: `catalog/domain/VehicleCatalogCodes.java` es una copia de la de OMNIA (mayúsculas, sin acentos, tramos de otros caracteres a un guion, sin guiones en los extremos, letras especiales `ß`, `Æ`, `Ł`, `Ø`). Sus pruebas son las de `VehicleCatalogCodesTest` de OMNIA, con los nombres no ASCII armados desde puntos de código para no escribir escapes. El portal tiene `catalogSlug` en `@motoria/api` con la misma regla, solo para la vista.
- Tipos de vehículo con los códigos de OMNIA: `AUTOMOVIL`, `MOTOCICLETA`, `CAMION`, `AUTOBUS`, `ESPECIAL`. Es una excepción consciente a la regla de enumeraciones en inglés de `config.yaml`: son datos compartidos con OMNIA y NEXUS, y cambiarlos rompería la igualdad de códigos. La UI los traduce. El resto de las enumeraciones nuevas sí van en inglés (`NHTSA_VPIC`, `MOTORIA`, `PENDING`, `APPROVED`, `MAPPED`, `REJECTED`, `REGISTRY`, `SELLER`). Las listas cerradas de versión (`fuel_type`, `drive_type`, `transmission`) copian los valores de OMNIA (`GASOLINA`, `AUTOMATICA`, etc.) por la misma razón.

## D2. Esquema `catalog` y migración V41

- Esquema propio `catalog` (un esquema por módulo). Tablas `manufacturer`, `wmi`, `make`, `model`, `version` y `sync_run` con las columnas de OMNIA, más `pending` y `pending_listing` (D5).
- Convenciones de Motoria: `created_at`, `created_by`, `updated_at`, `updated_by` `NOT NULL`; CHECKs con sufijo `_ck`; sin RLS ni GRANT; FKs solo dentro de `catalog`; nada se borra (`active`).
- `source` admite `NHTSA_VPIC` y `MOTORIA` (lo que carga el `ADMIN` o se aprueba desde pendientes).
- Columnas nulas en `listing.listing` (`catalog_make_code` 40, `catalog_model_code` 120, `catalog_version_code` 160) y en `ai.reference_price` (`catalog_model_code`, `catalog_version_code`), sin FK entre esquemas. Los anuncios existentes quedan con nulos hasta el job o la próxima edición.
- Índices de las consultas reales: modelos por marca y nombre en minúsculas, versiones por modelo y año, bandeja por estado, uso por anuncio, anuncios publicados y vendidos por código, anuncios sin código para el job y precios de referencia por modelo. Las búsquedas de marca y modelo con respaldo por texto usan `coalesce` (D6) y no aprovechan el índice por código; con el volumen de MVP es aceptable y queda dicho en el comentario de V41.
- Sin `UPDATE` ni `DELETE` de datos existentes. ASCII puro.

## D3. Carga en V42 y ASCII con `chr()`

- La carga va en una migración aparte, V42, para que V41 quede legible y la prueba de convención pueda revisar cada una por separado.
- Mismo contenido que V2251 de OMNIA: 76 fabricantes, 801 WMI, 138 marcas y los modelos agrupados por marca y tipo (4847), ninguna versión. `created_by` y `updated_by` = `'system'`, como las demás siembras de Motoria. Cada `INSERT` termina en `ON CONFLICT (clave) DO NOTHING`.
- Los pocos textos con acento (por ejemplo «México» y «VEHÍCULOS») se escriben con concatenación de `chr(n)`, sin barras invertidas ni `U&''`. Se eligió `chr()` sobre transliterar para no cambiar los nombres respecto de OMNIA.

## D4. Puerto y emparejamiento del anuncio

- `common/port/CatalogPort` (adaptador `catalog/service/CatalogMatcher`): `match` empareja textos, `checkSelection` valida una elección del vendedor o del `ADMIN`, `describe` da nombres de códigos y `activeMakes`, `activeModels`, `activeVersions` alimentan las facetas.
- Nivel por nivel: el texto de marca da un código de marca; el de modelo, un modelo de esa marca; el estilo del registro, una versión de ese modelo vendida en el año. Si un nivel no está en el catálogo se busca entre los nombres ya aprobados o asociados (alias); si tampoco, se registra como pendiente con el anuncio como uso y los niveles de abajo no se emparejan.
- Momentos: al crear el anuncio y al editarlo sin código de modelo (`ListingPersistenceService`), al verificar el vehículo antes de publicar (`ListingPublicationGuard`) y en el job por lotes `ListingCatalogMatchJob` (cada 6 h por defecto, lotes de 200, una transacción nueva por lote).
- **Nunca bloquea:** `ListingCatalogService.applyRegistry` atrapa cualquier error del catálogo y lo registra en el log; el anuncio se guarda y se publica igual.
- La elección del vendedor (`PUT /listings/{id}/catalog`) solo se acepta en borradores del dueño y se valida con `checkSelection`; un nivel escrito como texto se registra como pendiente con origen `SELLER`.
- Una decisión del `ADMIN` sobre un pendiente no reescribe los anuncios en el momento: el job o la próxima edición los toman (no hay `UPDATE` masivo).

## D5. Bandeja de pendientes

- `catalog.pending`: una fila por nivel y código propuesto, con el texto original, el padre (marca de un modelo, modelo de una versión), el año, el origen, una sugerencia (la marca que apunta el WMI del VIN), el estado y quién y cuándo decidió.
- `catalog.pending_listing`: una fila por anuncio que usa el nombre; su cuenta es el uso que ve el `ADMIN`.
- Decisiones: `APPROVED` crea la entrada con fuente `MOTORIA` y guarda su código; `MAPPED` la asocia a un código existente del mismo nivel y queda como alias; `REJECTED` la cierra. Una fila ya decidida no se vuelve a decidir (`CATALOG_PENDING_DECIDED`).

## D6. Búsqueda con códigos y respaldo por texto

- Parámetros nuevos `make`, `modelCode` y `version` (códigos). Los parámetros `brand` y `model` de hoy siguen funcionando: el portal los convierte al slug y el backend los compara con la misma clave.
- Clave de marca: `coalesce(l.catalog_make_code, slug(l.brand))`; clave de modelo: `coalesce(l.catalog_model_code, clave de marca || '.' || slug(l.model))`. El slug SQL es `translate` de las letras acentuadas más `regexp_replace` de los tramos no alfanuméricos, con las letras pasadas como parámetros con nombre (`:slugFrom`, `:slugTo`), así el archivo Java no tiene caracteres no ASCII ni escapes. La versión filtra solo por código.
- Facetas: marca, modelo y versión se listan desde el catálogo activo, con la cuenta de anuncios (0 si no hay). Cada grupo se cuenta con todos los filtros menos el suyo (regla de master); la marca excluye además modelo y versión, y el modelo excluye la versión, porque son dependientes.
- SQL nativo solo con fragmentos fijos y parámetros con nombre.

## D7. Precio justo y precios de referencia

- `MarketQuery` y `MarketListing` llevan el código de modelo (y de versión el anuncio). Los comparables con código en ambos lados se comparan por código; si falta en alguno, por texto como hasta hoy.
- Precios de referencia: el `ADMIN` puede elegir marca, modelo y versión del catálogo; se guardan los códigos y el texto. `FairPriceService` busca por código de modelo o por texto y prefiere los de la misma versión cuando el anuncio la tiene.
- La constante `ComparableRules.VERSION` sigue en `comparables-v1`: la regla es la misma, solo cambia la clave de igualdad. Si el dueño quiere distinguir las inferencias registradas antes y después, se sube a `comparables-v2` (puerta 0.7).

## D8. API, caché y roles

- `GET /catalog/makes`, `/catalog/makes/{make}/models`, `/catalog/models/{model}/versions?year=`, `/catalog/vin/{vin}?make=`: `@PermitAll`, con caché Caffeine (`catalog-makes`, `catalog-models`, `catalog-versions`, TTL `MOTORIA_CATALOG_CACHE_TTL`, 10 min por defecto) que cada escritura del `ADMIN` vacía.
- `/admin/catalog/...`: solo `ADMIN` (listas con inactivos, alta, cambio de nombre, activar o desactivar, importación CSV, bandeja y decisión).
- `PUT /listings/{id}/catalog`: `SELLER`, `DEALER` o `ADMIN`, dueño del borrador.
- `VpicCatalogSourcePort` con el adaptador vacío `NoVpicCatalogSource`: la actualización periódica desde vPIC queda preparada, sin implementar (puerta 0.3). `sync_run` existe para cuando se implemente; no tiene entidad todavía.

## D9. WMI desde el VIN

- `CatalogWmiService` lee las posiciones 1 a 3 del VIN, o 1 a 3 más 12 a 14 para fabricantes de bajo volumen, y devuelve el fabricante, el país, el tipo y las marcas del fabricante; valida el dígito de control cuando aplica.
- Solo sugiere y avisa: el portal ofrece las marcas cuando no hay una elegida y muestra un aviso si la elegida no es del fabricante. En el emparejamiento, si la marca no casa y el WMI apunta a una sola marca, esa marca queda como sugerencia del pendiente. Nunca bloquea.

## D10. Importación CSV

- Encabezado fijo `model_code,name,year_from,year_to,body_type,fuel_type,displacement_cc,drive_type,transmission,doors`, UTF-8, comillas dobles opcionales, máximo 5000 líneas.
- Cada línea se valida con las mismas reglas que el alta manual (`CatalogVersionRules`); las líneas con errores se informan (línea, campo, código, mensaje) y las demás se cargan; las versiones que ya existen se omiten. Modo de revisión sin cargar (`dryRun`).

## D11. Frontend

- Portal, paso de datos declarados: tarjeta `CatalogChoiceCard` después de los datos del vehículo, solo en borradores ya guardados. Listas dependientes con «No está en la lista», versión filtrada por el año, preselección de lo que casó con el registro, sugerencia y aviso del VIN. Respeta el orden del flujo (placa, datos declarados, fotos, Credid).
- Búsqueda: filtros de marca, modelo y versión dependientes, con 0 visibles; chips activos por código; URLs viejas convertidas.
- Backoffice: `/catalog` y `/catalog/pending` solo para `ADMIN`; selección del catálogo en precios de referencia.
- i18n con paridad es/en y guardas de tipos en `i18nCoverage.ts` para tipos de vehículo, fuentes, niveles, estados, orígenes, decisiones, listas cerradas de versión y errores del CSV.

## D12. Brechas de Costa Rica y riesgos

- vPIC no trae varias marcas y modelos comunes en Costa Rica ni versiones (lista en proposal.md). No se inventan datos: el `ADMIN` las completa con el backoffice, el CSV y la bandeja (puertas 0.1 y 0.2). Mientras tanto esos anuncios siguen con su texto y se encuentran por el respaldo de D6.
- El respaldo por slug depende de que el texto del anuncio se parezca al nombre del catálogo; los alias de `MAPPED` cubren las diferencias.
- Pruebas `@QuarkusTest` de REST pueden necesitar mocks adicionales que solo el CI revela.

## D13. Carga de Costa Rica y normalización ISO (V70)

Cierra la puerta 0.1 con la migración `V70__catalogo_mercado_cr.sql`, con `source = 'MOTORIA'`, idempotente y en ASCII puro como V42.

- **Qué se midió.** Las brechas salen de 10 243 anuncios publicados en crautos.com en diciembre de 2026. Antes de V70, el 65 % de esos anuncios tenía un modelo del catálogo; después, el 95 %. De los anuncios no se copió ningún dato: los nombres son los comerciales de cada marca.
- **Fabricantes.** Se agregan 41 fabricantes (grupos) con su país ISO 3166-1 alfa-2. Las 30 marcas que V42 dejó sin fabricante reciben uno, solo si siguen en NULL; por ejemplo, Daihatsu va a Toyota, Opel a Stellantis, Zeekr a Geely y Rolls-Royce a BMW. Ya no quedan marcas sin país.
- **Marcas y modelos.** Se agregan 36 marcas: las chinas (Geely, Chery, Omoda, Jaecoo, Jetour, Changan, MG, Maxus, Haval, Great Wall, Tank, JAC, BAIC, Foton, DFSK, JMC, FAW, Kaiyi, Soueast, XPeng, GAC, Aion, Neta, Xiaomi), SsangYong y KGM, Citroën, Iveco, buses (Higer, Yutong) y marcas históricas (Geo, Oldsmobile, Scion, Samsung). Se agregan también 349 modelos de mercados fuera de Estados Unidos.
  - Pickups y furgonetas son AUTOMOVIL, el mismo criterio de vPIC para Frontier, Ranger o Sprinter.
  - Los camiones de carga son CAMION y los buses, AUTOBUS.
  - Seat y Skoda no se cargaron porque no aparecen en el mercado medido.
- **Alias.** Se cargan 107 grafías de Costa Rica como alias MAPPED, iguales a una decisión de un `ADMIN`. Ejemplos: «Prado» lleva a Land Cruiser Prado, «Dmax» a D-Max, «Morning» a Picanto, «C200» a C-Class, «Ssang Yong» a SsangYong y «Donfeng (ZNA)» a Dongfeng.
  - Un nombre que estaba pendiente se resuelve; una decisión previa del `ADMIN` no se toca.
  - Los pendientes cuyo código ya existe en el catálogo quedan APPROVED.
- **País del WMI.** La columna nueva `catalog.wmi.country_code` guarda el país del WMI según ISO 3780, que lo asigna por sus dos primeros caracteres (asignación de SAE).
  - `country_name` se conserva tal como lo publica vPIC, pero es el país de la dirección del fabricante, no el del WMI. Por ejemplo, vPIC pone «US» en WDD (Alemania) y en 9BW (Brasil).
  - Los rangos dudosos (KF a KK, RS a R0 y AJ a A0) quedan en NULL: 5 de 801 WMI. No se inventa un país.
  - La sugerencia por VIN devuelve el campo nuevo como `countryCode`.
- **Fuera de V70.** No se cargan versiones (puerta 0.2), ni WMI de las marcas chinas sin una fuente verificable, ni marcas de motos del mercado local.
