## ADDED Requirements

### Requirement: Veredicto de precio justo guardado por anuncio
El sistema DEBE (SHALL) guardar en cada anuncio el último veredicto de precio justo (`BELOW`, `WITHIN` o `ABOVE`) y la fecha del cálculo cada vez que calcula el precio justo; DEBE (MUST) guardar el veredicto vacío, con fecha, cuando la estimación no tiene rango válido (`ESTIMATED` o `REFERENCE_BASED`) o su confianza es `LOW`; NO DEBE (MUST NOT) dejar de entregar el precio justo si falla grabar el veredicto; y DEBE (MUST) borrar el veredicto cuando cambia el precio o la moneda del anuncio.

#### Scenario: Estimación con confianza alta
- **WHEN** se calcula el precio justo de un anuncio y la estimación es `ESTIMATED`, confianza `HIGH` y posición `WITHIN`
- **THEN** el anuncio queda con veredicto `WITHIN` y la fecha del cálculo

#### Scenario: Confianza baja
- **WHEN** la estimación tiene confianza `LOW`
- **THEN** el anuncio queda sin veredicto pero con la fecha del cálculo

#### Scenario: Cambio de precio
- **WHEN** el vendedor cambia el precio de un anuncio con veredicto
- **THEN** el veredicto y su fecha quedan vacíos hasta el siguiente cálculo

#### Scenario: Cálculo de un precio viejo
- **WHEN** un cálculo empezado con el precio anterior termina después del cambio de precio
- **THEN** su veredicto no se graba

#### Scenario: Falla al grabar
- **WHEN** grabar el veredicto falla
- **THEN** la ficha recibe igual el precio justo y el error queda en el log

### Requirement: Refresco programado del veredicto
El sistema DEBE (SHALL) recalcular periódicamente (cada 1 h por omisión, configurable), en páginas (200 por omisión) y con un máximo de anuncios por corrida (500 por omisión), el precio justo de los anuncios publicados con precio público sin veredicto o con uno más viejo que el máximo configurado (24 h por omisión), cada anuncio en su propia transacción; NO DEBE (MUST NOT) detener la corrida porque falle un anuncio; y NO DEBE (MUST NOT) calcular los anuncios con «Precio a consultar» o sin precio o moneda. Tras desplegar V125 el catálogo se completa en varias corridas.

#### Scenario: Solo publicados vencidos
- **WHEN** corre el job y hay anuncios publicados con veredicto de hace 30 h, otros de hace 2 h y anuncios no publicados (vencidos o pausados) sin veredicto
- **THEN** solo se recalculan los publicados de hace 30 h y los publicados sin veredicto

#### Scenario: Precio a consultar
- **WHEN** corre el job y hay un anuncio publicado con «Precio a consultar» sin veredicto
- **THEN** no se calcula ni se graba ningún `ai_inference` para él, en esa ni en las siguientes corridas

#### Scenario: Tope por corrida
- **WHEN** hay 1 200 anuncios vencidos y el máximo por corrida es 500
- **THEN** la corrida calcula 500 y se detiene; los demás quedan para las siguientes corridas

#### Scenario: Un anuncio falla
- **WHEN** el cálculo de un anuncio del lote falla
- **THEN** el job sigue con los demás, cuenta el fallo y el anuncio se reintenta en la siguiente corrida

### Requirement: Etiqueta de precio justo en la tarjeta
Todas las tarjetas de anuncios del portal (`ListingCard` en la búsqueda, el inicio, los favoritos y las vitrinas, y `ResultCard` en la vista dividida de la búsqueda) DEBEN (SHALL) mostrar «Precio justo» cuando el veredicto guardado es `WITHIN` y «Bajo el mercado» cuando es `BELOW`, con una explicación («Según el precio justo de Motoria: anuncios parecidos y precios de referencia»), y NO DEBEN (MUST NOT) mostrar etiqueta cuando el veredicto es `ABOVE`, falta o el anuncio es «Precio a consultar».

#### Scenario: Precio dentro del rango
- **WHEN** la búsqueda devuelve un anuncio con `fairPricePosition` `WITHIN`
- **THEN** su tarjeta muestra la etiqueta «Precio justo» con la explicación al pasar el puntero

#### Scenario: Precio sobre el mercado
- **WHEN** la búsqueda devuelve un anuncio con `fairPricePosition` `ABOVE`
- **THEN** su tarjeta no muestra etiqueta de precio justo

#### Scenario: Tarjeta fuera de la búsqueda
- **WHEN** el inicio, los favoritos o una vitrina muestran un anuncio con `fairPricePosition` `BELOW`
- **THEN** su tarjeta muestra la etiqueta «Bajo el mercado» con la misma explicación
