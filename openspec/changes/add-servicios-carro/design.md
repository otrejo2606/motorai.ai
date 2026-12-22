# Diseño · add-servicios-carro

## D1. Módulo y esquema propios
`ai.motoria.carservice` con esquema `servicios` (V112). Habla con los demás módulos solo por puertos de
`common.port`: `PartnerAgendaPort` (agenda y fichas de aliados), `ServiceBookingLoadPort` (la carga de servicios que la
agenda suma a las citas de inspección), `PartsForServicesPort` (productos, kits y pedidos de Accesorios),
`InspectionDamageQuotePort` (daños del informe IA del dueño), `SellerListingsPort` (anuncio publicado del vendedor),
`CarServiceCatalogPort` (servicios para el kit), `ChargePort`/`PaidServicePort` (cobros) y `MediaPort` (fotos).
Sin FK entre esquemas; las referencias son UUID.

Categorías del servicio y qué aliado las publica:

| Aliado (`PartnerKind`) | Categorías |
| --- | --- |
| DETAILING | DETAILING, PHOTO_SESSION |
| CAR_WASH | DETAILING |
| BODY_PAINT | BODY_PAINT |
| WRAP | WRAP |
| TINT_PPF | TINT_PPF |
| WORKSHOP | INSTALLATION, BODY_PAINT |
| PHOTO_CENTER | PHOTO_SESSION |

`BODY_PAINT` y `WRAP` se cotizan (modo QUOTE); las demás se reservan directo (BOOK).

## D2. Tamaño del vehículo
Cinco tamaños: `COMPACT`, `SEDAN`, `SUV`, `LARGE` (SUV grande o pickup) y `VAN`. Mapeo desde el tipo de carrocería:

| Carrocería | Tamaño |
| --- | --- |
| HATCHBACK, COUPE, CONVERTIBLE | COMPACT |
| SEDAN, WAGON | SEDAN |
| CROSSOVER | SUV |
| SUV | LARGE con 7 o más asientos; si no, SUV |
| PICKUP, TRUCK | LARGE |
| VAN, MINIVAN, MICROBUS, CAMPER_VAN | VAN |

Decisión conservadora: un SUV sin número de asientos conocido es `SUV` (el precio menor); el cliente puede elegir el
tamaño a mano y el aliado lo confirma al recibir el carro. El vehículo sale de Mi Garaje (solo del dueño), de un
anuncio publicado o del tamaño elegido; el tamaño a mano manda.

## D3. Reservas en la agenda del aliado
Una reserva ocupa una hora de inicio en la misma agenda del aliado que las citas de inspección: mismos días, horario,
bahías y capacidad diaria (`PartnerDirectoryService` suma la carga de servicios). La hora se retiene mientras el cobro
está pendiente (hasta su vencimiento + 5 min); sin pago se libera (job cada 5 min). Cancelación del cliente: pagada,
hasta 24 h antes con reembolso; pendiente, si no es parte de una compra con productos.

## D4. Cobro y comisión
Propósito nuevo `CAR_SERVICE`; la referencia es la reserva o el `purchaseId` (pack o producto con instalación). El
monto lo calcula el servidor (`PriceBreakdown`): precio del tamaño + recargo a domicilio − descuento. La comisión de
Motoria es por categoría (12 % por defecto, máx. 50 %). **Los descuentos salen de la comisión de Motoria**: el pago al
aliado es el mismo con o sin descuento. Al confirmarse el pago (`onPaid`) todas las reservas del grupo deben seguir
pendientes con ese cobro y los pedidos de productos deben aceptarlo; si no, se liberan y el cobro se reembolsa.

## D5. Descuentos
- Pack mixto: el `discountPct` del kit (máx. 25 %), solo comprando el pack completo (todos sus productos y todos sus
  servicios con cita). Falta una cita o un producto → `SERVICES_PACK_INCOMPLETE` / `SERVICES_PACK_UNAVAILABLE`.
- Vendedor: DETAILING y PHOTO_SESSION con un anuncio publicado (`seller_discount_pct`, 10 % por defecto, máx. 25 %).
- No se acumulan: en un pack vale el del pack.

## D6. Cotizaciones
- Latonería: 3 a 6 fotos propias confirmadas (`MediaKind.SERVICE_PHOTO`, privadas) o 1 desde un hallazgo del informe
  IA propio; cantón obligatorio. Va a los talleres activos con servicio BODY_PAINT dentro del radio (40 km), los más
  cercanos primero (máx. 5). Sin talleres → `SERVICES_NO_PARTNERS_NEARBY`.
- Wrap: al aliado del servicio, con color y acabado publicados.
- Plazo para responder configurable (24 h); con respuestas, la solicitud sigue abierta 14 días para elegir.
- Límites: 3 solicitudes abiertas por cliente y cuota diaria `service-quote-requests` (5).
- El aliado ve solo las solicitudes que le llegaron, sin nombre ni contacto del cliente; los ve al confirmarse el pago.
- Aceptar usa el precio cotizado y reserva en la agenda del aliado; las otras respuestas quedan «no elegidas». Si el
  cobro no se paga, la solicitud y sus respuestas se reabren.

## D7. Polarizado
Motoria no afirma límites legales de polarizado. `tint_info_text` y `tint_info_source` están vacíos; el ADMIN puede
cargar un texto informativo y es obligatorio con su fuente. Sin texto, el portal dice que consulte la normativa
vigente con el aliado.

## D8. Packs mixtos sobre `parts.kit`
`parts.kit.services` (jsonb, lista de ids de servicios). Un kit con servicios es mixto: no se ofrece en «Accesorios
para su carro» (se vende solo completo en `/servicios`). Los productos se colocan como pedidos de Accesorios unidos a
la compra (`purchase_id`), sin cobro propio; el cobro único de servicios los paga.

## D9. Seguridad (informe OWASP 2026-12)
- Reservas, cotizaciones y fotos: solo el dueño; un id ajeno responde 404 (sin IDOR ni enumeración).
- El aliado opera solo sus aliados (los operadores del aliado); una reserva o cotización ajena responde 404.
- Montos siempre del servidor; el cliente nunca envía precios.
- `@DailyQuota` en reservas/compras (20) y solicitudes de cotización (5).
- Escrituras del backoffice `@Audited`; los parámetros solo ADMIN.

## D10. Migración
V112 (V109 tipo de cambio, V110 valor fiscal y V111 avatares existen o existirán). Los CHECK de `charge.purpose` y
`notification.type` se amplían leyendo `pg_get_constraintdef`, como V98/V101/V102, de forma idempotente. En bases
que ya aplicaron V112 antes que V110/V111, Flyway necesita `outOfOrder` para aplicar las anteriores.
