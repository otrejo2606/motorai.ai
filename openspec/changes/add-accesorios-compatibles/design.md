# Diseño · add-accesorios-compatibles

## D1. Perfil del vehículo sin datos registrales
`VehicleFitService` arma un perfil con marca, modelo, año, tracción, carrocería, medida de llanta, patrón de pernos y
centro. Nunca devuelve la placa, el id del carro de Mi Garaje ni datos del Registro. Orígenes:
- **Mi Garaje** (`/me/parts/for-vehicle/{carId}`, autenticado): solo los carros del usuario; uno ajeno o inexistente
  responde 404 `PARTS_VEHICLE_NOT_FOUND` (no se revela que existe).
- **Anuncio** (`/parts/for-vehicle?listingId=`): solo anuncios `PUBLISHED`; los demás, 404.
- **Manual** (`/parts/for-vehicle?make=&model=&year=&drivetrain=&bodyType=&tireSize=`): se valida marca, que el modelo
  sea de la marca, año, tracción y medida; si falta todo, 400 `PARTS_VEHICLE_INVALID`.
Los carros de Mi Garaje no guardan tracción ni carrocería: salen de `parts.wheel_spec` del modelo, o el dueño las
indica en la página (parámetro `drivetrain`). La medida sale de Mi Garaje, del anuncio, de `parts.fitment` o de
`wheel_spec`. «¿Cómo sabemos que calza?» muestra de dónde salió cada dato.

## D2. Motor puro de compatibilidad
`CompatibilityEngine.check(vehículo, oferta, esAro)` no toca la base de datos. Reglas:
- **Tracción**: `FOUR_BY_FOUR` = `FOUR_WD|FOUR_WD_NO_LOW`; `LOW_RANGE` = `FOUR_WD`; `AWD_OR_4X4` = `AWD|FOUR_WD|FOUR_WD_NO_LOW`.
- **Carrocería**: lista vacía = todas.
- **Llantas**: misma medida → verde; otro rin → rojo; diámetro total con diferencia > 4 % → rojo; si no, ámbar con
  los mm de diferencia y el error del velocímetro.
- **Aros** (con `boltPattern`): patrón distinto → rojo; centro menor → rojo; mayor → ámbar (aro centrador); diámetro
  distinto al de la llanta de fábrica → ámbar; offset fuera del rango de fábrica → ámbar.
- **Resto**: universal → verde; compatibilidad declarada que incluye el carro → verde; para otros modelos → rojo; sin
  declarar → gris «Confirme con la tienda».
- La nota de ajuste de la tienda siempre vuelve ámbar lo que calza.
Precedencia: `NO_FIT` > `UNKNOWN` > `FITS_WITH_NOTE` > `FITS`.

## D3. Qué se lista
Por sección se listan los productos que calzan (verde o ámbar) y los grises con información parcial del carro; los
grises «sin declarar» y los rojos no se listan, salvo hasta 4 aros rojos en la primera página de «Aros» para enseñar el
patrón de pernos («Ver aros 6×139,7»). Orden: verde, ámbar, gris, patrocinado, precio. La búsqueda corre en memoria
sobre las ofertas activas, como `/parts/products`, por eso no lleva `@DailyQuota` (mismo costo que el buscador
público ya existente).

## D4. Kits curados
`parts.kit` guarda nombre, descripción, descuento (0–25 %), activo, objetivo (tracción, carrocerías, marca, modelo,
años), orden y hasta 12 productos con cantidad. Precio **en vivo** con el precio actual de cada oferta. Un kit se
muestra para un vehículo solo si todos sus productos están activos, con existencia suficiente, su tienda activa y cada
uno calza (verde o ámbar). BACKOFFICE crea y edita kits; fijar o cambiar el descuento es solo de ADMIN
(`PARTS_KIT_DISCOUNT_ADMIN_ONLY`), igual que las comisiones.

## D5. Descuento del kit: solo con el kit completo en una compra, sin romper el libro
- **Una compra, un cobro.** «Armar mi kit» agrega al carrito cada producto con `kitId` y sus unidades. Si el kit trae
  productos de varias tiendas, el carrito las junta en «Su kit completo» y las paga con
  `POST /me/parts/orders/purchase`: un pedido por tienda (como siempre) y **un solo cobro** por la suma, con
  `purchase_order.purchase_id` como agrupador y referencia del cobro. Solo en línea (no hay «pagar en la tienda» para una
  compra de varias tiendas). Un kit de una sola tienda se compra con el pedido normal.
- **Completo o precio lleno.** El backend junta las líneas marcadas de toda la compra: si están todos los productos del
  kit, de todas sus tiendas, con al menos sus unidades, cada línea lleva su descuento; si falta alguno o hay menos
  unidades, **todas** las líneas del kit van a precio lleno y pierden la marca. Pagar el pedido de una sola tienda nunca
  da descuento.
- **Kit no disponible = error claro.** Kit inactivo o inexistente → `PARTS_KIT_NOT_FOUND`; algún producto del kit
  pausado, agotado (existencia menor que la del kit) o de una tienda inactiva → `PARTS_KIT_UNAVAILABLE`; una línea
  marcada con un kit al que no pertenece → `PARTS_KIT_INVALID`. No se aparta existencia ni se abre cobro.
- **Todo o nada al pagar.** El pago de la compra marca pagados todos sus pedidos a la vez. Si el comprador cancela un
  pedido de la compra antes de pagar, se cancelan todos y se cierra el cobro (`closePending`); si igual llega un pago, o
  alguno de los pedidos ya no está pendiente, no se marca ninguno, los demás vencen y el módulo de pagos devuelve el
  cobro entero. Ningún pedido se queda con el descuento sin el resto.
- **Después de pagar**, cada pedido sigue su vida: si una tienda rechaza o cancela, o hay devolución, se reembolsa
  **solo ese pedido** (`refundPaid(cobro, total del pedido)`); los demás conservan su descuento porque el comprador sí
  pagó el kit completo (la falla no es suya).
- Descuento por línea = % del kit sobre el precio de las **unidades del kit** (las extra van a precio lleno). Se guarda
  en `purchase_order_item.discount` y en `purchase_order.discount_total`; `total = productos + servicios + envío −
  descuento`.
- **Lo asume Motoria**: al completarse cada pedido, `COMMISSION` se asienta como `−(comisión sobre precio de lista −
  descuento)`, con `rate_pct` nulo. Como `SALE` va por el total cobrado del pedido, el neto de cada tienda es el mismo
  que sin kit (ej.: llantera 439 000, kit 10 % → cobro 395 100, comisión 28 140 → asiento +15 760, neto 410 860 =
  439 000 − 28 140; tienda 4x4 189 000 → 170 100, comisión 18 900 − 18 900 = 0, neto 170 100). Las ventas de la compra
  suman exactamente el cobro único.
- Reembolsos y `COMMISSION_REVERSAL` revierten los mismos montos; la penalización por cancelar la tienda un pedido
  confirmado sigue siendo la comisión completa. No hay tipos nuevos en el libro ni cambios a sus CHECK.
- No se revalida la compatibilidad del vehículo al pagar (se valida al mostrar el kit); sí la disponibilidad.

## D6. Cuota en el crédito
«Súmelo al crédito del carro» es un **estimado informativo**: cuota francesa del total del kit a la tasa anual más baja
de los productos de crédito activos en colones (`/financing/products`, público) y `DEFAULT_CREDIT_TERM` (60 meses). No
crea una solicitud ni cambia el crédito; el texto lo aclara («No es una oferta de crédito»). Si no hay productos en
colones, no se muestra.

## D7. Seguridad
Todos los endpoints nuevos llevan anotación (`@PermitAll`, `@Authenticated` o `@RolesAllowed({"BACKOFFICE","ADMIN"})`)
con `deny-unannotated-endpoints=true`; las escrituras del backoffice llevan `@Audited`. Los precios públicos son los de
la oferta (como el resto del marketplace).
