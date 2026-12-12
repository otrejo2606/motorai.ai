## ADDED Requirements

### Requirement: Marca, modelo y versión del catálogo en la venta
El sistema DEBE (SHALL) ofrecer al vendedor, en el paso de datos declarados de un borrador, marca, modelo y versión como listas dependientes del catálogo, con la versión opcional y filtrada por el año del vehículo, preseleccionando lo que casó con el registro y permitiendo escribir como texto lo que no está en las listas, que queda pendiente para el `ADMIN`. La falta de códigos del catálogo NO DEBE (MUST NOT) impedir guardar ni publicar el anuncio.

#### Scenario: Registro que casa
- **WHEN** Credid devuelve marca «TOYOTA» y modelo «COROLLA» para el vehículo del borrador
- **THEN** el anuncio queda con `TOYOTA` y `TOYOTA.COROLLA` y la tarjeta del catálogo los muestra elegidos

#### Scenario: Modelo que no está en la lista
- **WHEN** el vendedor elige la marca `TOYOTA`, «No está en la lista» en el modelo y escribe «Hilux»
- **THEN** el anuncio guarda la marca, el modelo queda sin código, se crea o se suma el pendiente `TOYOTA.HILUX` con origen `SELLER` y el anuncio se puede publicar

#### Scenario: Elección inválida
- **WHEN** el vendedor envía un modelo que no es de la marca elegida o una versión que no cubre el año
- **THEN** el sistema responde `CATALOG_SELECTION_INVALID` y no cambia el anuncio

#### Scenario: Anuncio que no es borrador
- **WHEN** el vendedor intenta cambiar los códigos del catálogo de un anuncio publicado
- **THEN** el sistema lo rechaza sin cambiar el anuncio

### Requirement: Emparejamiento de anuncios existentes
El sistema DEBE (SHALL) emparejar con el catálogo, usando la regla de normalización, los anuncios sin códigos al crearlos, al editarlos, al verificar el vehículo antes de publicar y en un proceso por lotes configurable; si un nivel casa se asigna su código y si no, el nombre va a pendientes. El sistema NO DEBE (MUST NOT) reescribir de una vez los anuncios al decidir un pendiente.

#### Scenario: Proceso por lotes
- **WHEN** corre el proceso con anuncios creados antes del catálogo
- **THEN** cada anuncio cuyo texto casa recibe sus códigos, y los demás suman uso a sus pendientes

#### Scenario: Error del catálogo
- **WHEN** el catálogo falla al emparejar durante la publicación
- **THEN** el sistema registra el error y publica el anuncio sin códigos

### Requirement: Búsqueda por marca, modelo y versión del catálogo
El sistema DEBE (SHALL) filtrar la búsqueda por códigos de marca, modelo y versión, comparando con el código del anuncio cuando lo tiene y con la normalización de su texto cuando no (la versión solo por código), mostrar en las facetas todas las marcas activas, los modelos de las marcas elegidas y las versiones de los modelos elegidos con su cuenta de anuncios (0 si no hay), contar cada grupo con todos los filtros menos el suyo, y seguir aceptando los parámetros `brand` y `model` existentes. El SQL NO DEBE (MUST NOT) concatenar valores del usuario.

#### Scenario: Anuncio sin código
- **WHEN** el comprador filtra por `TOYOTA.COROLLA` y hay un anuncio publicado con texto «Toyota» y «Corolla» sin códigos
- **THEN** el anuncio aparece en los resultados

#### Scenario: Marca sin anuncios
- **WHEN** no hay anuncios publicados de `MAZDA`
- **THEN** la faceta de marcas muestra `MAZDA` con 0

#### Scenario: URL antigua
- **WHEN** el comprador abre una URL con `brand=Mazda&model=Toyota:Corolla`
- **THEN** la búsqueda filtra por la marca `MAZDA` y el modelo `TOYOTA.COROLLA`
