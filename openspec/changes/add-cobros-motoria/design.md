# Design: cobros de las tarifas de Motoria

## D1. Alcance y límites

Solo las tarifas **propias** de Motoria por servicios que le cuestan dinero: el informe registral y la certificación. Motoria cobra por algo que vende; no recibe dinero para un tercero. La custodia del precio de venta, los impuestos y timbres del traspaso, la liquidación a aliados y notarios y la facturación electrónica son otras partes de F5 y dependen de puertas del dueño (tasks sección 0).

## D2. Cobro antes del servicio

1. El vendedor acepta la tarifa mostrada (`acceptedFee` igual a la configurada, como en F1 y F2).
2. El módulo del servicio crea su registro en `AWAITING_PAYMENT` y pide un cobro por `ChargePort.open`, en la **misma transacción**. Si el proveedor no responde, se revierte todo (`PAYMENT_PROVIDER_UNAVAILABLE`) y no queda nada a medias.
3. El portal lleva al pagador al checkout alojado del proveedor. Solo se navega a https o al mismo origen (`safeCheckoutUrl`).
4. El proveedor avisa por webhook firmado. `ChargeService.process` registra el evento (único por proveedor y `event_id`), bloquea el cobro (`PESSIMISTIC_WRITE`) y, si el monto y la moneda coinciden, lo marca `PAID` y llama a `PaidServicePort.onPaid` del módulo dueño, en la **misma transacción**. Si el módulo falla, no se registra nada y el proveedor reenvía el evento.
5. Si el checkout vence (`motoria.payment.checkout-ttl`, 30 minutos por defecto) o el pago se rechaza, el cobro pasa a `EXPIRED` o `FAILED` y el módulo libera su registro (`onUnpaid`): la solicitud se cancela y el anuncio puede pedir otra.

## D3. Dinero que no compra un servicio

| Caso | Resultado |
|---|---|
| Monto o moneda distintos sobre un cobro pendiente, vencido o fallido | Se libera la solicitud si estaba pendiente; `REFUND_PENDING` y reembolso |
| Pago después de vencer o de fallar | `REFUND_PENDING` y reembolso; el servicio no se presta |
| `onPaid` responde `false` (la solicitud ya no lo espera, por ejemplo la canceló el vendedor) | `REFUND_PENDING` y reembolso |
| Segundo pago con otro monto sobre un cobro ya pagado | `RECONCILIATION_REQUIRED`: reembolsar por referencia podría devolver el pago equivocado, así que se concilia a mano |
| El proveedor rechaza el reembolso | Se queda en `REFUND_PENDING`; la tarea de mantenimiento lo reintenta cada 5 minutos |
| El `ADMIN` decide devolver un cobro pagado | `POST /admin/payments/charges/{id}/refund` con motivo; el servicio prestado no se deshace |

## D4. Proveedor

`PaymentGateway` define cuatro operaciones: `createCheckout`, `parseWebhook` (que verifica la firma antes de leer), `refund` y `name`. `motoria.payment.provider` elige el adaptador: `none` por defecto o `sandbox`. Al arrancar se rechazan un proveedor desconocido y el `sandbox` en producción (`LaunchMode.NORMAL`). El `sandbox` firma con HMAC-SHA256 sobre el cuerpo exacto (`X-Sandbox-Signature`) y su checkout es la página del portal. El adaptador real debe ofrecer checkout alojado (Motoria no toca datos de tarjeta, PCI DSS SAQ A), webhooks firmados, idempotencia y reembolsos por API.

## D5. Datos y seguridad

- `payment.charge`: CHECK de monto positivo, moneda (`CRC`, `USD`), propósito, estado, `paid_at` obligatorio cuando hubo pago y motivo obligatorio en los reembolsos. Índice único parcial: un cobro vivo por solicitud. `version` para bloqueo optimista además del pesimista.
- `payment.provider_event`: se guardan solo identificador, tipo, monto, moneda y resultado, nunca el cuerpo crudo (minimización, Ley 8968; ISO 27001 A.5.34). Es la bitácora de cada movimiento de dinero (A.8.15).
- OWASP: A01, el pagador ve solo sus cobros y solo el `ADMIN` reembolsa (A.5.3, separación de funciones); A04, la regla de monto exacto y el procesamiento único por evento; A05, el `sandbox` queda prohibido en producción; A08, el webhook es público pero solo se confía en la firma, con tamaño máximo de 64 KiB.
- La facturación electrónica de Hacienda queda como puerta (0.7): cada cobro pagado debe emitir su comprobante antes de cobrar en producción.

## D6. Estados nuevos

- `RegistryRequestStatus.AWAITING_PAYMENT`: el backoffice lista `PENDING` por defecto, así que una solicitud sin pagar nunca llega al operador. El índice de "una solicitud abierta por vehículo" incluye el estado nuevo.
- `InspectionStatus.AWAITING_PAYMENT`: cuenta como activa (una por anuncio) y el vendedor la puede cancelar. Al pagarse, la modalidad remota copia las fotos que el anuncio tiene en ese momento.

## D7. Decisiones pendientes del dueño

Monto de cada tarifa, que debe cubrir el costo del informe o del aliado, la IA, la comisión del proveedor y el IVA (puerta 0.3). Política de reembolso cuando el vendedor cancela una inspección ya pagada (0.4); hoy la decide el `ADMIN` caso por caso. Crédito de la tarifa de certificación al vender por Motoria (0.8), una idea que requiere F5b para saber cuándo se cierra una venta.
