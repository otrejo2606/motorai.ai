# Design: ubicación del comprador y cercanía

## D1. Datos de referencia

`geo.canton` (código DTA de 3 dígitos, provincia, nombre y punto) y `geo.district` (5 dígitos). Los puntos vienen de
Wikidata (CC0, leídos de la ficha de Wikimedia Commons) y, donde no había, de una localidad del cantón en GeoNames
(CC BY 4.0, comprobada con el código `admin2`). Faltan Río Cuarto, San Isidro y Puerto Jiménez: no se inventan
coordenadas. Distritos: tabla vacía hasta tener datos con licencia clara; todo el código acepta cantón o distrito.
El catálogo (unas 80 filas) se carga una vez en memoria (`GeoPlaceService`); `GET /geo/places` se cachea un día.

## D2. Precisión y privacidad

- El comprador: el navegador entrega la posición una vez (`getCurrentPosition`, baja precisión, nunca
  `watchPosition`); el portal la redondea a 2 decimales (~1 km) antes de llamar a `/geo/nearest`, que también la
  redondea. Se guarda el lugar resultante (cantón o distrito con su punto público), no la posición.
- En la cuenta (`geo.buyer_location`) solo cantón y distrito. Al iniciar sesión, el lugar del navegador manda; si el
  navegador no tiene, se adopta el de la cuenta. «Borrar» borra los dos.
- El anuncio guarda el punto del cantón o distrito (`approx_latitude/longitude`), nunca la dirección del vendedor.
- No hay geolocalización por IP ni seguimiento en segundo plano.

## D3. Búsqueda

`SearchOrigin(point, radiusKm)` en `ListingFilter` (clave de la cache de facetas: el punto se redondea para que
compartan entrada). Radios permitidos: 10, 25, 50 y 100 km.

- Radio: `approx_latitude BETWEEN … AND approx_longitude BETWEEN …` (caja de límites, índice parcial
  `ix_listing_published_place`) y luego haversine `<= :originRadiusKm`. Se aplica a resultados y a todas las facetas.
- Orden `DISTANCE`: haversine ascendente, anuncios sin lugar al final (`NULLS LAST`), desempate por id. Sin punto cae
  a la relevancia.
- Radio de la Tierra 6371.0088 km (radio medio IUGG), igual en Java, SQL y TypeScript.

La URL lleva `near=<código>` (nunca coordenadas) y `radiusKm`, solo cuando hay orden por cercanía o radio. El portal
traduce el código al punto del cantón con `/geo/places`. Si el comprador cambia su ubicación mientras mira una búsqueda
por cercanía, `near` la sigue. Las búsquedas guardadas incluyen `nearLat`/`nearLng` del cantón.

## D4. Distancia mostrada

«a ~N km» se calcula en el navegador entre el punto del comprador y el del anuncio, redondeado al km («a menos de
1 km» por debajo). Es distancia en línea recta entre puntos de referencia: se presenta como aproximada.

## D5. Contexto para otros módulos

`BuyerLocationProvider` / `useBuyerLocation()` en `@motoria/ui` expone `location`, `code`, `signedIn`, `setLocation`
y `clearLocation`; `sortByDistance(items, origin, pointOf)` y `roundedDistanceKm` sirven para talleres, puntos seguros
y, más adelante, tiendas del marketplace de accesorios. Sin proveedor el contexto devuelve «sin ubicación».

## D6. Vendedor

El paso de datos declarados del asistente de venta y la edición muestran cantón (opcional) y distrito si hay. Un
cantón de otra provincia se rechaza (`LISTING_PLACE_PROVINCE_MISMATCH`); uno desconocido, `LISTING_PLACE_UNKNOWN`. Si
la edición no manda cantón se conserva el que había mientras la provincia no cambie. No hay llave foránea entre
`listing` y `geo` (los módulos se hablan por puertos): el servicio valida.
