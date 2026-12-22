# Diseño · add-marketplace-accesorios

Las decisiones marcadas **(configurable)** se cambian en `application.properties` / variables de entorno sin tocar
código; las comisiones y categorías, desde el backoffice.

## D1. Un módulo, un esquema
`ai.motoria.parts` con el esquema `parts`: `category`, `brand`, `store`, `store_operator`, `offer`, `purchase_order`,
`purchase_order_item`, `ledger_entry`, `settlement`, `fitment`. Habla con otros módulos solo por puertos de
`ai.motoria.common.port` (`ChargePort`, `PaidServicePort`, `NotificationPort`, `MediaPort`, `GarageVehiclesPort`,
`TiveDefectSignalPort`).

## D2. Categorías y atributos sin tablas por categoría
Cada categoría guarda `attribute_schema` (JSON): clave, etiquetas es/en, tipo `TEXT | INTEGER | NUMBER | BOOLEAN |
ENUM`, requerido, mínimo/máximo, opciones, unidad y si es filtrable. Los atributos del producto (`offer.attributes`,
mapa texto→texto) se validan contra el esquema efectivo: el de la categoría más el de su padre. Los filtrables se
ofrecen como facetas con conteo. `tire_sizing` marca la categoría que se busca por medida (llantas). `tive_match`
lista los fragmentos de código o grupo TIVE que llevan a la categoría.

## D3. Compatibilidad
`universal = true` o una lista `compat` de `{make, model?, from?, to?}` con los códigos del catálogo de vehículos
(`TOYOTA`, `TOYOTA.COROLLA`). Un producto le sirve a un carro si es universal o algún rango coincide en marca, modelo
(si lo trae) y año. Las llantas no usan `compat`: se comparan por medida, tomada del carro de Mi Garaje
(`garage.car.tire_size`), de `parts.fitment` (medida de fábrica por modelo y años) o elegida a mano.

## D4. Condición
`NEW` y `REFURBISHED` en todas las categorías; `REFURBISHED` exige garantía en meses. `USED` solo donde la categoría
lo permite (iniciales: aros, audio, exterior, interior). La condición se ve siempre en la tarjeta, la ficha y el pedido.

## D5. Pago en línea, agnóstico al banco
El carrito agrupa por tienda; cada grupo crea **un pedido y un cargo** (`ChargeRequest` con propósito `PARTS_ORDER`)
y el comprador paga en el checkout del proveedor configurado (CyberSource o el sandbox del demo); Motoria no ve ni
guarda datos de tarjeta. `PaidServicePort` recibe el pago confirmado: el pedido pasa a `PAID` y la tienda tiene
**24 h (configurable)** para confirmar. Sin confirmación, el job lo cancela y pide el reembolso total
(`ChargePort.refundPaid`). Si el cargo vence sin pagarse, el pedido queda `EXPIRED` y libera el inventario.
«Pagar en la tienda» (`store.pay_in_store`) es opcional por tienda, apagado por defecto; esos pedidos nacen
`RESERVED` y la comisión queda como deuda de la tienda.

## D6. Estados del pedido
`PENDING_PAYMENT → PAID → CONFIRMED → DELIVERED → COMPLETED`. Desde `PAID` la tienda puede rechazar (`REJECTED`) y el
comprador cancelar (`CANCELLED`), ambos con reembolso automático. Tras `DELIVERED` corre la ventana de devolución; al
terminar, el job marca `COMPLETED` y asienta `SALE` y `COMMISSION` en el libro de la tienda. El inventario se aparta
al crear el pedido y vuelve si no se concreta.

## D7. Devoluciones
**7 días (configurable)** desde la entrega para productos no instalados y en su empaque; el pedido completo (no hay
devoluciones parciales). Lo instalado sigue la garantía del fabricante/tienda. La política se ve en la ficha y en el
pedido. Un reembolso posterior a `COMPLETED` (lo hace el backoffice) asienta `REFUND` y `COMMISSION_REVERSAL` en la
siguiente liquidación.

## D8. Comisión
Por defecto, según la categoría: **6 %** llantas, aros y baterías; **8 %** aceites y filtros, frenos y luces; **10 %** el
resto (`motoria.parts.commission.default-pct`). Se busca en este orden: comisión de la tienda para la categoría →
comisión general de la tienda → comisión de la categoría (o de su padre) → valor por defecto. Se calcula sobre los
productos (`commission.base=PRODUCTS`); instalación, alineación y envío van íntegros a la tienda.

## D9. Liquidación quincenal
Periodos del 1 al 15 y del 16 al fin de mes (`settlement.frequency=SEMIMONTHLY`, hora de Costa Rica). Entra una venta
cuando el pedido está `COMPLETED` (ya pasó la ventana de devolución); lo que se completa tarde entra en el siguiente
periodo. El job del día 1 y 16 (y el botón del backoffice) genera una liquidación por tienda con ventas, comisiones,
reembolsos y neto; el backoffice la marca pagada con referencia y fecha de la transferencia. Un neto negativo
significa que la tienda le debe a Motoria (comisiones de pedidos pagados en tienda).

## D10. Instalación
Si la tienda instala, el precio de instalación (y alineación en llantas) se cobra con el producto. «Taller aliado»
registra el taller y la fecha preferida en el pedido; el taller cobra aparte. No se agenda en línea porque no hay
agenda pública de talleres.

## D11. Marcas y logos
`parts.brand` con logo opcional subido desde el backoffice: PNG, JPEG (se vuelve a escribir como PNG) o SVG de hasta 256 KB, tipo por firma, SVG saneado
(sin scripts, manejadores, `foreignObject`, referencias externas ni entidades). El interruptor `logo_enabled` retira
el logo sin borrarlo. Sin logo, se muestra el nombre. Demo: 8 logos de Wikimedia Commons con `ATTRIBUTION.csv`.

## D12. Patrocinio y orden
Un producto patrocinado (con fechas) aparece primero, como máximo uno por búsqueda, marcado «Patrocinado». «Más
vendida» sale de las ventas de los últimos 90 días. Orden por precio (en llantas, «precio por 4 instaladas»),
novedad o relevancia.

## D13. Notificaciones
`PARTS_ORDER` a la tienda (pedido pagado, por confirmar) y al comprador (confirmado, rechazado, entregado,
reembolsado). La migración agrega el valor a `notification_type_ck` y `charge_purpose_ck` sin reescribir la lista
(bloque `DO` que lee la definición actual), para no pisar valores de otros cambios.
