## ADDED Requirements

### Requirement: Segmento de gama alta por reglas administrables
El sistema DEBE (SHALL) marcar como gama alta un carro o van cuya marca esté en la lista de marcas premium, cuyo
modelo o versión coincida con una regla, o cuyo precio alcance el umbral cuando esa ruta está activa, y DEBE (MUST)
guardar los motivos visibles solo para el backoffice.

#### Scenario: Marca premium por debajo del umbral
- **WHEN** se publica un Mercedes-Benz C200 AMG 2013 en ₡14 500 000
- **THEN** el anuncio es gama alta con motivos MAKE y VERSION, aunque cueste menos de ₡35 M

#### Scenario: Versión deportiva de una marca generalista
- **WHEN** se publica una Ford F-150 Raptor
- **THEN** el anuncio es gama alta con motivo VERSION

#### Scenario: Precio como ruta adicional en dólares
- **WHEN** un anuncio de marca generalista cuesta US$75 000 con tipo de cambio 505 y umbral ₡35 M
- **THEN** el anuncio es gama alta con motivo PRICE

#### Scenario: Exclusión manual
- **WHEN** el backoffice excluye un anuncio con motivo
- **THEN** sale de la vitrina y de la búsqueda `premium`, conserva sus motivos y queda el registro de quién y por qué

### Requirement: Vitrina de gama alta y colección
El portal DEBE (SHALL) mostrar `/gama-alta` con las pestañas «Gama alta» y «Colección y clásicos», filtros por tipo con
conteo y el total como «N vehículos», sin un precio mínimo.

#### Scenario: Filtro por tipo
- **WHEN** el comprador elige «SUV de lujo»
- **THEN** ve solo los SUV y crossover del segmento y el conteo de cada filtro

### Requirement: Precio a consultar
El sistema DEBE (SHALL) ocultar al público el precio de un anuncio de gama alta o colección cuando el vendedor elige
«Precio a consultar» y DEBE (SHALL) seguir usándolo para buscar.

#### Scenario: Solicitar precio
- **WHEN** un comprador con sesión pulsa «Solicitar precio»
- **THEN** se crea una solicitud al asesor de tipo PRICE y el backoffice la ve en «Asesor»

### Requirement: Solo compradores verificados
El sistema NO DEBE (MUST NOT) entregar el contacto del vendedor ni aceptar reservas ni solicitudes de compradores sin
identidad nivel 2 cuando el vendedor eligió «Solo compradores verificados».

#### Scenario: Comprador sin verificar
- **WHEN** un comprador sin identidad verificada pide escribir al vendedor
- **THEN** recibe `HIGH_END_VERIFIED_BUYERS_ONLY` y el enlace para verificar su identidad

### Requirement: Vehículos de colección
El sistema DEBE (SHALL) aceptar la marca de colección solo para vehículos con la antigüedad mínima configurada (25 años
por defecto) y DEBE (SHALL) mostrarlos en «Colección y clásicos» solo después de la aprobación del backoffice.

#### Scenario: Vehículo reciente
- **WHEN** un vendedor marca como clásico un carro de 2005 en 2026
- **THEN** se rechaza con `HIGH_END_COLLECTION_TOO_RECENT`

#### Scenario: Rechazo con nota
- **WHEN** el backoffice rechaza una marca de colección
- **THEN** debe escribir una nota y el vendedor la ve

### Requirement: Valoración por especialista
La ficha de un clásico DEBE (SHALL) mostrar la valoración por especialista (monto, rango, fecha y taller) en lugar del
precio justo automático.

#### Scenario: Rango inválido
- **WHEN** el backoffice registra una valoración con el monto fuera del rango
- **THEN** se rechaza con `HIGH_END_INVALID`

### Requirement: Reserva con depósito
El sistema DEBE (SHALL) cobrar el depósito en la moneda del anuncio (₡500 000 o US$1 000 por defecto), mostrar
«Reservado» durante los días configurados y permitir que solo un comprador retenga el anuncio a la vez.

#### Scenario: Anuncio en dólares
- **WHEN** un comprador verificado reserva un clásico publicado en USD
- **THEN** se abre un cobro `COLLECTION_DEPOSIT` de US$1 000

#### Scenario: Pago tardío
- **WHEN** llega el pago de una reserva y otra ya está activa
- **THEN** la reserva tardía se cancela y el pago se devuelve

#### Scenario: Devolución
- **WHEN** el ADMIN devuelve un depósito activo o vencido con un motivo
- **THEN** se pide el reembolso al módulo de pagos y la reserva queda REFUNDED

### Requirement: Régimen legal configurable
El sistema NO DEBE (MUST NOT) afirmar un régimen de placas o revisión técnica para vehículos de colección que no esté
verificado; el texto legal DEBE (SHALL) ser configurable y vacío por defecto.

#### Scenario: Sin texto
- **WHEN** la nota legal está vacía
- **THEN** la ficha de clásico no muestra ningún texto legal
