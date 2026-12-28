# Diseño · add-logos-marcas

## D1. Datos (V89)
`catalog.make` suma `logo_key` (clave en el bucket público), `logo_content_type` (`image/svg+xml`, `image/png` o
`image/webp`), `logo_enabled` (por defecto `false`) y `logo_updated_at`. Restricciones: clave y tipo van juntos, y
`logo_enabled` exige clave. La clave la elige el servidor: `catalog/logos/<código en minúsculas>-<12 hex al azar>.<ext>`;
cada reemplazo usa una clave nueva (ningún navegador ni CDN conserva el logo viejo) y el archivo anterior se borra
del bucket (si falla, queda huérfano y se registra en el log: no rompe nada).

## D2. Almacenamiento
`MediaPort` suma `publishPublicFile`, `publicFileUrl` y `deletePublicFile` (claves validadas como en
`publishPublicImage`); `ObjectStoragePort.deletePublic` borra del bucket público. La URL pública se calcula al leer
(no se guarda), así que cambiar `MOTORIA_MEDIA_PUBLIC_BASE_URL` no deja URLs viejas. Si el almacenamiento no tiene URL
pública configurada, la marca se lista sin logo.

## D3. Validación y saneamiento
`MakeLogoFiles` reconoce el tipo por la firma: PNG (se lee el tamaño antes de decodificar y se vuelve a escribir sin
metadatos, mismos píxeles), WEBP (se revisa la cabecera VP8/VP8L/VP8X y el tamaño) o SVG. `SvgLogoSanitizer`:
- parser sin DOCTYPE ni entidades externas (XXE y «billion laughs» imposibles); el DOCTYPE público simple que
  escriben los editores (sin subconjunto interno) se quita antes de leer;
- lista blanca de elementos de dibujo de SVG; `script`, `foreignObject`, `iframe`, `embed`, `object`, `a`, animaciones
  (`animate`, `set`, …), `feImage` y elementos de otro espacio de nombres (XHTML) ⇒ **rechazo**;
- atributos `on*`, `javascript:`/`vbscript:`, `href` que no sea `#id` (o un PNG/JPEG/WEBP/GIF embebido en `image`),
  `url()` que no sea `url(#id)`, CSS con `@import`, `expression(` o `-moz-binding` ⇒ **rechazo**;
- metadatos, comentarios, instrucciones de proceso y elementos/atributos de editores (Inkscape, Sodipodi, Illustrator,
  RDF) ⇒ se quitan. Formas, colores y textos quedan intactos: el logo no se altera.
Se rechaza en vez de reparar porque el archivo se sirve desde el bucket público y puede abrirse solo.

## D4. Lecturas
`CatalogViewMapper.make(make, publicUrl, admin)`: la vista pública lleva `logoUrl` y `logoType` solo con
`logo_enabled` y nunca dice si hay un logo retirado (`logoEnabled` nulo); la del ADMIN lleva el archivo siempre y el
interruptor. `CatalogQueryService.activeMakes` (caché `catalog-makes`) la usa; cada escritura del logo vacía esa caché.

## D5. API (solo ADMIN)
- `PUT /admin/catalog/makes/{code}/logo` `{fileName, contentBase64}` — sube o reemplaza y deja el logo visible.
- `DELETE /admin/catalog/makes/{code}/logo` — quita el archivo; el portal muestra solo el nombre.
- `PUT /admin/catalog/makes/{code}/logo/enabled` `{enabled}` — muestra o retira sin borrar.
Errores: `CATALOG_LOGO_INVALID` (400) y `CATALOG_LOGO_MISSING` (409). Auditoría: `UPLOAD_MAKE_LOGO`,
`REPLACE_MAKE_LOGO`, `REMOVE_MAKE_LOGO`, `SHOW_MAKE_LOGO`, `HIDE_MAKE_LOGO` en `catalog.change_log`.

## D6. Portal
- Inicio: `homeBrands()` une las marcas con anuncios publicados (`/listings/facets`, `makes`) y las comunes en Costa
  Rica del catálogo; orden por anuncios, luego por lo común en CR y luego por nombre. 12 visibles y «Ver todas las
  marcas». Enlace a `/carros/<marca>` (ruta SEO que lleva a la búsqueda filtrada).
- Tarjetas con fondo blanco fijo y texto petróleo (#132C38) también en modo oscuro: el logo va a su color original.
  La imagen es decorativa (`alt=""`): el nombre ya está en el enlace.
- Filtro «Marca»: cambio aditivo; `useCatalogMakes()` (en caché) aporta el logo de 20 px junto al nombre.
- Pie: aviso de marcas y logotipos bajo la nota legal.
- Sin logos en el código del frontend: todo llega por la API.

## D7. Demo
`deploy/demo/seed/logos/*.svg` (archivos originales de Commons, sin cambios) y `ATTRIBUTION.csv`. `s3-init` los copia
a `motoria-public/demo/logos/` con `image/svg+xml`; el seed asigna la clave solo a marcas cuyo logo nunca tocó un ADMIN
(`logo_updated_at IS NULL`) y solo si la base ya tiene V89. Una prueba del backend pasa todos esos archivos por el
saneador.
