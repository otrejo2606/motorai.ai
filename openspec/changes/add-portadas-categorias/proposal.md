# Portadas por categoría

## Why

El dueño pidió (2026-12) una portada que atraiga a cada tipo de comprador: motos, comerciales, eléctricos,
cuadraciclos, casas rodantes y SUV 4x4, con un look agresivo y fotos reales (rechazó las ilustraciones). Se descartaron
los subdominios (`motos.motoriacr.com`): las portadas viven en carpetas del mismo sitio (`/motos`, `/comerciales`…),
así comparten sesión, SEO y analítica. Implementa la vitrina de búsqueda del portal cliente (capacidad «Búsqueda y
publicación» del roadmap de define-plataforma-motoria).

## What Changes

- Portal: rutas `/motos`, `/comerciales`, `/electricos`, `/cuadraciclos`, `/casas-rodantes` y `/suv-4x4`. Antes
  `/motos`, `/cuadraciclos` y `/casas-rodantes` redirigían a `/search`; ahora abren su portada.
- Cada portada: hero de foto con titular en mayúsculas (segunda línea en lima), buscador propio (tipo, un filtro propio
  de la categoría y precio máximo), atajos, cifras de `GET /listings/facets`, accesos por subtipo con conteo,
  «recién publicados» de `GET /listings`, venta cruzada (verificar, financiamiento, llantas, 4x4, polarizado) y
  «Explore otras categorías» con las demás portadas y `/gama-alta`.
- Todo enlace lleva a `/search` con filtros que ya existen en el API: `category`, `bodyType`, `fuel`, `drivetrain`,
  `minDisplacement`, `minCargoCapacityKg`, `minSeats`, `cargoBodyType`, `make`, `maxPrice`, `taxPaid`,
  `certification`. No hay cambios de backend.
- Menú «Comprar» y tarjetas del inicio llevan a las portadas; migas «Inicio › Comprar › Motos»; título, descripción,
  canónica y JSON-LD `CollectionPage` por portada.
- `/gama-alta` usa la foto de su tarjeta cuando no hay foto de un anuncio.
- Siete fotos de Wikimedia Commons (CC BY-SA 4.0 y CC0) en `public/categorias`, con crédito visible y
  `ATTRIBUTION.md`.

## Impact

- Frontend: portal cliente (rutas, inicio, migas, gama alta), i18n es/en.
- Backend: sin cambios. El sitemap y las páginas para robots del backend siguen cubriendo solo `/motos`,
  `/cuadraciclos` y `/casas-rodantes` (con anuncios); `/comerciales`, `/electricos` y `/suv-4x4` las indexa el buscador
  ejecutando la SPA. Pendiente: agregarlas al sitemap.
- Sin costos nuevos. Fotos de terceros con licencia libre: en producción conviene reemplazarlas por fotos propias.
