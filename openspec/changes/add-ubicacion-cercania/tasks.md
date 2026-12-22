# Tareas · add-ubicacion-cercania

- [x] V96: esquema `geo` (`canton` con 81 cantones, `district`, `buyer_location`), columnas de lugar en `listing.listing` con CHECK e índice parcial
- [x] Datos: `costa-rica-cantones.csv` con fuente por fila y `ATTRIBUTION.md` (Wikidata CC0, GeoNames CC BY 4.0)
- [x] Dominio: `GeoPoint` (haversine, caja de límites, redondeo), `GeoCatalog` (más cercano, búsqueda por código), `ListingPlace`, `SearchOrigin`
- [x] Servicios y REST: `/geo/places`, `/geo/nearest`, `/me/location`; lugar al crear y editar anuncios
- [x] Búsqueda: `nearLat`, `nearLng`, `radiusKm`, orden `DISTANCE`; `place` en las respuestas
- [x] Portal: «Cerca de» en el encabezado, diálogo con ubicación del navegador y elección manual, «Más cercanos», radio, «a ~N km» en tarjetas y panel, fila de la portada, cantón en el asistente de venta, talleres y puntos seguros por cercanía, página `/ubicacion`
- [x] Contexto compartido `useBuyerLocation()` y `sortByDistance()` para el marketplace
- [x] i18n es/en
- [x] Seed del demo: cantón plausible para los anuncios de ejemplo
- [x] Pruebas: haversine, caja de límites, más cercano, SQL de radio y orden, parser, lugar del anuncio, servicio (backend); contexto, permiso negado, redondeo y URL (vitest)
- [ ] Coordenadas con fuente para Río Cuarto, San Isidro y Puerto Jiménez
- [ ] Distritos con coordenadas y licencia clara
- [ ] Ficha del anuncio (`ListingDetailPage`): mostrar «a ~N km» (otro cambio la estaba editando)
