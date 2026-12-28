## ADDED Requirements

### Requirement: Marca de agencia nuevo o usado
El sistema DEBE (SHALL) registrar si el anuncio es de una agencia y si el vehículo es nuevo o usado. Solo una cuenta de agencia PUEDE (MAY) marcar un vehículo como nuevo, y un vehículo nuevo NO DEBE (MUST NOT) superar 1 000 km.

#### Scenario: Agencia publica un vehículo nuevo
- **WHEN** una cuenta de agencia guarda un anuncio marcado como nuevo con 12 km
- **THEN** el anuncio queda como de agencia y nuevo, y muestra el sello «Agencia · Nuevo»

#### Scenario: Particular intenta marcar nuevo
- **WHEN** una cuenta sin rol de agencia envía un anuncio marcado como nuevo
- **THEN** el sistema responde `LISTING_NEW_REQUIRES_DEALER`

#### Scenario: Nuevo con demasiados kilómetros
- **WHEN** una agencia marca como nuevo un vehículo con 5 000 km, o edita el kilometraje de un nuevo por encima de 1 000 km
- **THEN** el sistema responde `LISTING_NEW_MILEAGE_TOO_HIGH`

### Requirement: Atajos de búsqueda
La búsqueda DEBE (SHALL) aceptar los atajos `premium`, `sellerKind` y `stock`, que se combinan con la sección (carros, motos, cuadraciclos) y el tipo de carrocería sin reemplazarlos.

#### Scenario: Nuevos de agencia
- **WHEN** el comprador toca «Nuevos de agencia»
- **THEN** ve solo anuncios publicados de agencias marcados como nuevos, y la URL lleva `sellerKind=DEALER&stock=NEW`

#### Scenario: Premium
- **WHEN** el comprador toca «Premium»
- **THEN** ve solo anuncios de las marcas de gama alta definidas por el sistema

#### Scenario: Valor desconocido
- **WHEN** la búsqueda recibe `stock=XX`
- **THEN** el sistema responde `LISTING_SEARCH_VALUE_UNKNOWN`
