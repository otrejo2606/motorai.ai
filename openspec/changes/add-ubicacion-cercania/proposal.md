# Ubicación del comprador y «carros más cercanos»

Parte de la rama `feat/catalogo-vehiculos`. Pedido: «tucarro tiene una opción de ingresa tu ubicación como Amazon, y
que captura tu ubicación GPS por el Wi-Fi para ubicar los carros más cercanos».

## Why

En Costa Rica un carro a 15 km y otro a 150 km no son la misma compra: el comprador quiere verlo, llevar un mecánico y
volver. Hoy la búsqueda solo filtra por provincia, que es gruesa (Puntarenas va de Monteverde a Puerto Jiménez). Con
un lugar aproximado del comprador y del anuncio se puede ordenar por cercanía, filtrar por radio y mostrar «a ~12 km»,
sin guardar la ubicación exacta de nadie.

## What Changes

- **Datos de referencia** (esquema `geo`): 81 de los 84 cantones con código oficial y un punto aproximado con fuente
  abierta (Wikidata CC0 y GeoNames CC BY 4.0; ver `backend/src/main/resources/geo/ATTRIBUTION.md`). Tabla de
  distritos lista, vacía por falta de datos con licencia clara.
- **Anuncios**: el vendedor elige cantón (y distrito si hay) de la provincia al publicar y al editar (opcional). Se
  guardan el código, el nombre y el punto aproximado del lugar, nunca la dirección ni la posición del vendedor.
- **«Cerca de: Escazú, San José ▾»** en el encabezado: diálogo con «Usar mi ubicación actual» (geolocalización del
  navegador con permiso, explicada antes, una sola vez; se redondea a ~1 km y se resuelve al cantón más cercano) o
  provincia, cantón y distrito a mano. Se guarda en el navegador y, con sesión, en la cuenta (solo cantón y distrito).
  Se puede borrar. Sin servicios de geolocalización por IP.
- **Búsqueda**: orden «Más cercanos», filtro «A menos de 10/25/50/100 km» y «a ~N km» en cada tarjeta y en el panel de
  detalle. Haversine en SQL con caja de límites previa (sin PostGIS). El lugar viaja en la URL como código (`near=102`);
  a la API va el punto del cantón redondeado (`nearLat`, `nearLng`, `radiusKm`). Sin ubicación todo funciona igual.
- **Portada**: fila «Carros cerca de usted» cuando hay ubicación.
- **Aliados**: talleres aliados (certificación) y puntos seguros (citas) ordenados por cercanía cuando hay ubicación.
- **Contexto compartido** `useBuyerLocation()` / `sortByDistance()` en `@motoria/ui` para el futuro marketplace.
- **Privacidad**: página `/ubicacion` con el uso de la ubicación, el lugar guardado y «Borrar mi ubicación»; enlace
  desde el diálogo y desde la página de permisos.

## Impact

- Specs: capacidad nueva `ubicacion-cercania`.
- Código: módulo `geo` (catálogo, ubicación del comprador, REST); puerto `GeoPlacePort`; `GeoPoint` en `common`;
  `ListingPlace`, `SearchOrigin`, `ListingSort.DISTANCE` y SQL de cercanía en `listing`; paquetes `api`, `ui`, `i18n` y
  el portal del cliente.
- Base de datos: **V96** (esquema `geo` y columnas de lugar en `listing.listing`, con índice parcial).
- API nueva: `GET /geo/places`, `GET /geo/nearest?lat&lng`, `GET|PUT|DELETE /me/location`; parámetros nuevos
  `nearLat`, `nearLng`, `radiusKm` y orden `DISTANCE` en `GET /listings/search`; campo `place` en anuncios y resúmenes;
  `cantonCode` y `districtCode` al crear y editar un anuncio.
- Demo: cantón plausible de su provincia para los anuncios del seed.
