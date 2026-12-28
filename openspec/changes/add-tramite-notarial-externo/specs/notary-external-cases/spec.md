## ADDED Requirements

### Requirement: Apertura de un trámite externo por un notario aliado
El sistema DEBE (SHALL) permitir que un notario aliado aprobado y con credenciales vigentes abra un expediente para un vehículo que no se vendió en Motoria, declarando placa, marca, modelo, año, precio y moneda y las dos partes, y DEBE dejarlo asignado a ese notario. NO DEBE (MUST NOT) permitirlo a un notario suspendido, vencido o sin consentimientos vigentes, ni a otro rol.

#### Scenario: Notario vigente
- **WHEN** un notario asignable envía los datos completos y declara que las partes lo autorizaron
- **THEN** el sistema crea el expediente con origen `EXTERNAL`, le da número, y crea una invitación por parte

#### Scenario: Notario suspendido
- **WHEN** un notario suspendido intenta abrir un trámite externo
- **THEN** el sistema responde `TRANSFER_EXTERNAL_NOT_ALLOWED` y no guarda nada

#### Scenario: Placa repetida
- **WHEN** el notario ya tiene un expediente externo abierto para esa placa
- **THEN** el sistema responde `TRANSFER_EXTERNAL_DUPLICATE`

#### Scenario: Las partes son la misma persona
- **WHEN** vendedor y comprador tienen la misma identificación, o una de ellas es la del propio notario
- **THEN** el sistema responde `TRANSFER_EXTERNAL_INVALID`

### Requirement: Invitación de un solo uso
El sistema DEBE (SHALL) invitar a cada parte con un enlace cuyo token se guarda solo como hash, vence, sirve una sola vez y nunca aparece en logs, rutas ni bitácoras. DEBE limitar los reenvíos e invalidar el enlace anterior al emitir uno nuevo.

#### Scenario: Token vencido
- **WHEN** una persona presenta un token vencido
- **THEN** el sistema responde `TRANSFER_INVITE_EXPIRED` y no la vincula

#### Scenario: Token reutilizado
- **WHEN** otra cuenta presenta un token que ya vinculó a una cuenta
- **THEN** el sistema responde `TRANSFER_INVITE_USED`

#### Scenario: Token desconocido
- **WHEN** se presenta un token que no existe
- **THEN** el sistema responde 404 `TRANSFER_INVITE_NOT_FOUND`

#### Scenario: Límite de reenvíos
- **WHEN** el notario pide un enlace más allá del límite configurado
- **THEN** el sistema responde `TRANSFER_INVITE_SEND_LIMIT`

### Requirement: Vinculación con consentimiento
El sistema DEBE (SHALL) vincular a la parte con su cuenta solo si acepta el texto vigente de consentimiento para compartir sus datos con la notaría (Ley 8968), y DEBE registrar la versión aceptada. NO DEBE vincular la cuenta del notario, ni la misma cuenta en las dos partes, ni una cuenta cuya identidad verificada no coincide con la declarada.

#### Scenario: Sin consentimiento
- **WHEN** la persona envía la aceptación sin consentir o con una versión que no es la vigente
- **THEN** el sistema la rechaza y la invitación sigue disponible

#### Scenario: Aceptación
- **WHEN** la persona invitada acepta con el consentimiento vigente
- **THEN** queda como vendedor o comprador del expediente, con su consentimiento registrado, y la bitácora anota `PARTY_LINKED` sin datos personales

#### Scenario: Identidad distinta
- **WHEN** la cuenta tiene una identidad verificada cuyo número no coincide con el declarado por el notario
- **THEN** el sistema responde `TRANSFER_INVITE_IDENTITY_MISMATCH`

### Requirement: Aislamiento del expediente
El sistema DEBE (SHALL) mostrar un expediente —externo o no— solo a su notario asignado y vigente, a sus partes vinculadas y al backoffice. Para cualquier otro usuario DEBE responder 404, igual que si el expediente no existiera.

#### Scenario: Otro notario
- **WHEN** el notario B llama cualquier operación de `/notary/cases/{id}` o `/notary/transfers/{id}` con el id de un expediente del notario A
- **THEN** el sistema responde 404 `TRANSFER_NOT_FOUND` y no lee, escribe, registra ni notifica nada

#### Scenario: Parte ajena
- **WHEN** una persona que no es parte vinculada abre `/transfers/{id}/case`
- **THEN** el sistema responde 404

#### Scenario: Notario suspendido
- **WHEN** un notario suspendido pide su bandeja de expedientes
- **THEN** el sistema responde `NOTARY_NOT_IN_GOOD_STANDING`

### Requirement: El mismo flujo, sin saltar a las partes
El sistema DEBE (SHALL) llevar el expediente externo por las mismas etapas que cualquier otro y NO DEBE permitir enviar el borrador a revisión hasta que las dos partes estén vinculadas.

#### Scenario: Falta una parte
- **WHEN** el notario envía el borrador a revisión con una parte sin vincular
- **THEN** el sistema responde `CASE_PARTIES_NOT_LINKED`

### Requirement: Vehículo sin verificación de Motoria
El sistema NO DEBE (MUST NOT) afirmar nada no verificado de un vehículo externo: no ejecuta verificaciones automáticas, no le asigna sello ni certificación, y las pantallas del notario, de las partes y del backoffice DEBEN decir que el vehículo no tiene sello ni certificación de Motoria.

#### Scenario: Verificaciones
- **WHEN** se abre un expediente externo
- **THEN** todas las verificaciones quedan pendientes para la notaría y no se consulta el registro de vehículos de Motoria

### Requirement: Datos personales protegidos y minimizados
El sistema DEBE (SHALL) guardar cifrado el número de identificación declarado, mostrarlo enmascarado a quien no sea la notaría del expediente, y eliminar los datos de las partes que nunca entraron cuando el expediente se cancela.

#### Scenario: Cancelación
- **WHEN** el notario o el backoffice cancela un expediente externo
- **THEN** las invitaciones no vinculadas se eliminan y sus enlaces dejan de servir

### Requirement: Backoffice
El sistema DEBE (SHALL) mostrar en la bandeja de traspasos el origen de cada expediente y permitir filtrar por él; NO DEBE permitir reasignar un expediente externo a otro notario.

#### Scenario: Reasignación
- **WHEN** el backoffice intenta asignar otro notario a un expediente externo
- **THEN** el sistema responde `TRANSFER_EXTERNAL_NOT_REASSIGNABLE`
