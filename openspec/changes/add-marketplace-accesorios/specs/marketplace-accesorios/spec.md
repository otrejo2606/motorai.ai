## ADDED Requirements

### Requirement: Categorías administrables con atributos validados
El sistema DEBE (SHALL) guardar las categorías en base de datos (nombre es/en, ícono, orden, activa, padre/hija,
condiciones permitidas, comisión y esquema de atributos) y DEBE (MUST) validar los atributos de cada producto contra
el esquema de su categoría y de su categoría padre.

#### Scenario: Atributo requerido
- **WHEN** una tienda publica una batería sin «Grupo BCI»
- **THEN** se rechaza con `PARTS_OFFER_INVALID` y no se guarda nada

#### Scenario: Categoría inactiva
- **WHEN** el backoffice desactiva «Audio y multimedia»
- **THEN** la categoría y sus productos dejan de mostrarse en el portal y las tiendas no pueden publicar en ella

### Requirement: Condición visible y permitida por categoría
El sistema DEBE (SHALL) mostrar la condición del producto (Nuevo, Reacondicionado, Usado) y NO DEBE (MUST NOT) aceptar
un producto usado en una categoría que no lo permite ni uno reacondicionado sin garantía.

#### Scenario: Usado en frenos
- **WHEN** una tienda publica pastillas de freno usadas
- **THEN** se rechaza con `PARTS_CONDITION_NOT_ALLOWED`

### Requirement: Compatibilidad con el carro del comprador
El sistema DEBE (SHALL) marcar como compatible un producto universal o cuyo rango de marca, modelo y años incluye el
carro elegido, y DEBE (SHALL) filtrar las llantas por la medida del carro.

#### Scenario: Carro de Mi Garaje
- **WHEN** el comprador elige su Mitsubishi Outlander 2016 y activa «Compatible con su carro» en Luces
- **THEN** ve los productos universales y los hechos para Outlander 2013-2021, con la marca «Compatible» en la tarjeta

#### Scenario: Alerta TIVE
- **WHEN** la tarjeta TIVE del anuncio trae el defecto «8.3 Llantas»
- **THEN** el marketplace muestra la alerta y lleva a Llantas con la medida del carro

### Requirement: Un pedido y un pago en línea por tienda
El sistema DEBE (SHALL) crear un pedido por tienda del carrito, cobrarlo en línea con el proveedor de pagos
configurado y NO DEBE (MUST NOT) guardar datos de tarjeta.

#### Scenario: Pago aprobado
- **WHEN** el comprador paga en el checkout
- **THEN** el pedido pasa a `PAID`, se avisa a la tienda y empieza el plazo de 24 h para confirmar

#### Scenario: La tienda no confirma
- **WHEN** pasan 24 h sin confirmación
- **THEN** el pedido queda `CANCELLED`, se reembolsa el total y el inventario vuelve

#### Scenario: La tienda rechaza
- **WHEN** la tienda rechaza un pedido pagado con un motivo
- **THEN** el pedido queda `REJECTED` y se reembolsa el total

#### Scenario: Pagar en la tienda apagado
- **WHEN** la tienda no tiene «Pagar en la tienda» activado
- **THEN** el portal no ofrece esa opción y el backend rechaza el pedido con `PARTS_PAY_IN_STORE_DISABLED`

### Requirement: Devoluciones
El sistema DEBE (SHALL) aceptar la devolución del pedido completo dentro de los 7 días desde la entrega si nada se
instaló, y DEBE (SHALL) mostrar la política en la ficha y en el pedido.

#### Scenario: Producto instalado
- **WHEN** el comprador pide devolver un pedido con instalación
- **THEN** se rechaza con `PARTS_ORDER_STATE` y se le indica la garantía

### Requirement: Comisión por categoría y tienda
El sistema DEBE (SHALL) calcular la comisión sobre los productos con la tasa de la tienda para la categoría, la de la
tienda, la de la categoría o la de su padre, o el valor por defecto, en ese orden.

#### Scenario: Valores por defecto
- **WHEN** se completa un pedido con una batería y pastillas de freno de una tienda sin comisiones propias
- **THEN** la comisión es 6 % de la batería más 8 % de las pastillas

### Requirement: Liquidación quincenal a la tienda
El sistema DEBE (SHALL) liquidar cada quincena (1-15 y 16-fin de mes) las ventas completadas menos comisiones y
reembolsos, y DEBE (MUST) exigir referencia y fecha de la transferencia para marcarla pagada.

#### Scenario: Venta completada tarde
- **WHEN** un pedido entregado el 14 termina su ventana de devolución el 21
- **THEN** entra en la liquidación del 16 al fin de mes

#### Scenario: Pagada
- **WHEN** el backoffice marca una liquidación pagada con referencia «TRF-123» y fecha
- **THEN** la tienda la ve pagada en su estado de cuenta y la descarga en CSV

### Requirement: Logos de marcas de productos
El sistema DEBE (SHALL) aceptar solo PNG, JPEG o SVG saneado como logo, y DEBE (SHALL) permitir retirarlo del portal sin
borrarlo; el marketplace DEBE (MUST) mostrar el aviso legal de marcas.

#### Scenario: SVG con script
- **WHEN** el backoffice sube un SVG con `<script>`
- **THEN** se rechaza con `PARTS_LOGO_INVALID`

### Requirement: Rol de tienda aliada
El sistema DEBE (SHALL) permitir el panel de la tienda solo a usuarios con el rol `STORE` que sean operadores de una
tienda aprobada.

#### Scenario: Tienda pendiente
- **WHEN** el operador de una tienda pendiente abre el panel
- **THEN** ve el estado de su solicitud y no puede publicar productos
