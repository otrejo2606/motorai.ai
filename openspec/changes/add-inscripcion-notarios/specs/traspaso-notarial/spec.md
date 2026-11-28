## ADDED Requirements

### Requirement: Inscripción de notarios aliados
El sistema DEBE (SHALL) permitir que un usuario autenticado se inscriba como notario aliado declarando sus datos personales, su carné y su estado al día con el Colegio de Abogados y Abogadas de Costa Rica, su inscripción y habilitación ante la Dirección Nacional de Notariado, su firma digital certificada (BCCR), los datos de su notaría y su póliza de responsabilidad civil, guardar la solicitud como borrador (`DRAFT`) y enviarla a revisión (`PENDING`) solo cuando esté completa, vigente, con las declaraciones, los consentimientos vigentes (Ley 8968 y términos para notarios aliados, con fecha y versión) y los documentos obligatorios.

#### Scenario: Borrador incompleto
- **WHEN** un abogado guarda la solicitud solo con su nombre y su carné
- **THEN** la solicitud queda en `DRAFT` y puede seguir completándola

#### Scenario: Envío con datos faltantes
- **WHEN** el solicitante envía la solicitud sin la póliza ni la constancia de la DNN
- **THEN** el sistema responde `NOTARY_SUBMISSION_INVALID` con `NOTARY_FIELDS_MISSING` y `NOTARY_DOCUMENTS_MISSING`, los nombres de lo que falta, y la solicitud sigue en `DRAFT`

#### Scenario: Constancia vencida al enviar
- **WHEN** la constancia de habilitación de la DNN venció ayer
- **THEN** el envío se rechaza con `NOTARY_DNN_EXPIRED`

#### Scenario: Envío completo
- **WHEN** todos los datos, las declaraciones, los consentimientos y los cinco documentos están presentes y vigentes
- **THEN** la solicitud pasa a `PENDING`, queda en el historial y se publica `notary.application.submitted`

### Requirement: Validación de formatos y unicidad del notario
El sistema DEBE (SHALL) validar con códigos estables `NOTARY_*` la cédula de 9 dígitos o el DIMEX de 11 o 12, el carné numérico, el código de la DNN, los teléfonos, la coherencia de las fechas y los datos de la póliza (monto mayor que cero, moneda CRC o USD, fin posterior al inicio), y NO DEBE (MUST NOT) aceptar dos solicitudes por usuario ni el mismo carné o código de la DNN en dos solicitudes en curso o aprobadas.

#### Scenario: Cédula mal formada
- **WHEN** el solicitante escribe una cédula de 8 dígitos
- **THEN** el sistema responde 400 `NOTARY_DATA_INVALID` con `NOTARY_ID_NUMBER_INVALID` y no guarda nada

#### Scenario: Carné ya inscrito
- **WHEN** el carné 12345 ya está en una solicitud `PENDING` de otro usuario
- **THEN** el sistema responde `NOTARY_BAR_CARD_TAKEN`

#### Scenario: Póliza con vigencia incoherente
- **WHEN** la póliza vence el mismo día en que empieza
- **THEN** el sistema responde `NOTARY_POLICY_DATES_INVALID`

### Requirement: Documentos del notario con revisión
El sistema DEBE (SHALL) exigir como documentos privados (PDF, JPG o PNG del módulo `media`) la constancia de habilitación de la DNN, la certificación del Colegio de estar al día, el carné del Colegio, el documento de identidad y la copia de la póliza o certificado de cobertura vigente, cada uno con su estado de revisión (`PENDING`, `ACCEPTED` o `REJECTED` con motivo), y DEBE (MUST) mostrar los PDF al administrador como imágenes generadas en el servidor con cada lectura registrada.

#### Scenario: Documento rechazado
- **WHEN** el administrador rechaza la póliza con el motivo «La póliza está vencida»
- **THEN** el solicitante ve el motivo y no puede enviar de nuevo hasta reemplazarla

#### Scenario: Archivo de otro usuario
- **WHEN** el solicitante intenta adjuntar un archivo que subió otra persona
- **THEN** el sistema responde `NOTARY_DOCUMENT_INVALID`

### Requirement: Verificación manual del notario por Motoria
El sistema DEBE (SHALL) permitir que un `ADMIN` verifique a mano cada certificación (Colegio, DNN, firma digital cuando se declare, póliza de responsabilidad civil) dejando quién y cuándo, revise cada documento y decida aprobar (`ACTIVE`), pedir correcciones (`CHANGES_REQUESTED`, con comentario), rechazar (`REJECTED`, con motivo obligatorio), suspender (`SUSPENDED`, con motivo) o reactivar; NO DEBE (MUST NOT) verificar ningún dato automáticamente ni aprobar sin todas las certificaciones verificadas y vigentes y todos los documentos aceptados.

#### Scenario: Aprobación incompleta
- **WHEN** el administrador intenta aprobar sin haber verificado la póliza
- **THEN** el sistema responde `NOTARY_APPROVAL_INCOMPLETE` con `NOTARY_CREDENTIAL_UNVERIFIED` y `LIABILITY_POLICY`

#### Scenario: Aprobación
- **WHEN** todo está verificado, aceptado y vigente y el administrador aprueba
- **THEN** la solicitud pasa a `ACTIVE`, se publica `notary.approved` con el id del usuario y el historial guarda quién aprobó

#### Scenario: Rechazo y reenvío
- **WHEN** el administrador rechaza con un motivo y el solicitante corrige y vuelve a enviar
- **THEN** la solicitud vuelve a `PENDING`

#### Scenario: Revisión propia
- **WHEN** un administrador abre su propia solicitud para aprobarla
- **THEN** el sistema responde `NOTARY_SELF_REVIEW_FORBIDDEN`

#### Scenario: Renovación de una vigencia
- **WHEN** un notario `ACTIVE` actualiza la fecha de su póliza renovada
- **THEN** la verificación de la póliza se borra y el notario no es asignable hasta que el administrador la verifique de nuevo

### Requirement: Vigencias y asignabilidad del notario
Este requirement detalla el requirement base «Notario aliado con fe pública» de `traspaso-notarial` (`define-plataforma-motoria`), cuyo escenario «Notario inhabilitado» pide no asignar expedientes a un notario vencido o suspendido y alertar al administrador. El sistema DEBE (SHALL) considerar asignable a un notario en una fecha solo si está `ACTIVE`, con todas sus certificaciones exigidas verificadas y vigentes ese día (habilitación de la DNN, constancia del Colegio, firma digital declarada y póliza de responsabilidad civil) y con sus dos consentimientos otorgados, DEBE (MUST) mostrar en el backoffice una alerta cuando alguna esté vencida o venza dentro del umbral configurado (30 días por defecto) y DEBE (MUST) marcar una vez al día a los notarios activos que quedaron vencidos.

#### Scenario: Póliza vencida
- **WHEN** la póliza de un notario `ACTIVE` vence y pasa un día
- **THEN** el notario deja de ser asignable, aparece en la cola con la alerta `EXPIRED` y el job diario publica `notary.credentials.lapsed`

#### Scenario: Aviso previo
- **WHEN** faltan 30 días para que venza la constancia de la DNN
- **THEN** el notario sigue asignable y aparece con la alerta `EXPIRING_SOON`

#### Scenario: Suspendido
- **WHEN** el administrador suspende a un notario con el motivo «Queja en revisión ante la DNN»
- **THEN** el notario no es asignable hasta que se reactive

### Requirement: Revocación de los consentimientos del notario
El sistema DEBE (SHALL) permitir que el notario retire en cualquier estado el consentimiento de tratamiento de datos (Ley 8968) o la aceptación de los términos para notarios aliados, advirtiéndole antes si su solicitud está en revisión o aprobada, y DEBE (MUST) dejar constancia de la fecha, la versión revocada y el usuario; un notario sin ambos consentimientos NO DEBE (MUST NOT) ser asignable ni aprobado, y el backoffice DEBE (MUST) mostrarlo en alerta. Es coherente con «Consentimientos granulares» de `identidad-cumplimiento`.

#### Scenario: Retiro estando activo
- **WHEN** un notario `ACTIVE` confirma, tras la advertencia, que retira el consentimiento de tratamiento de datos
- **THEN** queda registrada la revocación con fecha, versión y usuario, el notario deja de ser asignable sin cambiar de estado y la cola del backoffice lo muestra con la alerta «Sin consentimiento vigente»

#### Scenario: Aprobación sin consentimiento
- **WHEN** el administrador intenta aprobar una solicitud `PENDING` cuyo titular retiró la aceptación de los términos
- **THEN** el sistema responde `NOTARY_APPROVAL_INCOMPLETE` con `NOTARY_CONSENT_WITHDRAWN`

### Requirement: Protección de los datos del notario
El sistema DEBE (SHALL) guardar la cédula o el DIMEX del notario cifrado, con un hash con llave y sus cuatro últimos dígitos, y NO DEBE (MUST NOT) devolverlo en claro al solicitante, escribir datos personales en los logs ni exponer la cédula, el correo o el teléfono en ningún endpoint público.

#### Scenario: El solicitante consulta su solicitud
- **WHEN** el solicitante abre su solicitud guardada
- **THEN** ve solo los cuatro últimos dígitos de su identificación

#### Scenario: Revisión del administrador
- **WHEN** un `ADMIN` abre el detalle de una solicitud
- **THEN** ve la identificación completa para cotejarla con la consulta pública y la lectura queda auditada
