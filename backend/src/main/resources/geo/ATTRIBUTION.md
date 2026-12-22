# Cantones de Costa Rica: fuente y licencia

`costa-rica-cantones.csv` alimenta la migración `V96__ubicacion_cercania.sql` (tabla `geo.canton`) para «Cerca de» y la
búsqueda por cercanía (add-ubicacion-cercania). Columnas: código oficial, provincia (enum `Province`), nombre, latitud,
longitud (WGS 84, 5 decimales), fuente, elemento de Wikidata y tipo de punto.

## Códigos y nombres

Los 84 cantones y sus códigos siguen la División Territorial Administrativa de Costa Rica (provincia 1 a 7 y número de
cantón de dos dígitos: `102` Escazú, `612` Monteverde). Son datos oficiales públicos; los nombres se escriben como en
la División Territorial (con «León Cortés Castro» y «Vázquez de Coronado» completos).

## Coordenadas

| Tipo (`reference`) | Cantones | Fuente | Licencia |
| --- | --- | --- | --- |
| `canton` / `canton-or-head` | 60 | Coordenadas del elemento de Wikidata del cantón (o de su cabecera cuando la categoría de Commons es la de la ciudad), leídas de la ficha «Wikidata Infobox» de su categoría en Wikimedia Commons; el elemento está en la columna `wikidata` | Wikidata: CC0 1.0 (dominio público) |
| `geonames` | 21 | GeoNames, a través de [lutangar/cities.json](https://github.com/lutangar/cities.json) (lugares con más de 1000 habitantes o cabeceras): una localidad del cantón, comprobada con el código de cantón (`admin2`) de GeoNames | GeoNames: CC BY 4.0. Atribución: «Datos de GeoNames (www.geonames.org), CC BY 4.0» |

Precisión: el punto es la cabecera o el centro aproximado que Wikidata da para el cantón, o una localidad del cantón en
GeoNames (no siempre la cabecera: Tucurrique en Jiménez, Tobosi en El Guarco, Santo Domingo en Santa Bárbara, Llorente
en Flores, La Virgen en Sarapiquí, Corredor en Corredores). En cantones grandes (San Carlos, Talamanca, Puriscal) el
punto de Wikidata está a 15-30 km de la cabecera. Sirve para distancias «a ~N km» redondeadas, no para ubicar a nadie.

Comprobaciones hechas al generar el archivo: cada punto cae a menos de 15 km de alguna localidad GeoNames del mismo
cantón (salvo los tres cantones grandes citados) y dentro del polígono de su provincia de Natural Earth (dominio
público; Moravia y Puntarenas quedan en el borde por la simplificación del polígono).

## Faltantes

Sin coordenadas con fuente abierta accesible al generar los datos (no se inventan): `216` Río Cuarto, `406` San Isidro
(Heredia) y `613` Puerto Jiménez. No aparecen en las listas; quien vive ahí elige el cantón vecino o usa «Usar mi
ubicación actual», que resuelve al cantón con punto más cercano. Se agregan con una migración nueva cuando haya fuente.

## Distritos

La tabla `geo.district` existe pero va vacía: no se encontró un conjunto de distritos con coordenadas y licencia
clara accesible. La búsqueda funciona por cantón.
