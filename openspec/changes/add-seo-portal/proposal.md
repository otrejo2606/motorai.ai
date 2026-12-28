# SEO del portal (add-seo-portal)

## Por qué

El dueño decidió arrancar sin pauta: el tráfico inicial debe venir de Google (búsquedas como «Toyota Hilux usado Costa
Rica» o «carros usados Heredia»). El portal es una SPA: sin JavaScript no hay título, descripción ni contenido, y no
había sitemap, robots.txt, datos estructurados ni páginas por marca, modelo o provincia.

## Qué cambia

- **Páginas para buscadores** (`/api/seo/...`): nginx manda a los robots de búsqueda (Googlebot, Bingbot, Applebot,
  DuckDuckBot, Yandex...) a HTML del backend con los mismos datos públicos que ve la gente:
  - anuncio publicado (`/listings/{id}`): título, precio, ficha, descripción, fotos, datos estructurados `Car` con
    `Offer` y migas de pan;
  - páginas por marca (`/carros/toyota`), modelo (`/carros/toyota/hilux`), provincia (`/carros/provincia/heredia`) y el
    índice `/carros`, con `ItemList` y migas de pan. Usan las mismas claves de marca y modelo que la búsqueda pública;
  - una página sin anuncios publicados responde 404 con `noindex`.
- **`/sitemap.xml`** (portada, `/carros`, marcas, modelos, provincias y hasta 45 000 anuncios con `lastmod`) y
  **`/robots.txt`** (bloquea la API y las áreas privadas).
- **Portal**: título, descripción y URL canónica por página (portada, búsqueda, anuncio), `noindex` en áreas privadas,
  datos estructurados del sitio (`Organization`, `WebSite` con `SearchAction`) y rutas `/carros/...` que llevan a la
  búsqueda con el mismo filtro. Enlaces por provincia en el pie.
- **Cabeceras**: el filtro global de seguridad ya no agrega una segunda CSP cuando el recurso trae la suya (la
  intersección bloqueaba estilos y fotos de estas páginas).

## Fuera de alcance

- Renderizado del lado del servidor de toda la SPA.
- Contenido editorial (blog, guías de compra).
- URLs con texto en los anuncios (`/listings/{id}` se mantiene por los enlaces ya compartidos).
