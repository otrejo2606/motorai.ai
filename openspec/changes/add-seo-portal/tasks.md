# Tareas: add-seo-portal

## 1. Backend
- [x] 1.1 Puerto `ListingSeoPort` y adaptador en `listing` con las claves de marca y modelo de la búsqueda
- [x] 1.2 `SeoPageService`: anuncio, `/carros`, marca, modelo, provincia, 404 con `noindex`, JSON-LD escapado
- [x] 1.3 `/seo/sitemap.xml` y `/seo/robots.txt`
- [x] 1.4 El filtro de cabeceras respeta la CSP del recurso
- [x] 1.5 Pruebas: `SeoPageServiceTest`, `SeoResourceTest`

## 2. Portal y nginx
- [x] 2.1 nginx: robots de búsqueda a `/api/seo`, vistas previas sociales a `/api/share`, `robots.txt` y `sitemap.xml`
- [x] 2.2 Título, descripción, canónica y `noindex` por página; datos estructurados del sitio en `index.html`
- [x] 2.3 Rutas `/carros/...` hacia la búsqueda filtrada y enlaces por provincia en el pie
- [x] 2.4 Pruebas: `seo.test.ts`

## 3. Puertas del dueño
- [ ] 3.1 Dominio definitivo en `MOTORIA_PORTAL_BASE_URL` (las URLs del sitemap y las canónicas salen de ahí)
- [ ] 3.2 Alta del sitio y del sitemap en Google Search Console y Bing Webmaster Tools
