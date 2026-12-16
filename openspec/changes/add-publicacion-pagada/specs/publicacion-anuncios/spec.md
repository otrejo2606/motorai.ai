## ADDED Requirements

### Requirement: Publicación pagada
Cuando hay tarifa de publicación configurada, el sistema DEBE (SHALL) cobrarla antes de pasar el anuncio a revisión y DEBE (MUST) reutilizar un cobro pendiente vigente en vez de abrir otro.

#### Scenario: Enviar con tarifa
- **WHEN** el vendedor envía a revisión un anuncio en borrador sin pagar
- **THEN** el sistema abre un cobro `LISTING_PUBLICATION`, devuelve la URL de pago y el anuncio sigue en borrador

#### Scenario: Pago confirmado
- **WHEN** la pasarela confirma el pago
- **THEN** el anuncio pasa a `PENDING_REVIEW` y queda pendiente la consulta al registro

#### Scenario: Sin pasarela
- **WHEN** hay tarifa pero ningún proveedor de pago disponible
- **THEN** el envío falla con `LISTING_PAYMENT_NOT_AVAILABLE`

### Requirement: Consulta al registro después del pago
El sistema DEBE (SHALL) consultar el Registro Nacional una sola vez por anuncio pagado, fuera de la petición del vendedor, y DEBE (MUST) reintentar si el proveedor no responde.

#### Scenario: Registro no disponible
- **WHEN** la consulta falla 5 veces
- **THEN** el estado queda `UNAVAILABLE`, el anuncio sigue con confianza baja y se avisa al vendedor

### Requirement: El registro confirma, no bloquea
El resultado del registro NO DEBE (MUST NOT) impedir publicar. Los datos oficiales DEBEN (SHALL) reemplazar los declarados y la confianza `REGISTRY_VERIFIED` DEBE exigir que el vendedor sea el titular.

#### Scenario: Vendedor titular
- **WHEN** el registro confirma el vehículo y la titularidad coincide
- **THEN** el anuncio queda con «Titularidad verificada» y se avisa al vendedor

#### Scenario: Vendedor no titular
- **WHEN** la identidad verificada del vendedor no coincide con el titular
- **THEN** el anuncio puede publicarse con confianza baja y el aviso explica que debe hacer el traspaso

#### Scenario: Dato declarado distinto
- **WHEN** el año declarado no coincide con el registro
- **THEN** se usa el año oficial, se registra la corrección `YEAR` y el aviso la menciona
