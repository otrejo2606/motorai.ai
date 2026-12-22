## ADDED Requirements

### Requirement: Ubicación aproximada del comprador
El sistema DEBE (SHALL) permitir que el comprador indique su ubicación eligiendo provincia, cantón y distrito, o usando la ubicación actual del navegador con su permiso. La posición del navegador DEBE (MUST) redondearse a ~1 km antes de salir del navegador y usarse solo para encontrar el cantón o distrito más cercano. El sistema NO DEBE (MUST NOT) guardar coordenadas exactas del comprador, usar geolocalización por IP ni seguir la ubicación en segundo plano.

#### Scenario: Ubicación actual con permiso
- **WHEN** el comprador pulsa «Usar mi ubicación actual» y el navegador entrega 9.918765, -84.136543
- **THEN** el portal consulta `/geo/nearest?lat=9.92&lng=-84.14` y muestra «Cerca de: Escazú, San José»

#### Scenario: Permiso negado
- **WHEN** el comprador niega el permiso de ubicación
- **THEN** el portal explica que no se pudo usar la ubicación y deja la elección manual, sin guardar nada

#### Scenario: Con sesión
- **WHEN** un comprador con sesión elige Escazú
- **THEN** la cuenta guarda solo el cantón `102` (y el distrito si lo eligió), y «Borrar mi ubicación» lo borra del navegador y de la cuenta

### Requirement: Lugar aproximado del anuncio
El sistema DEBE (SHALL) permitir que el vendedor indique el cantón (y el distrito si hay datos) de la provincia del anuncio, y guardar solo el código, el nombre y el punto de referencia del lugar.

#### Scenario: Cantón de la provincia
- **WHEN** el vendedor publica en San José con el cantón `102`
- **THEN** el anuncio guarda Escazú con el punto de referencia del cantón

#### Scenario: Cantón de otra provincia
- **WHEN** el vendedor elige el cantón `102` para un anuncio de Cartago
- **THEN** el sistema rechaza el cambio con `LISTING_PLACE_PROVINCE_MISMATCH`

### Requirement: Búsqueda por cercanía
Con un punto de origen, el sistema DEBE (SHALL) ordenar los resultados por distancia («Más cercanos», anuncios sin lugar al final) y filtrar por radio de 10, 25, 50 o 100 km, con la distancia en línea recta (haversine) y una caja de límites previa. Sin punto la búsqueda DEBE (MUST) funcionar como antes.

#### Scenario: Radio
- **WHEN** la búsqueda llega con `nearLat=9.92&nearLng=-84.13&radiusKm=25`
- **THEN** solo se devuelven anuncios cuyo punto está a 25 km o menos, y las facetas cuentan solo esos

#### Scenario: Radio no permitido
- **WHEN** la búsqueda llega con `radiusKm=30` o con una sola coordenada
- **THEN** el sistema responde `LISTING_SEARCH_VALUE_INVALID`

#### Scenario: Distancia mostrada
- **WHEN** el comprador está en Escazú y el anuncio en Heredia
- **THEN** la tarjeta dice «Heredia · a ~9 km»

### Requirement: Contexto compartido de ubicación
El portal DEBE (SHALL) exponer la ubicación del comprador a otros módulos con `useBuyerLocation()` y `sortByDistance()`, que se usan para ordenar talleres aliados y puntos seguros por cercanía.

#### Scenario: Puntos seguros
- **WHEN** el comprador con ubicación en Heredia agenda una cita
- **THEN** los puntos seguros aparecen del más cercano al más lejano
