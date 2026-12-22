# Propuesta · add-accesorios-compatibles

## Por qué
El marketplace de accesorios ya vende llantas, aros y accesorios, pero el comprador tiene que adivinar qué le calza a
su carro. Motoria ya conoce el carro (Mi Garaje, el anuncio publicado, la ficha del modelo), así que puede mostrarle
solo lo que calza —snorkel, bumper o winche si es 4x4, sus llantas, aros de su patrón de pernos— y empujar la venta con
kits armados y con la cuota que sumaría al crédito del carro. Más ventas para las tiendas aliadas y más comisión, sin
devoluciones por piezas que no calzan.

## Qué cambia
- **«Accesorios para su carro»** (`/accesorios/para-su-carro`): el comprador elige un carro de Mi Garaje o escribe
  marca, modelo, año (tracción y medida opcionales), o llega desde un anuncio publicado. Tarjeta oscura del vehículo con
  chips (tracción, carrocería, llanta, pernos), pestañas con conteos (4x4 y off-road, Llantas, Aros, Iluminación,
  Protección, Interior, Mantenimiento) y etiquetas **verde** «Calza en su …», **ámbar** «Calza con nota» (nivelación,
  aro centrador, uso fuera de carretera), **roja** «No calza: su carro usa 6×139,7» (solo aros, con «Ver aros 6×139,7»)
  y **gris** «Confirme con la tienda». Recuadros «¿Cómo sabemos que calza?» y «Cómo funciona».
- **Motor de compatibilidad** puro (`CompatibilityEngine`): `FITS`, `FITS_WITH_NOTE`, `NO_FIT`, `UNKNOWN`, con razones
  traducibles (tracción, carrocería, medida de llanta con diferencia de diámetro y velocímetro, patrón de pernos, centro,
  diámetro y offset del aro, compatibilidad declarada).
- **Datos de aros por modelo** (`parts.wheel_spec`): patrón de pernos, centro, offset, tracción, carrocería y llanta de
  fábrica por marca/modelo/años; los administra BACKOFFICE/ADMIN.
- **Requisitos del producto**: tracción que exige (`4x4`, `4x4 con baja`, `AWD o 4x4`), carrocerías y nota de ajuste en
  el formulario de la tienda y en el CSV (`traccion`, `carrocerias`, `nota_ajuste`). Nueva categoría «4x4 y off-road»
  y atributo `centerBore` en aros.
- **Kits de Motoria** (`parts.kit`): combos curados en el backoffice con precio en vivo; se muestran solo si todos sus
  productos están activos, con existencia y calzan. «Armar mi kit» paga el kit en **una compra**: un pedido por tienda
  y un solo cobro (`POST /me/parts/orders/purchase`); el descuento vale solo con el kit completo y lo **asume Motoria de
  su comisión**.
- **Ficha del anuncio**: bloque «Póngale su toque a este {modelo}» con 3 sugerencias y «Súmelo al crédito del carro
  +₡X/mes» (estimado con la tasa más baja publicada en colones a 60 meses).
- **Mi Garaje**: botón «Accesorios para este carro» (la dirección lleva el id del carro, nunca la placa).
- **Endpoints**: `GET /parts/for-vehicle` (público: anuncio publicado o marca/modelo/año), `GET
  /me/parts/for-vehicle/{carId}` (solo el dueño), `/backoffice/parts-fit/wheel-specs` y `/backoffice/parts-fit/kits`
  (BACKOFFICE, ADMIN).

## Impacto
- Migración `V108__accesorios_compatibles.sql`: tablas `parts.wheel_spec` y `parts.kit`; columnas `required_drive`,
  `body_types`, `fit_note` en `parts.offer`; `discount_total` y `purchase_id` en `parts.purchase_order`; `kit_id` y `discount` en
  `parts.purchase_order_item`; categoría `off-road`; `centerBore` en el esquema de aros. No cambia ningún CHECK
  existente (los tipos del libro siguen siendo `SALE`, `COMMISSION`, `REFUND`, `COMMISSION_REVERSAL`).
- Seed `deploy/demo/seed/accesorios-compatibles.sql` (después de `parts.sql`), ilustraciones SVG en
  `portal-cliente/public/demo/accesorios/`.
- Sin servicios externos nuevos ni llamadas a terceros.
