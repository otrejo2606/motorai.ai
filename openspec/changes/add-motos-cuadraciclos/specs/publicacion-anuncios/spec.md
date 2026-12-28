## ADDED Requirements

### Requirement: Categoría del anuncio
El sistema DEBE (SHALL) aceptar anuncios de carros, motocicletas y cuadraciclos. La categoría la declara el vendedor; si no la indica, DEBE (MUST) ser `CAR`.

#### Scenario: Publicar una moto
- **WHEN** el vendedor elige «Motocicleta» en el primer paso y guarda el borrador
- **THEN** el anuncio queda con categoría `MOTORCYCLE` y el asistente ofrece solo tipos y características de moto

#### Scenario: Cambiar la categoría de un borrador
- **WHEN** el vendedor cambia un borrador de carro a moto
- **THEN** se quitan las características, la tracción, las puertas, el color interior y los datos comerciales que no aplican a motos

### Requirement: Ficha según la familia del vehículo
El sistema NO DEBE (MUST NOT) aceptar datos que no aplican a la familia del anuncio.

#### Scenario: Tipo de carrocería de otra familia
- **WHEN** un anuncio de moto declara la carrocería `SEDAN`
- **THEN** el sistema responde con error de validación

#### Scenario: Puertas en un cuadraciclo
- **WHEN** un anuncio de cuadraciclo declara puertas o color interior
- **THEN** el sistema responde con error de validación

### Requirement: Búsqueda por sección
La búsqueda DEBE (SHALL) aceptar el parámetro `category`; `CAR` DEBE (MUST) incluir camiones y vans.

#### Scenario: Pestaña Motos
- **WHEN** el comprador elige la pestaña «Motos»
- **THEN** solo ve anuncios publicados con categoría `MOTORCYCLE`, y la URL y las búsquedas guardadas conservan la sección

### Requirement: Fotos de motos y cuadraciclos
Cada categoría DEBE (SHALL) tener su propio protocolo de tomas. Para motos y cuadraciclos, el clasificador de ángulos de carros NO DEBE (MUST NOT) bloquear las fotos.

#### Scenario: Subir fotos de una moto
- **WHEN** el vendedor sube las tomas de una moto
- **THEN** ve las instrucciones de moto y las fotos quedan sin verificación automática de ángulo, para revisión del analista

### Requirement: Certificación solo para carros
La certificación con IA DEBE (SHALL) responder `INSPECTION_CATEGORY_NOT_SUPPORTED` para motos y cuadraciclos.

#### Scenario: Certificar una moto
- **WHEN** el vendedor pide certificar un anuncio de moto
- **THEN** la solicitud se rechaza con `INSPECTION_CATEGORY_NOT_SUPPORTED`

### Requirement: Páginas para buscadores
El sistema DEBE (SHALL) servir `/motos` y `/cuadraciclos` a los buscadores con los anuncios publicados de esa categoría, e incluirlas en el sitemap solo si tienen anuncios.

#### Scenario: Sección sin anuncios
- **WHEN** no hay cuadraciclos publicados
- **THEN** `/cuadraciclos` responde 404 a los buscadores y no aparece en el sitemap
