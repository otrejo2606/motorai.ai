# «Verificar otro carro» como orden pagada

Parte de la rama `feat/catalogo-vehiculos`. Hoy `/verificar` es una página estática que solo abre WhatsApp: la solicitud no queda registrada, no se cobra y no hay forma de entregar ni compartir el resultado.

## Why

«Verificar otro carro» (modelo comercial, punto 6) es un servicio con costo directo para Motoria (consulta registral, análisis, taller aliado). Regla del dueño: «no podemos perder dinero». El servicio debe cobrarse antes de prestarse, seguirse en el backoffice y entregarse como un informe que el comprador pueda compartir.

## What Changes

- **Módulo nuevo `verification`**: orden con código `VER-XXXXX`, placa normalizada (misma regla que `normalizePlate` del portal), enlace opcional del anuncio en otro sitio, nivel `BASIC` (expediente digital: registro + revisión visual con IA) o `FULL` (evaluación completa: + revisión mecánica presencial con un aliado), datos de contacto y la declaración de autorización del propietario (obligatoria para `FULL`).
- **Pago primero** con el puerto de cobros de `add-cobros-motoria` (propósito `VERIFICATION_ORDER`): la orden nace `PENDING_PAYMENT` y pasa a `PAID` solo cuando el proveedor confirma; sin pago se cancela; un pago que llega tarde se reembolsa. El precio sale de la configuración (USD 29 y USD 99) y nunca del cliente.
- **Estados**: `PENDING_PAYMENT → PAID → IN_PROGRESS → (WAITING_OWNER, solo FULL) → DELIVERED`, o `CANCELLED` (sin pago) / `REFUNDED` (no se pudo entregar; solo el `ADMIN`).
- **Bandeja del backoffice**: tomar la orden, consultar el Registro Nacional con el módulo `vehicle` (reutiliza datos recientes), asignar el taller aliado, esperar al propietario, vincular una inspección existente, registrar resultados y entregar. Reembolso con motivo.
- **Informe compartible**: enlace `/informe/:token` con token aleatorio de 256 bits (solo se guarda su SHA-256), vencimiento configurable (30 días), un enlace nuevo reemplaza al anterior, `noindex` y `no-store`.
- **Portal**: `/verificar` con formulario real (WhatsApp queda como alternativa), `/mis-verificaciones` con el avance y el enlace para compartir, `/informe/:token` público de solo lectura. Avisos al solicitante (`VERIFICATION_ORDER`).

## Impact

- Specs: capacidad nueva `orden-verificacion`.
- Código: módulo `verification`; `ChargePurpose.VERIFICATION_ORDER`; `ChargePort.refundPaid`; `VehicleRegistryPort.checkForVerification`; tipo de aviso nuevo; paquetes `api`, `ui`, `i18n` y ambos portales.
- Base de datos: **V73** (esquema `verification`, propósito de cobro y tipo de aviso).
- API nueva: `GET /verification-orders/offers` (público), `POST/GET /verification-orders`, `GET /verification-orders/{id}`, `POST /verification-orders/{id}/cancel`, `GET /verification-orders/{id}/report`, `POST|DELETE /verification-orders/{id}/share-link`, `GET /verification-reports/{token}` (público), y `/backoffice/verification-orders/**`.
