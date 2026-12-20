## ADDED Requirements

### Requirement: Casas rodantes como categoría del anuncio
El sistema DEBE (SHALL) aceptar anuncios de casas rodantes (categoría `RV`): autocaravanas con motor, vans camperizadas y caravanas remolcables. Una casa rodante NO DEBE (MUST NOT) tratarse como carro.

#### Scenario: Publicar una casa rodante
- **WHEN** el vendedor elige «Casa rodante o caravana» en el primer paso y guarda el borrador
- **THEN** el anuncio queda con categoría `RV` y el asistente ofrece solo los tipos `MOTORHOME`, `CAMPER_VAN`, `CARAVAN` y `OTHER`, y el equipamiento de casa rodante

#### Scenario: Cambiar un borrador de carro a casa rodante
- **WHEN** el vendedor cambia un borrador de carro a casa rodante
- **THEN** se quitan las características, las puertas, el color interior, la carrocería y los datos comerciales que no aplican, y se conservan la tracción y los asientos

### Requirement: Ficha y equipamiento de casa rodante
El sistema NO DEBE (MUST NOT) aceptar en una casa rodante puertas, color interior, bloque comercial, carrocerías de otra familia ni características que no son de casa rodante. Las características del habitáculo NO DEBEN (MUST NOT) aceptarse en carros, motos ni cuadraciclos.

#### Scenario: Habitáculo en una autocaravana
- **WHEN** un anuncio de casa rodante declara cocineta, baño, paneles solares, toldo y portabicicletas con carrocería `MOTORHOME` y tracción trasera
- **THEN** el sistema lo acepta

#### Scenario: Habitáculo en un carro
- **WHEN** un anuncio de carro declara `KITCHENETTE`
- **THEN** el sistema responde `LISTING_FEATURE_NOT_APPLICABLE`

#### Scenario: Puertas en una casa rodante
- **WHEN** un anuncio de casa rodante declara puertas o una carrocería `MINIVAN`
- **THEN** el sistema responde `LISTING_SPEC_NOT_APPLICABLE`

### Requirement: Sección de casas rodantes en la búsqueda
La búsqueda DEBE (SHALL) aceptar `category=RV` y devolver solo casas rodantes publicadas.

#### Scenario: Pestaña Casas rodantes
- **WHEN** el comprador elige la pestaña «Casas rodantes» o abre `/casas-rodantes`
- **THEN** solo ve anuncios publicados con categoría `RV`, y la URL y las búsquedas guardadas conservan la sección

### Requirement: Fotos de casas rodantes
Las casas rodantes DEBEN (SHALL) tener su propio protocolo de tomas, con el interior obligatorio y el tablero y el motor opcionales. El clasificador de ángulos de carros NO DEBE (MUST NOT) bloquear sus fotos.

#### Scenario: Subir fotos de una caravana remolcable
- **WHEN** el vendedor sube las tomas de una caravana sin motor
- **THEN** ve las instrucciones de casa rodante, puede enviar a revisión sin foto de tablero ni de motor, y las fotos quedan sin verificación automática de ángulo

### Requirement: Certificación solo para carros
La certificación con IA DEBE (SHALL) responder `INSPECTION_CATEGORY_NOT_SUPPORTED` para casas rodantes.

#### Scenario: Certificar una casa rodante
- **WHEN** el vendedor pide certificar un anuncio de casa rodante
- **THEN** la solicitud se rechaza con `INSPECTION_CATEGORY_NOT_SUPPORTED` y el portal no ofrece «Certificar»

### Requirement: Página de casas rodantes para buscadores
El sistema DEBE (SHALL) servir `/casas-rodantes` a los buscadores con las casas rodantes publicadas, e incluirla en el sitemap solo si hay anuncios.

#### Scenario: Sección sin anuncios
- **WHEN** no hay casas rodantes publicadas
- **THEN** `/casas-rodantes` responde 404 a los buscadores y no aparece en el sitemap
