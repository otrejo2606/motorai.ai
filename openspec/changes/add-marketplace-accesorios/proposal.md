# Propuesta · add-marketplace-accesorios

## Por qué
Quien compra o ya tiene un carro necesita llantas, baterías, frenos, luces y accesorios. Motoria ya conoce el carro
(Mi Garaje, el anuncio, la tarjeta TIVE con sus defectos), así que puede mostrar solo lo que le sirve y cobrar en línea
desde el primer día. Las tiendas aliadas ganan un canal de venta sin manejar cobros, y Motoria cobra una comisión.

## Qué cambia
- **Accesorios y repuestos** (`/accesorios`): inicio con buscador, cuadrícula de categorías, «Para su carro»
  (carros de Mi Garaje), destacados y marcas con logo. `/accesorios/llantas` es una categoría más; `/llantas` redirige.
- **Categorías administrables** (`parts.category`): nombre es/en, ícono, orden, activa, padre/hija, condiciones
  permitidas, comisión y un **esquema de atributos validado** (sin una tabla por categoría). 11 categorías iniciales.
- **Producto**: marca, modelo/línea, garantía, condición (Nuevo / Reacondicionado / Usado, visible siempre), fotos,
  atributos de su categoría, compatibilidad **UNIVERSAL** o por marca/modelo/rango de años del catálogo de vehículos.
  Las llantas se buscan por medida (ancho/perfil/rin) e índices de carga y velocidad.
- **«Compatible con su carro»**: filtro y marca en la tarjeta para el carro elegido de Mi Garaje o del anuncio. La
  alerta TIVE (p. ej. «8.3 Llantas») lleva a la categoría que corresponde (llantas, frenos, luces).
- **Tiendas aliadas** (rol Keycloak `STORE`): solicitud desde el portal, aprobación en el backoffice, panel con
  perfil, productos (formulario y CSV), pedidos y estado de cuenta.
- **Pago en línea desde el inicio** con el módulo de pagos existente (`ChargePort`, agnóstico al banco/adquirente):
  carrito con **un pedido y un pago por tienda**; Motoria recauda. Estados `PENDING_PAYMENT → PAID → CONFIRMED →
  DELIVERED → COMPLETED`, o `REJECTED / CANCELLED / EXPIRED / RETURNED / REFUNDED` con reembolso automático.
- **Liquidación quincenal** a cada tienda: ventas completadas − comisión − reembolsos; el backoffice registra la
  transferencia (referencia y fecha) y descarga el CSV.
- **Instalación** en la tienda (cobrada con el producto) o solicitud de cita en un **taller aliado** (se registra; el
  taller cobra fuera del pedido).
- **Backoffice** «Accesorios y repuestos»: resumen, categorías, tiendas (aprobar, suspender, comisiones por tienda y
  categoría, operadores), productos (bloquear, patrocinar), marcas (logo con validación y saneamiento de SVG,
  interruptor para retirarlo), pedidos (devolución, reembolso) y liquidaciones.
- **Aviso legal** en el marketplace: «Las marcas y logotipos pertenecen a sus respectivos dueños; su uso es solo para
  identificar los productos. Precios y disponibilidad los confirma cada tienda.»

## Impacto
- Backend: módulo `ai.motoria.parts` (esquema `parts`, migración V98), `ChargePurpose.PARTS_ORDER`,
  `NotificationType.PARTS_ORDER`, `Roles.STORE`, medida de llanta en `garage.car`.
- Portal: rutas `/accesorios/*`, `/tienda`, `/tienda/solicitud`; menú «Accesorios y repuestos», «Mis pedidos».
- Backoffice: página `/accesorios`.
- Demo: realm con `STORE`, `llantera@motoria.demo` y `accesorios@motoria.demo`; `seed/parts.sql`.

## Fuera de alcance
- Calificaciones de tiendas (no hay sistema de reseñas), envío con transportista integrado, agenda pública de talleres,
  facturación electrónica de la tienda (la emite cada tienda), devoluciones parciales de un pedido.
