## ADDED Requirements

### Requirement: Portadas por categoría
El sistema DEBE (SHALL) ofrecer una portada pública por categoría (`/motos`, `/comerciales`, `/electricos`,
`/cuadraciclos`, `/casas-rodantes`, `/suv-4x4`) cuyos enlaces y buscador lleven a `/search` solo con filtros que la
búsqueda acepta, y cuyas cifras salgan de las facetas de la búsqueda con los filtros de la categoría.

#### Scenario: Buscar desde la portada de motos
- **WHEN** el comprador elige «Deportivas», «600 cc o más» y un precio máximo en `/motos` y toca «Buscar»
- **THEN** llega a `/search?category=MOTORCYCLE&bodyType=SPORT_BIKE&minDisplacement=600&maxPrice=…`

#### Scenario: Categoría sin anuncios
- **WHEN** la categoría no tiene anuncios publicados
- **THEN** la portada no muestra cifras en cero y ofrece publicar un vehículo o ver todo el catálogo

### Requirement: Crédito de las fotos de terceros
El sistema DEBE (SHALL) mostrar sobre cada foto de terceros su autor, la fuente y la licencia, con enlace a la página
de la foto, y NO DEBE (MUST NOT) usar fotos cuya licencia no permita uso comercial.

#### Scenario: Crédito visible
- **WHEN** el comprador abre `/motos`
- **THEN** ve «Foto: Steffen Prößdorf · Wikimedia Commons · CC BY-SA 4.0» con enlace a la página de archivo
