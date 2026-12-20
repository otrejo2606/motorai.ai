## ADDED Requirements

### Requirement: Solicitud a aliado con código y consentimiento
El sistema DEBE (SHALL) registrar cada pedido de seguro, garantía o financiamiento como una solicitud con código único `MOT-XXXXX`, comprador, copia del vehículo, origen (anuncio de Motoria u otro portal), aliado, convenio y consentimiento específico por producto y aliado, y NO DEBE (MUST NOT) enviar datos al aliado sin ese consentimiento.

#### Scenario: Comprador pide seguro sin consentimiento
- **WHEN** un comprador pide cotizar un seguro sin aceptar el consentimiento de envío a la aseguradora
- **THEN** la solicitud no se crea y se le muestra el texto del consentimiento

#### Scenario: Solicitud duplicada
- **WHEN** el comprador ya tiene una solicitud de seguro abierta para el mismo vehículo
- **THEN** el sistema no crea otra y le muestra el código de la existente

### Requirement: Estados separados y sin cobertura implícita
El sistema DEBE (SHALL) mostrar el estado de cada producto por separado y NO DEBE (MUST NOT) presentar un vehículo como asegurado o con garantía mientras la póliza no esté emitida o la garantía no esté activa con número, fecha de inicio y canal de reclamos.

#### Scenario: Cotización pendiente
- **WHEN** la aseguradora envió una cotización y el comprador aún no la acepta
- **THEN** la ficha muestra «Cotización recibida» en ámbar y no muestra «Asegurado»

### Requirement: Garantía con elegibilidad del proveedor
El sistema DEBE (SHALL) ofrecer una garantía solo después de que el proveedor confirme la elegibilidad del vehículo, y DEBE exigir una decisión escrita del proveedor cuando el informe registre una falla mecánica.

#### Scenario: Fuga registrada
- **WHEN** el informe mecánico registra una fuga y el proveedor no ha dado una decisión escrita
- **THEN** la garantía queda en revisión de elegibilidad y no se ofrece

### Requirement: Atención de averías con número de caso
El sistema DEBE (SHALL) permitir reportar una avería solo sobre una garantía activa, asignarle un número de caso y mostrar su seguimiento hasta el pago al taller o el rechazo con motivo escrito.

#### Scenario: Avería rechazada
- **WHEN** el proveedor rechaza una avería
- **THEN** el comprador ve el motivo escrito y puede pedir una revisión una vez

### Requirement: Remuneración solo con convenio
El sistema DEBE (SHALL) calcular la remuneración esperada solo con reglas de un convenio vigente, y NO DEBE (MUST NOT) activar reglas de remuneración por seguros sin la aprobación de cumplimiento registrada.

#### Scenario: Pago por contacto y por cierre
- **WHEN** un convenio paga USD 20 por contacto calificado y 1 % del desembolso, y el crédito se desembolsa
- **THEN** la liquidación del cierre descuenta los USD 20 ya reconocidos

### Requirement: Atribución y conciliación mensual
El sistema DEBE (SHALL) atribuir un cierre a Motoria solo dentro de la ventana del convenio (30 días por defecto), sin duplicados ni clientes previos documentados, y generar cada mes la conciliación por aliado para que el aliado confirme o dispute cada línea.

#### Scenario: Cierre fuera de la ventana
- **WHEN** la póliza se emite 40 días después de la solicitud con una ventana de 30 días
- **THEN** la conciliación la muestra como no atribuible
