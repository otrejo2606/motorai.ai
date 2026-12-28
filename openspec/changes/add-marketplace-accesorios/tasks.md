# Tareas · add-marketplace-accesorios

- [x] V98: esquema `parts` (categorías, marcas, tiendas, productos, pedidos, libro, liquidaciones, medidas de fábrica)
      y `garage.car.tire_size`; `PARTS_ORDER` agregado a los CHECK de notificaciones y cobros sin reescribirlos
- [x] Dominio: `PartCategory` (esquema de atributos, condiciones, coincidencia TIVE), `PartOffer` (compatibilidad,
      condición, llantas), `PartsOrder` (estados, plazos, devoluciones), `PartsStore` (comisiones, pago en tienda),
      `SettlementPeriod` quincenal
- [x] Servicios: catálogo y búsqueda con facetas, contexto del carro (Mi Garaje, anuncio, TIVE), pedidos con
      `ChargePort` / `PaidServicePort`, jobs de plazo y cierre, liquidaciones, marcas con logo saneado, importación CSV
- [x] REST: `/parts`, `/me/parts/orders`, `/store-portal` (STORE), `/backoffice/parts` (BACKOFFICE, ADMIN)
- [x] `Roles.STORE`, `ChargePurpose.PARTS_ORDER`, `NotificationType.PARTS_ORDER`
- [x] Portal: inicio, categoría/búsqueda con Mi Garaje y alerta TIVE, ficha, carrito con un pago por tienda,
      «Mis pedidos», panel de la tienda, solicitud; `/llantas` redirige; enlace desde la tarjeta TIVE del anuncio
- [x] Backoffice: resumen, categorías, tiendas, productos, marcas y logos, pedidos, liquidaciones
- [x] i18n es/en (usted) y códigos de error `PARTS_*`
- [x] Demo: rol `STORE`, `llantera@motoria.demo` y `accesorios@motoria.demo`, `seed/parts.sql` (tiendas ficticias,
      52 productos, talleres aliados, pedidos, libro y una liquidación pagada), 8 logos con `ATTRIBUTION.csv`
- [x] Pruebas backend (dominio, servicios, recursos) y vitest (`parts.test.ts`)
- [ ] Facturación electrónica por tienda y envío con transportista integrado (fuera de alcance)
