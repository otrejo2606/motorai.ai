# Catálogo canónico de vehículos: marca, modelo y versión

Agrega a Motoria el catálogo canónico de marcas, modelos y versiones que ya existe en OMNIA (V2250 y V2251) y en el broker NEXUS, con **los mismos códigos** (marca `TOYOTA`, modelo `TOYOTA.COROLLA`, versión `TOYOTA.COROLLA.2024.LE-1-8L-CVT`) y los datos públicos de NHTSA vPIC descargados el 2026-11-21. Toca las capacidades `publicacion-anuncios` (venta y búsqueda), `vehiculo-registro` (lo que llega de Credid y el VIN) y `comparador-ia` (precio justo de F3) de `define-plataforma-motoria`, y crea la capacidad nueva `catalogo-vehiculos`. Parte de `origin/feat/comparador-precio` `566587a` (F3, aún sin mergear), rama `feat/catalogo-vehiculos`; migraciones V41 y V42 del rango F3 (V40 a V59).

## Why

Hoy la búsqueda arma marca y modelo desde las facetas de los anuncios publicados, con el texto libre que viene de Credid o del vendedor: «Toyota», «TOYOTA» y «Toyota Motor» son marcas distintas, no hay versión y el comprador solo ve las marcas que tienen anuncios. El precio justo de F3 compara por ese mismo texto. El dueño pidió listas de valores dependientes (marca, luego modelo, luego versión) a partir del catálogo que ya construyó para OMNIA y NEXUS, para que los tres productos hablen los mismos códigos.

## What Changes

- **Esquema `catalog` (V41):** tablas `manufacturer`, `wmi`, `make`, `model`, `version` y `sync_run` iguales a las de OMNIA, con las convenciones de Motoria (auditoría `NOT NULL`, CHECKs `_ck`, sin RLS ni GRANT, FKs solo dentro del esquema, nada se borra: `active`). Fuente `NHTSA_VPIC` o `MOTORIA`. Bandeja `pending` de nombres que no casan (estados `PENDING`, `APPROVED`, `MAPPED`, `REJECTED`, origen `REGISTRY` o `SELLER`, quién y cuándo decidió) y `pending_listing` con el uso por anuncio. Columnas nulas `catalog_make_code`, `catalog_model_code` y `catalog_version_code` en `listing.listing` y `catalog_model_code`, `catalog_version_code` en `ai.reference_price`, sin FK entre esquemas.
- **Carga (V42):** el mismo contenido de V2251 de OMNIA (76 fabricantes, 801 WMI, 138 marcas, 4847 nombres de modelo que dan 4845 códigos, ninguna versión), en ASCII puro: los textos con acento se escriben con `chr(n)`.
- **Normalización en Java:** `VehicleCatalogCodes.slug` idéntico al de OMNIA, con sus pruebas copiadas. No hay función SQL.
- **Puerto `CatalogPort`** en `common/port`: emparejar textos con el catálogo, validar una elección, describir códigos y listar entradas activas para las facetas.
- **Emparejamiento del anuncio:** al crear, al editar, al verificar el vehículo antes de publicar y en un job por lotes para los anuncios existentes. Si el texto casa, se asignan los códigos; si no, el nombre va a pendientes. **Nunca bloquea** guardar ni publicar.
- **Venta (portal):** en el paso de datos declarados, marca, modelo y versión como listas dependientes; versión opcional y filtrada por el año; lo que trae Credid llega preseleccionado si casa; «No está en la lista» deja el texto, que va a pendientes. Sugerencia y aviso de consistencia de la marca a partir del VIN (WMI).
- **Búsqueda:** marca, modelo y versión dependientes desde el catálogo (aparecen con 0), con la regla de facetas de master. El filtro usa el código cuando el anuncio lo tiene y el slug del texto cuando no; los parámetros `brand` y `model` de hoy siguen funcionando.
- **Precio justo (F3):** comparables y precios de referencia por código de modelo (y versión cuando existe), con respaldo por texto; el `ADMIN` elige el modelo y la versión del catálogo al cargar un precio de referencia.
- **Backoffice (`ADMIN`):** mantenimiento de marcas, modelos y versiones (alta, cambio de nombre sin cambiar el código, desactivar o reactivar), importación de versiones por CSV con validación e informe por línea, y bandeja de pendientes (aprobar, asociar, rechazar) con el uso. Lecturas públicas con caché; escrituras solo `ADMIN`. Puerto `VpicCatalogSourcePort` preparado para una actualización desde vPIC, **sin implementar**.
- **i18n** español e inglés con paridad y guardas de tipos en `i18nCoverage.ts`. Los nombres de marca y modelo no se traducen.

## Brechas conocidas de Costa Rica (no se inventan datos)

vPIC es del mercado de EE. UU. Faltan modelos como Hilux, Fortuner, Land Cruiser Prado, Rush, Yaris Cross, Creta, Picanto, Jimny, D-Max y Navara; faltan marcas como Chery, Geely, Great Wall/Haval, Changan, DFSK, BAIC, MG, SsangYong, Jetour, Foton, Seat, Skoda y Citroen; BYD, Peugeot, Renault, Dongfeng y Mahindra traen muy pocos modelos; no hay versiones. Este change no las rellena: se resuelven con el mantenimiento del `ADMIN`, la importación CSV y la bandeja de pendientes (puertas 0.1 a 0.4 de tasks.md).

## Impact

- Backend: módulo nuevo `catalog`; cambios en `listing` (entidad, búsqueda, facetas, servicios de persistencia y publicación, recurso REST), `ai` (precios de referencia, comparables, precio justo) y `common/port`.
- Base de datos: V41 (esquema y columnas) y V42 (carga). Sin `UPDATE` de datos existentes.
- Frontend: `@motoria/api` (`catalog.ts`, tipos), portal (venta y búsqueda), backoffice (dos páginas y el formulario de precios de referencia), i18n.
- Gateway: rutas `/catalog` (públicas) y `/admin/catalog` (`ADMIN`) por publicar en APISIX (puerta 0.6).
- Por verificar: V42 tiene las mismas filas que V2251 de OMNIA (76, 801, 138 y 221 grupos de modelos por marca y tipo, contados al leer); que el contenido sea idéntico valor por valor y que Flyway lo cargue lo confirma el CI.
