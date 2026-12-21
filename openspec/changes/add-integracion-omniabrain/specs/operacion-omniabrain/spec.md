## ADDED Requirements

### Requirement: OmniaBrain como sistema de registro administrativo
El sistema DEBE (SHALL) delegar en OmniaBrain los contratos, la facturación electrónica, el cobro, la cobranza y las liquidaciones, y guardar en Motoria solo las referencias y el estado necesario para operar.

#### Scenario: Agencia suspendida por falta de pago
- **WHEN** OmniaBrain informa que el contrato de una agencia pasó a `SUSPENDED`
- **THEN** la agencia no puede publicar anuncios nuevos y sus anuncios vigentes siguen visibles hasta el fin del periodo pagado

### Requirement: Cobro confirmado y comprobante electrónico
El sistema DEBE (SHALL) prestar un servicio de pago único solo cuando OmniaBrain confirma el cobro, y mostrar al cliente el comprobante electrónico emitido por OmniaBrain.

#### Scenario: Verificación pagada
- **WHEN** llega el webhook firmado de cobro pagado de una verificación
- **THEN** se inicia la verificación y el cliente ve el enlace a su comprobante electrónico

#### Scenario: Reembolso
- **WHEN** una verificación pagada no se puede prestar
- **THEN** Motoria pide el reembolso y OmniaBrain emite la nota de crédito

### Requirement: Eventos de uso y atribución con idempotencia
El sistema DEBE (SHALL) enviar a OmniaBrain cada evento facturable o atribuible una sola vez por clave de idempotencia, desde una bandeja de salida transaccional.

#### Scenario: Reintento tras falla
- **WHEN** el envío de un evento falla y se reintenta
- **THEN** OmniaBrain lo registra una sola vez y Motoria lo marca como confirmado

#### Scenario: Diferencia en la conciliación diaria
- **WHEN** un evento enviado no aparece confirmado al día siguiente
- **THEN** el backoffice de Motoria muestra una alerta con el evento

### Requirement: Webhooks entrantes firmados
El sistema DEBE (SHALL) aceptar de OmniaBrain solo webhooks con firma válida dentro de la ventana de tiempo, procesarlos una vez y rechazar los cambios de estado inválidos.

#### Scenario: Firma inválida
- **WHEN** llega un webhook sin firma válida
- **THEN** se rechaza sin cambios y queda en la bitácora

### Requirement: Cotización de seguros por Broker Nexus
El sistema DEBE (SHALL) enviar las cotizaciones de seguro a Broker Nexus por la bandeja de salida firmada con clave de idempotencia, y DEBE aceptar las opciones y fallas solo por el webhook firmado.

#### Scenario: Opciones recibidas
- **WHEN** llega `insurance.quote.ready` firmado para una cotización en `QUOTING`
- **THEN** se guardan las opciones y la cotización pasa a `QUOTED`

#### Scenario: Evento repetido
- **WHEN** el mismo `insurance.quote.ready` llega dos veces
- **THEN** el registro de idempotencia evita procesarlo de nuevo
