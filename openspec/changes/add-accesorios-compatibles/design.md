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

## D5. Descuento del kit sin romper el libro
- «Armar mi kit» agrega al carrito cada producto con `kitId` y sus unidades; el pedido de cada tienda envía `kitId`
  por línea. El backend vuelve a validar: kit activo; todos sus productos activos y con existencia, y sus tiendas
  activas; cada producto del kit **de esa tienda** está en el pedido con al menos sus unidades; ninguna línea marcada
  con un producto ajeno al kit. Si no, `PARTS_KIT_NOT_FOUND`, `PARTS_KIT_UNAVAILABLE` o `PARTS_KIT_INVALID`.
- Descuento por línea = % del kit sobre el precio de las **unidades del kit** (las extra van a precio lleno). Se guarda
  en `purchase_order_item.discount` y en `purchase_order.discount_total`; `total = productos + servicios + envío −
  descuento`, y ese es el monto del cobro.
- **Lo asume Motoria**: al completarse, la línea `COMMISSION` se asienta como `−(comisión sobre precio de lista −
  descuento)`, con `rate_pct` nulo. Como `SALE` ya va por el total cobrado, el neto de la tienda es exactamente el mismo
  que sin kit (ej.: venta 439 000, kit 10 % sobre 439 000 → cobro 395 100; comisión 28 140 → asiento +15 760; neto
  395 100 + 15 760 = 410 860 = 439 000 − 28 140). Si el descuento supera la comisión, el asiento es positivo (Motoria
  paga la diferencia a la tienda en la liquidación).
- Reembolsos y `COMMISSION_REVERSAL` revierten los mismos montos, así que el neto vuelve a cero. La penalización por
  cancelar la tienda un pedido confirmado sigue siendo la comisión completa (el kit no la reduce).
- No hay tipos nuevos en el libro ni cambios a sus CHECK.
- Límite conocido: un kit de varias tiendas se valida pedido por pedido; si el comprador paga solo una tienda, esa
  tienda recibe su parte con descuento aunque nunca compre la otra. No se revalida la compatibilidad al pagar (se valida
  al mostrar el kit).

## D6. Cuota en el crédito
«Súmelo al crédito del carro» es un **estimado informativo**: cuota francesa del total del kit a la tasa anual más baja
de los productos de crédito activos en colones (`/financing/products`, público) y `DEFAULT_CREDIT_TERM` (60 meses). No
crea una solicitud ni cambia el crédito; el texto lo aclara («No es una oferta de crédito»). Si no hay productos en
colones, no se muestra.

## D7. Seguridad
Todos los endpoints nuevos llevan anotación (`@PermitAll`, `@Authenticated` o `@RolesAllowed({"BACKOFFICE","ADMIN"})`)
con `deny-unannotated-endpoints=true`; las escrituras del backoffice llevan `@Audited`. Los precios públicos son los de
la oferta (como el resto del marketplace).
