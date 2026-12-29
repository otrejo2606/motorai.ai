# Design

- **D1. Proveedor por servicio.** Repuestos, notarios, depósitos y servicios de aliados son dinero de terceros: un comprobante de Motoria por el total sería incorrecto. La lista permitida está en el código y `motoria.payment.provider=facturero` se rechaza al arrancar.
- **D2. Monto exacto.** La tarifa incluye IVA; el neto se calcula con 5 decimales y se compara el `totalVoucher` que devuelve Facturero antes de redirigir al comprador. Solo colones: en dólares Facturero exige el tipo de cambio.
- **D3. Ambiente.** Con llave `fk_`, un pago solo cuenta si es `livemode` y la pasarela es `PROD`. Con `test_`, solo cuentan los de prueba.
- **D4. Una sola vez.** El callback y la consulta usan el mismo id de evento (`paid:<clave>`).
- **D5. Tiquete (04), no factura (01).** La factura exige la cédula, y el puerto que la entrega en claro es exclusivo del notario con consentimiento (Ley 8968). Se envían nombre y correo para que Facturero mande el comprobante.

## Límites conocidos

- La nota de crédito de un reembolso la emite una persona en Facturero; queda en el registro.
- La llamada que crea el cobro ocurre dentro de la transacción (tope de 15 s). Si esta se revierte después, o si el total no coincide y el cobro no se abre, queda en Facturero un enlace sin cobro en Motoria, que además llegó por correo; vence a los 30 minutos, y un pago en ese lapso se registra como `payment.event.unknown_charge` y se devuelve a mano.
- Si se pierde el aviso de que Hacienda aceptó el tiquete, el portal no muestra su clave; quien pagó lo recibe igual por correo.
- Si CyberSource cobra y Facturero pierde la respuesta, el comprobante queda en `ERROR` sin número de transacción: Motoria vence el cobro y ese dinero hay que buscarlo en CyberSource.
- `REFUND_UNCERTAIN` agota los reintentos y avisa al personal de `MOTORIA_PAYMENT_REFUND_EXHAUSTED_NOTIFY` (vacía: solo el log): hay que revisarlo en CyberSource.
