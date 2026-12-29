## ADDED Requirements

### Requirement: Precio máximo según el presupuesto
El sistema DEBE (SHALL) ofrecer, sin exigir sesión, el precio máximo del carro que financia el mejor producto ofrecido (activo, de banco activo y con condiciones vigentes) para una moneda, una prima, un plazo y una cuota mensual, con el préstamo, la cuota, la tasa inicial del producto, el banco y el producto; DEBE (MUST) aplicar el rango de plazo, el monto mínimo y máximo y la prima mínima de cada producto; DEBE (MUST) usar, cuando no llega cuota y hay sesión con perfil financiero, la capacidad de pago del perfil calculada como en el comparador; y NO DEBE (MUST NOT) consultar el historial crediticio ni presentar el resultado como oferta.

#### Scenario: Cuota escrita sin sesión
- **WHEN** una persona sin sesión pide el presupuesto con ₡250 000 de cuota, ₡3 000 000 de prima y 72 meses
- **THEN** recibe el precio máximo del producto que más financia, con su banco, su tasa inicial y su cuota, y la base `PAYMENT`

#### Scenario: Capacidad del perfil
- **WHEN** una persona con sesión y perfil financiero pide el presupuesto sin cuota
- **THEN** la cuota tope es la capacidad de pago de su perfil para el producto elegido y la base es `PROFILE`

#### Scenario: Sin cuota ni perfil
- **WHEN** se pide el presupuesto sin cuota y sin perfil financiero
- **THEN** la respuesta tiene base `NONE`, ningún precio máximo e indica si hay sesión y si hay perfil

#### Scenario: Prima mínima
- **WHEN** el producto pide 20 % de prima y la prima es ₡2 000 000
- **THEN** el precio máximo con ese producto no pasa de ₡10 000 000 aunque la cuota alcance para más

#### Scenario: Ningún producto financia
- **WHEN** el plazo está fuera del rango de todos los productos
- **THEN** la respuesta no trae precio máximo ni producto

#### Scenario: Moneda distinta
- **WHEN** el presupuesto está en dólares y los productos en colones
- **THEN** los montos se convierten con el tipo de cambio de referencia del comparador y el precio máximo vuelve en dólares

### Requirement: Carros que alcanzan en el financiamiento
El sistema DEBE (SHALL) mostrar en `/financiamiento`, sin carro elegido, la sección «¿Qué carro me alcanza?»: DEBE (MUST) tomar la prima, el plazo y la moneda del comparador de la misma página sin volver a pedirlos; con perfil financiero, la capacidad del perfil y el precio máximo sin pedir la cuota; sin sesión o sin perfil, la cuota de la mejor oferta del comparador, con un campo opcional para probar otra; DEBE (MUST) listar solos los anuncios publicados con precio público desde el más barato hasta ese precio, cada uno con su cuota estimada con la prima, el plazo y la tasa del resultado; DEBE (MUST) ofrecer «Ver todos», que abre la búsqueda con la moneda y el precio máximo; y NO DEBE (MUST NOT) mostrar anuncios con «Precio a consultar».

#### Scenario: Con un precio en el comparador
- **WHEN** una persona sin sesión escribió en el comparador un precio, la prima y el plazo y hay ofertas que califican
- **THEN** sin escribir nada más ve «Le alcanza para carros de hasta» el precio máximo con la cuota de la mejor oferta, y los carros desde el más barato hasta ese precio, cada uno con «Cuota estimada»

#### Scenario: Sin precio en el comparador
- **WHEN** una persona sin sesión no escribió precio en el comparador
- **THEN** la sección le pide solo la cuota mensual y usa la prima y el plazo del comparador

#### Scenario: Con perfil
- **WHEN** una persona con sesión y perfil financiero abre la sección
- **THEN** ve cuánto puede pagar al mes según su perfil y el precio máximo, sin escribir la cuota, y puede escribir otra

#### Scenario: Con sesión sin perfil
- **WHEN** una persona con sesión y sin perfil financiero abre la sección
- **THEN** se usa la cuota de la mejor oferta del comparador o, si no la hay, se le pide la cuota; y se le ofrece completar su perfil

#### Scenario: Ver todos
- **WHEN** el precio máximo es ₡15 000 000 y la persona pulsa «Ver todos»
- **THEN** la búsqueda abre con `currency=CRC` y `maxPrice=15000000`

#### Scenario: Precio a consultar
- **WHEN** entre los anuncios del rango hay uno con «Precio a consultar»
- **THEN** no aparece en la lista

#### Scenario: Antigüedad máxima del banco
- **WHEN** el producto elegido tiene antigüedad máxima (por ejemplo 15 años al terminar el préstamo) y el plazo es de
  72 meses
- **THEN** la respuesta trae `minModelYear` (año actual + 6 − 15), la lista y «Ver todos» solo incluyen carros de ese
  año en adelante y se avisa «Solo modelos {año} o más nuevos»; sin antigüedad máxima no se filtra por año

### Requirement: Financiamiento inactivo por antigüedad en la ficha
En la ficha del vehículo, el botón «Ver opciones de financiamiento» SHALL inactivarse cuando ningún producto
ofrecido financia el año modelo del vehículo, ni con el plazo más corto de cada producto, con la regla del comparador:
año actual − año modelo + años del plazo (redondeados hacia arriba) ≤ antigüedad máxima.

#### Scenario: Ningún banco financia el año
- **WHEN** la comparación del anuncio trae ofertas y ninguna admite su año modelo
- **THEN** el botón queda inactivo y se explica que ningún banco de Motoria financia ese modelo por su antigüedad

#### Scenario: Algún banco financia el año o no se sabe
- **WHEN** alguna oferta admite el año, alguna no tiene antigüedad máxima, el anuncio no tiene año o la comparación no
  llegó
- **THEN** el botón sigue siendo un enlace al comparador del anuncio

### Requirement: Chip «Dentro de mi presupuesto»
El sistema DEBE (SHALL) ofrecer en la búsqueda, a quien calculó un presupuesto en la misma pestaña, el chip «Dentro de mi presupuesto», que aplica la moneda y el precio máximo del presupuesto sin precio mínimo y, pulsado de nuevo, quita el tope; y NO DEBE (MUST NOT) guardar datos del perfil financiero en el navegador.

#### Scenario: Aplicar el presupuesto
- **WHEN** la persona calculó un presupuesto de ₡15 000 000 y pulsa «Dentro de mi presupuesto» en la búsqueda
- **THEN** la búsqueda queda con `currency=CRC`, `maxPrice=15000000` y sin precio mínimo, y el chip del precio dice «Dentro de mi presupuesto · hasta ₡15 000 000»

#### Scenario: Sin presupuesto
- **WHEN** la persona no calculó un presupuesto en la pestaña
- **THEN** el chip no aparece
