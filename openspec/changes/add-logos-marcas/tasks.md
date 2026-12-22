# Tareas · add-logos-marcas

- [x] V89: logo de la marca en `catalog.make` (clave, tipo, interruptor, fecha) con restricciones
- [x] `MediaPort` / `ObjectStoragePort`: publicar, URL y borrar en el bucket público
- [x] `MakeLogoFiles` y `SvgLogoSanitizer` (tipo por firma, ≤ 200 KB, ≤ 2048 px, SVG saneado o rechazado)
- [x] `CatalogMakeLogoService` y endpoints ADMIN (subir/reemplazar, quitar, mostrar/retirar) con auditoría y caché
- [x] Catálogo público con `logoUrl` solo si el logo está activo
- [x] Backoffice: columna «Logo» en el catálogo de marcas (miniatura, subir/reemplazar/quitar, interruptor)
- [x] Portal: «Buscar por marca» en el inicio, logo de 20 px en el filtro «Marca» y aviso en el pie
- [x] i18n es/en (usted) y códigos de error
- [x] Demo: 20 logos de Wikimedia Commons con `ATTRIBUTION.csv`, `s3-init` y seed
- [x] Pruebas backend (saneador, servicio, recurso) y vitest
