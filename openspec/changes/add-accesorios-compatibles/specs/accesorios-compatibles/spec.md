## ADDED Requirements

### Requirement: Perfil del vehículo sin datos registrales
El sistema DEBE (SHALL) calcular lo que calza para un carro de Mi Garaje del usuario, un anuncio publicado o una marca,
modelo y año escritos a mano, y NO DEBE (MUST NOT) devolver la placa, el id del carro de Mi Garaje ni datos del Registro.

#### Scenario: Carro ajeno de Mi Garaje
- **WHEN** un usuario pide `/me/parts/for-vehicle/{carId}` con el carro de otra persona
- **THEN** recibe 404 `PARTS_VEHICLE_NOT_FOUND` y nada revela que el carro existe

#### Scenario: Anuncio no publicado
- **WHEN** alguien pide `/parts/for-vehicle?listingId=` de un anuncio vendido o en borrador
- **THEN** recibe 404

#### Scenario: Sin sesión
- **WHEN** alguien sin sesión pide `/me/parts/for-vehicle/{carId}`
- **THEN** recibe 401

### Requirement: Veredicto de compatibilidad
El sistema DEBE (SHALL) clasificar cada producto como «Calza» (verde), «Calza con nota» (ámbar), «No calza» (rojo) o
«Confirme con la tienda» (gris) con razones legibles, según tracción, carrocería, medida de llanta, patrón de pernos,
centro, diámetro y offset del aro, compatibilidad declarada y la nota de ajuste de la tienda.

#### Scenario: Snorkel en un 4x4
- **WHEN** el carro es un Montero Sport 2014 con tracción 4x4 con baja y el snorkel exige 4x4 y lo declara para ese modelo
- **THEN** se muestra «✓ Calza en su Montero Sport 2014»

#### Scenario: Llanta una medida más alta
- **WHEN** el carro usa 265/65 R17 y la llanta es 265/70 R17
- **THEN** se muestra en ámbar con la diferencia de diámetro y del velocímetro

#### Scenario: Aro de otro patrón
- **WHEN** el carro usa pernos 6×139,7 y el aro es 5×114,3
- **THEN** el aro aparece en rojo «No calza: su carro usa 6×139,7» con el botón «Ver aros 6×139,7»

#### Scenario: Snorkel en un sedán 4x2
- **WHEN** el carro es tracción delantera
- **THEN** el snorkel que exige 4x4 no se lista

### Requirement: Kits de Motoria
El sistema DEBE (SHALL) mostrar un kit solo si todos sus productos están activos, con existencia y calzan en el carro,
con su precio calculado en vivo, y DEBE (MUST) aplicar el descuento del kit solo si la misma compra (un solo cobro,
aunque sean varias tiendas) lleva todos los productos del kit con al menos sus unidades; si no, todo va a precio lleno.

#### Scenario: Un producto del kit se agota
- **WHEN** las llantas del «Kit Aventura 4x4» quedan sin existencia
- **THEN** el kit deja de mostrarse y un pedido con ese kit se rechaza con `PARTS_KIT_UNAVAILABLE`

#### Scenario: Kit incompleto
- **WHEN** la compra marca el kit pero lleva 2 llantas en vez de 4
- **THEN** todas las líneas del kit van a precio lleno

#### Scenario: Pagar solo una tienda del kit
- **WHEN** el comprador paga solo el pedido de la llantera de un kit que también tiene un snorkel de otra tienda
- **THEN** ese pedido va a precio lleno

#### Scenario: Cancelar un pedido de la compra antes de pagar
- **WHEN** el comprador cancela el pedido de una tienda de una compra de kit aún sin pagar
- **THEN** se cancelan todos los pedidos de la compra, se cierra el cobro y un pago tardío se devuelve entero

### Requirement: El descuento del kit lo asume Motoria
El sistema DEBE (SHALL) cobrar al comprador el total con descuento y DEBE (MUST) asentar la comisión de modo que el neto
de la tienda sea el mismo que sin kit, sin tipos nuevos en el libro.

#### Scenario: Neto de la tienda
- **WHEN** se completa un pedido de 439 000 con 10 % de kit y comisión de 28 140
- **THEN** el libro registra `SALE` 395 100 y `COMMISSION` +15 760, y el neto de la tienda es 410 860

#### Scenario: Reembolso
- **WHEN** ese pedido se reembolsa
- **THEN** `REFUND` y `COMMISSION_REVERSAL` dejan el neto en cero

### Requirement: Administración de aros por modelo y kits
El sistema DEBE (SHALL) permitir a BACKOFFICE y ADMIN administrar los datos de aros por modelo y los kits, y DEBE
(MUST) reservar a ADMIN fijar o cambiar el descuento de un kit.

#### Scenario: Tienda o comprador
- **WHEN** un usuario con rol STORE o BUYER llama `/backoffice/parts-fit/kits`
- **THEN** recibe 403

#### Scenario: Descuento por BACKOFFICE
- **WHEN** BACKOFFICE crea un kit con descuento
- **THEN** se rechaza con `PARTS_KIT_DISCOUNT_ADMIN_ONLY`

### Requirement: Incentivo en el anuncio y en Mi Garaje
El sistema DEBE (SHALL) mostrar en la ficha de un anuncio publicado el bloque «Póngale su toque a este {modelo}» con
hasta 3 sugerencias que calzan y, si hay créditos en colones publicados, la cuota estimada que sumaría el kit al
crédito del carro, aclarando que no es una oferta de crédito; y un enlace «Accesorios para este carro» en Mi Garaje.

#### Scenario: Nada calza
- **WHEN** ningún producto calza en el carro del anuncio
- **THEN** el bloque no se muestra
