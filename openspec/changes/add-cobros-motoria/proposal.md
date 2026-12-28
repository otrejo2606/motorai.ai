# Cobros de las tarifas de Motoria (F5a)

Primera parte de **F5** (design D6 de `define-plataforma-motoria`): cobrar en línea las tarifas propias de Motoria antes de prestar los servicios que le cuestan dinero. Parte de la rama `feat/catalogo-vehiculos` (F1, F2, F3 y el catálogo). Decisión del dueño del 2026-12-12: "no podemos perder dinero".

## Why

Hoy dos servicios le cuestan a Motoria y no se cobran:

- **"Que Motoria lo obtenga"**: un operador compra el informe registral del vehículo. La tarifa se configura y se muestra (`MOTORIA_REGISTRY_REQUEST_FEE`), pero el cobro quedó fuera de F1 (puerta 0.5).
- **Certificación**: el aliado cobra por la sesión y la revisión mecánica, y el análisis con IA tiene costo. Las tarifas existen (`MOTORIA_INSPECTION_FEE_REMOTE` y `MOTORIA_INSPECTION_FEE_PARTNER`), pero "el cobro no está en F2" (design de `add-inspeccion-ia-certificacion`, D11).

Cada solicitud gratuita es una pérdida directa. Este change hace que el servicio se preste **solo después** del pago confirmado por el proveedor. La custodia del precio de venta entre comprador y vendedor no entra aquí: sigue en F5 detrás de las puertas 5.3 (entidad financiera) y D7.4 (SUGEF), porque la spec base prohíbe que Motoria custodie fondos de terceros por sí misma.

## What Changes

- **Módulo nuevo `payment`**: cobros (`payment.charge`) con monto y moneda fijados al abrirse, estados `PENDING`, `PAID`, `FAILED`, `EXPIRED`, `REFUND_PENDING` y `REFUNDED`, y la bitácora de eventos del proveedor (`payment.provider_event`), cada uno procesado una sola vez.
- **Proveedor detrás de un puerto** (`PaymentGateway`): checkout alojado, de modo que Motoria nunca ve datos de tarjeta, webhooks firmados y reembolsos por API. Hoy solo existe el adaptador `sandbox` (desarrollo y pruebas), que se rechaza en producción. El adaptador real se escribe cuando el dueño firme con un proveedor (puerta 0.2).
- **Reglas para no perder dinero**: sin proveedor configurado, los servicios con tarifa no se ofrecen. El monto sale de la configuración y nunca del cliente. Un pago se acepta solo si el proveedor informa exactamente el monto y la moneda del cobro. El dinero que no compra un servicio (pago tardío, monto distinto, solicitud cancelada entretanto) se devuelve y el reembolso se reintenta hasta que el proveedor lo acepte. Un segundo pago con otro monto sobre un cobro ya pagado va a conciliación manual.
- **Informe registral**: la solicitud nace en `AWAITING_PAYMENT` y solo pasa a la cola del backoffice (`PENDING`) cuando se paga; si vence o se rechaza el pago, se cancela.
- **Certificación**: con tarifa, la inspección nace en `AWAITING_PAYMENT`. Al pagarse, la modalidad remota toma las fotos actuales del anuncio y pasa al análisis, y la del aliado pasa a esperar la cita. Sin pago, se cancela. Sin tarifa, el piloto gratuito sigue igual.
- **Frontend**: página de pago del portal (`/payments/:chargeId`) con estado en vivo y, en desarrollo, pago simulado. Certificación y venta llevan a pagar. Bandeja de cobros en el backoffice, con reembolso solo para el `ADMIN` y motivo obligatorio. Textos en español e inglés.

### Requirements de la base cubiertos

| Capacidad | Implementa | Difiere |
|---|---|---|
| `traspaso-notarial` Costos transparentes y pagos | Tarifa de Motoria por servicio, mostrada antes de aceptar y cobrada en línea | Impuesto de traspaso, timbres y honorarios del expediente (F5b, `add-traspaso-notarial-digital`) |
| `traspaso-notarial` Pago protegido | — | Custodia del precio de venta (puertas 5.3 y D7.4) |
| `inspeccion-ia` y `red-aliados` (tarifa de certificación) | Cobro previo a la inspección | Liquidación al aliado (requiere el contrato con el aliado y la facturación) |

## Impact

- Specs: capacidad nueva `cobros-motoria`.
- Código: módulo `payment`; puertos `ChargePort` y `PaidServicePort` en `common`; cambios en `vehicle` (solicitud del informe) e `inspection` (inspección), en los paquetes de frontend `api` e `i18n` y en los portales.
- Base de datos: rango reservado **V60 a V79** para F5; usa **V60** (esquema `payment`, estado `AWAITING_PAYMENT` y `charge_id` en `vehicle.registry_request` e `inspection.inspection`).
- API nueva: `GET /payments/charges/{id}` (pagador o backoffice), `POST /payments/charges/{id}/sandbox-complete` (solo con el proveedor de desarrollo), `POST /payments/webhooks/{provider}` (público, firmado), `GET /admin/payments/charges` (`BACKOFFICE` y `ADMIN`) y `POST /admin/payments/charges/{id}/refund` (`ADMIN`). Las respuestas de crear una solicitud de informe o una inspección agregan `chargeId` y `checkoutUrl`.
- Comportamiento que cambia: con tarifa configurada y sin proveedor, "que Motoria lo obtenga" y la certificación dejan de ofrecerse. Antes se prestaban sin cobrar.
