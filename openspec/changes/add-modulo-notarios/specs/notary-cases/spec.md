## ADDED Requirements

### Requirement: Expediente notarial por etapas
El sistema DEBE (SHALL) llevar cada traspaso asignado a un notario en un expediente numerado con las etapas Expediente, Documentos, Borrador, Aceptación, Pago de gastos, Firma, Presentación al Registro e Inscrito, y NO DEBE (MUST NOT) permitir saltar etapas.

#### Scenario: Agenda sin gastos pagados
- **WHEN** el notario intenta agendar la firma antes de que se paguen los gastos
- **THEN** el sistema responde `TRANSFER_FEES_PENDING`

#### Scenario: Defecto del Registro
- **WHEN** el notario registra defectos de una presentación
- **THEN** el expediente queda `DEFECTIVE`, las partes reciben un aviso y el notario puede registrar una nueva presentación

### Requirement: Borrador versionado
El sistema DEBE (SHALL) guardar cada versión del borrador como inmutable, con PDF marcado «BORRADOR – no es la escritura» y su SHA-256, y mostrar a las partes los cambios respecto de la versión anterior. DEBE rechazar HTML y variables desconocidas.

#### Scenario: Texto con HTML
- **WHEN** el notario guarda un borrador con `<script>`
- **THEN** el sistema responde `CASE_DRAFT_INVALID`

### Requirement: Aceptación del borrador con código
El sistema DEBE (SHALL) pedir a cada parte un código de 6 dígitos para aceptar la versión en revisión, que vence a los 10 minutos, admite 5 intentos y reenvíos limitados, se guarda con hash y nunca en logs, y DEBE guardar como evidencia la huella del PDF, la versión, la fecha, el canal, el destino enmascarado, la IP y el dispositivo. El texto DEBE decir que aceptar el borrador no es firmar la escritura.

#### Scenario: Código equivocado
- **WHEN** la parte ingresa un código incorrecto
- **THEN** el intento cuenta y, al quinto, el código queda bloqueado

#### Scenario: Nueva versión
- **WHEN** el notario envía una versión nueva
- **THEN** las aceptaciones anteriores dejan de valer y los códigos abiertos se cierran

#### Scenario: Ambas partes aceptan
- **WHEN** la segunda parte acepta la versión en revisión
- **THEN** el expediente pasa a pago de gastos

### Requirement: Gastos con el arancel de referencia
El sistema DEBE (SHALL) estimar los gastos con la tarifa versionada única de traspaso (arancel del Colegio de Abogados sobre el mayor entre precio y valor fiscal, IVA, impuesto, registro y timbres) y permitir al notario ajustar los honorarios del expediente con un motivo visible para las partes.

#### Scenario: Ejemplos del arancel
- **WHEN** la base es ₡10 000 000, ₡30 000 000, ₡18 500 000 o ₡2 000 000
- **THEN** los honorarios de referencia son ₡200 000, ₡471 250, ₡327 500 y ₡60 500

### Requirement: Firma presencial y firma digital preparada
El sistema DEBE (SHALL) usar la firma presencial en cita agendada por defecto y DEBE mostrar la firma GAUDI Móvil deshabilitada con «Disponible cuando el convenio y la normativa lo permitan» mientras la bandera esté apagada.

#### Scenario: Firma digital apagada
- **WHEN** el notario pide la firma digital
- **THEN** el sistema responde `CASE_DIGITAL_SIGNATURE_DISABLED`

### Requirement: Acceso estricto y bitácora
El sistema DEBE (SHALL) responder 404 a quien no sea el notario asignado, una parte o el backoffice, y registrar cada acción en una bitácora que no se puede modificar.

#### Scenario: Otro notario
- **WHEN** un notario abre un expediente de otro notario
- **THEN** recibe 404 `TRANSFER_NOT_FOUND`
