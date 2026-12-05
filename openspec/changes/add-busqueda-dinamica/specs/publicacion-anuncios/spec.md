## MODIFIED Requirements

### Requirement: Búsqueda y filtros
El sistema DEBE (SHALL) permitir buscar con filtros de selección múltiple por marca, modelo, provincia, combustible, transmisión, tracción, carrocería, uso, tipo de cajón, color, estado declarado, último dígito de la placa y equipamiento (el anuncio debe tener todas las características elegidas); con rangos de precio (en la moneda elegida), año, kilometraje y cilindrada; con mínimos de asientos y de capacidad de carga; con las banderas marchamo al día, RTV al día, único dueño, recibe vehículo, precio negociable y certificado; con texto libre sin distinguir tildes ni mayúsculas; y ordenar por relevancia, más recientes, precio, año o kilometraje. Dentro de un grupo las opciones se suman y entre grupos se cruzan. Los filtros de un solo valor anteriores DEBEN seguir funcionando.

#### Scenario: Filtrar solo con registro verificado
- **WHEN** el comprador activa «Registro verificado» (bandera `certified`)
- **THEN** el resultado incluye solo anuncios con nivel de confianza `REGISTRY_VERIFIED`; el nivel de inspección certificada es otro filtro (`certification`, add-inspeccion-ia-certificacion)

#### Scenario: Varias marcas a la vez
- **WHEN** el comprador elige Toyota y Nissan
- **THEN** ve los anuncios de ambas marcas
- **AND** los conteos de las demás marcas siguen visibles para poder sumarlas

#### Scenario: Modelo de una marca y otra marca completa
- **WHEN** el comprador elige Toyota, marca el modelo Hilux y además elige Nissan
- **THEN** ve las Toyota Hilux y todos los Nissan, sin los demás modelos de Toyota

#### Scenario: Combinar atajos
- **WHEN** el comprador toca los atajos 4x4, Diésel y Marchamo al día
- **THEN** ve solo vehículos con tracción 4x4 (con o sin reductora), de diésel y con el marchamo declarado al día

#### Scenario: Equipamiento con todas las características
- **WHEN** el comprador elige cámara de reversa y Apple CarPlay
- **THEN** ve solo anuncios que declaran ambas características

#### Scenario: Rango de precio en otra moneda
- **WHEN** el comprador elige USD y un precio máximo de 20 000
- **THEN** ve los anuncios publicados en dólares hasta ese precio
- **AND** la pantalla aclara que el rango aplica a los anuncios publicados en USD

#### Scenario: Valores fuera de lo permitido
- **WHEN** una consulta pide más de 20 marcas, un combustible inexistente o un año desde mayor que el año hasta
- **THEN** el sistema responde 400 con `LISTING_SEARCH_TOO_MANY_VALUES`, `LISTING_SEARCH_VALUE_UNKNOWN` o `LISTING_SEARCH_RANGE_INVALID` y el parámetro en los detalles

#### Scenario: Texto libre sin tildes
- **WHEN** el comprador escribe «nissan frontier diesel»
- **THEN** encuentra los anuncios cuya marca, modelo o título contienen esas palabras aunque estén escritas con tildes o mayúsculas

## ADDED Requirements

### Requirement: Conteos en vivo de la búsqueda
El sistema DEBE (SHALL) ofrecer, para los mismos filtros de la búsqueda, el conteo de cada opción de cada grupo calculado con todos los filtros menos los del propio grupo, los modelos de las marcas elegidas, el conteo de cada bandera y los mínimos y máximos de precio por moneda, año, kilometraje y cilindrada. Las opciones que darían 0 resultados DEBEN verse atenuadas y no poder marcarse, salvo que ya estén elegidas.

#### Scenario: Conteos de la marca con otros filtros
- **WHEN** el comprador filtra Diésel
- **THEN** cada marca muestra cuántos anuncios diésel tiene
- **AND** las marcas sin anuncios diésel aparecen atenuadas con 0

#### Scenario: Conteo del propio grupo
- **WHEN** el comprador elige Gasolina
- **THEN** la opción Diésel sigue mostrando cuántos anuncios diésel hay con el resto de los filtros

#### Scenario: Botón de la hoja con el total
- **WHEN** el comprador cambia un filtro en la hoja de filtros del celular
- **THEN** el botón muestra el total actualizado con separador de miles, por ejemplo «Ver 1 234 vehículos»

### Requirement: Búsqueda dinámica en el portal
El portal DEBE (SHALL) aplicar los filtros sin botón «Aplicar», 300 ms después del último cambio, conservando visibles los resultados anteriores mientras llegan los nuevos; DEBE mostrar los filtros activos como chips que se quitan con ×, con «Limpiar filtros»; DEBE guardar todo el estado en la URL; y DEBE ofrecer en escritorio un panel lateral fijo y en celular una hoja inferior «Filtros (n)» con «Ver N vehículos» y «Limpiar», accesible con teclado y lector de pantalla.

#### Scenario: Compartir la URL
- **WHEN** el comprador comparte la URL de su búsqueda
- **THEN** otro usuario que la abre ve los mismos filtros, orden y página

#### Scenario: Atrás del navegador
- **WHEN** el comprador agrega un filtro y luego presiona Atrás
- **THEN** la búsqueda vuelve a los filtros anteriores

#### Scenario: Quitar un filtro activo
- **WHEN** el comprador toca la × del chip «Diésel»
- **THEN** el filtro se quita y los resultados se actualizan sin recargar la página

#### Scenario: Hoja de filtros con teclado
- **WHEN** el comprador abre «Filtros (n)» en el celular y presiona Escape
- **THEN** la hoja se cierra y el foco vuelve al botón «Filtros (n)»

#### Scenario: Bloque comercial
- **WHEN** el comprador elige la carrocería pickup o camión, o un uso comercial
- **THEN** aparecen los filtros de tipo de cajón y capacidad de carga mínima

### Requirement: Condiciones de venta y dígito de placa
El anuncio DEBE (SHALL) permitir declarar si el vendedor recibe un vehículo como parte de pago y el estado general del vehículo, y DEBE guardar el último dígito numérico de la placa sin exponer la placa completa. El detalle y la tarjeta DEBEN mostrar estas condiciones como insignias cuando estén declaradas.

#### Scenario: Recibe vehículo
- **WHEN** el vendedor declara que recibe un vehículo como parte de pago
- **THEN** el anuncio muestra la insignia «Recibe vehículo» y aparece con el atajo «Recibe vehículo»

#### Scenario: Restricción vehicular
- **WHEN** el vehículo tiene la placa BCD127
- **THEN** el detalle muestra «Placa termina en 7» y el anuncio aparece al filtrar el dígito 7

#### Scenario: Estado desconocido
- **WHEN** una petición declara un estado que no está en el catálogo
- **THEN** el sistema responde 400 `LISTING_CONDITION_UNKNOWN` y el anuncio no cambia
