## ADDED Requirements

### Requirement: Cobro previo de servicios con costo
El sistema DEBE (SHALL) cobrar en línea la tarifa configurada de cada servicio que le cuesta dinero a Motoria (informe registral, certificación) y prestarlo solo después de que el proveedor confirme el pago; sin proveedor configurado, el servicio con tarifa NO DEBE (MUST NOT) ofrecerse.

#### Scenario: Solicitud del informe pagada
- **WHEN** el vendedor acepta la tarifa del informe registral y el proveedor confirma el pago
- **THEN** la solicitud pasa de `AWAITING_PAYMENT` a la cola del backoffice

#### Scenario: Checkout vencido
- **WHEN** el pago no llega antes del vencimiento del checkout
- **THEN** el cobro queda `EXPIRED`, la solicitud se cancela y no se presta el servicio

#### Scenario: Sin proveedor
- **WHEN** hay tarifa configurada y ningún proveedor de pago
- **THEN** el portal no ofrece el servicio y la API responde `PAYMENT_NOT_AVAILABLE` o `REGISTRY_REQUEST_NOT_AVAILABLE`

### Requirement: Pago exacto y único
El sistema DEBE (SHALL) aceptar un pago solo si llega en un aviso con firma válida del proveedor e informa exactamente el monto y la moneda del cobro; DEBE procesar cada aviso una sola vez, y el monto NO DEBE (MUST NOT) venir del cliente.

#### Scenario: Aviso repetido
- **WHEN** el proveedor envía dos veces el mismo aviso de pago
- **THEN** el servicio se desbloquea una sola vez

#### Scenario: Firma inválida
- **WHEN** llega un aviso con la firma alterada
- **THEN** se responde 401 y no se procesa nada

#### Scenario: Monto distinto
- **WHEN** el proveedor informa otro monto o moneda
- **THEN** el servicio no se presta y el dinero se devuelve

### Requirement: Devolución del dinero que no compra un servicio
El sistema DEBE (SHALL) devolver el dinero recibido por un cobro que ya no puede prestar su servicio (pago tardío, solicitud cancelada, monto distinto), reintentar el reembolso hasta que el proveedor lo acepte y enviar a conciliación manual un segundo pago con otro monto sobre un cobro ya pagado.

#### Scenario: Pago después de vencer
- **WHEN** el proveedor confirma un pago de un cobro ya vencido
- **THEN** el cobro pasa a `REFUND_PENDING`, se pide el reembolso y el servicio no se presta

#### Scenario: Reembolso rechazado
- **WHEN** el proveedor rechaza el reembolso
- **THEN** el cobro sigue en `REFUND_PENDING` y la tarea de mantenimiento lo reintenta

### Requirement: Datos de pago mínimos y acceso restringido
El sistema NO DEBE (MUST NOT) recibir ni guardar datos de tarjeta ni el cuerpo crudo de los avisos; el pagador DEBE (SHALL) ver solo sus cobros, el backoffice todos, y solo el `ADMIN` DEBE poder reembolsar un cobro pagado, con un motivo que queda en el cobro.

#### Scenario: Reembolso por el backoffice
- **WHEN** un usuario `BACKOFFICE` intenta reembolsar
- **THEN** la API responde 403

#### Scenario: Proveedor de desarrollo en producción
- **WHEN** la aplicación arranca en producción con el proveedor `sandbox`
- **THEN** el arranque falla
