## ADDED Requirements

### Requirement: Registrar un carro sin publicarlo
El sistema DEBE (SHALL) permitir que una persona con sesión registre gratis uno o varios carros en «Mi Garaje» con placa, marca, modelo y año (del catálogo o escritos si no están en la lista), apodo y kilometraje opcionales, sin crear un anuncio. NO DEBE (MUST NOT) mostrar ni modificar el carro de otra persona.

#### Scenario: Registro con el catálogo
- **WHEN** la persona registra la placa «bkl 482» con la marca `TOYOTA` y el modelo `TOYOTA.COROLLA` del catálogo y el año 2019
- **THEN** el carro queda en su garaje con la placa `BKL482` y los nombres «Toyota» y «Corolla», sin anuncio

#### Scenario: Placa repetida
- **WHEN** la persona registra una placa que ya está en su garaje, con o sin guion
- **THEN** el sistema rechaza el registro con `GARAGE_DUPLICATE_PLATE`

#### Scenario: Límite de carros
- **WHEN** la persona ya tiene el máximo configurado de carros
- **THEN** el sistema rechaza el registro con `GARAGE_TOO_MANY_CARS`

#### Scenario: Carro de otra persona
- **WHEN** una persona intenta editar, quitar o cambiar el seguro de un carro que no es suyo
- **THEN** el sistema responde `GARAGE_CAR_NOT_FOUND`

### Requirement: Informes fechados
El sistema DEBE (SHALL) mostrar con cada carro los informes que ya existen para esa placa y esa persona, con fecha, tipo y enlace: las órdenes de verificación entregadas que pidió y las inspecciones completadas de los anuncios que publicó con esa placa. El enlace DEBE (MUST) conservar las reglas de acceso del informe.

#### Scenario: Vinculación automática
- **WHEN** la persona registra un carro cuya placa tiene una orden `VER-XXXXX` entregada a su nombre
- **THEN** el informe aparece en el carro con su código, fecha y enlace a `/mis-verificaciones/{id}/informe`

#### Scenario: Informe de otra persona
- **WHEN** otra persona pidió una verificación de la misma placa
- **THEN** ese informe no aparece en el garaje

#### Scenario: Guardar con un clic
- **WHEN** la persona pulsa «Guardar en Mi Garaje» en una orden entregada de `/mis-verificaciones`
- **THEN** el informe queda en el carro de esa placa y, si no existía, el carro se registra

#### Scenario: Informe quitado
- **WHEN** la persona quita un informe de su garaje
- **THEN** el informe deja de mostrarse y no se vuelve a vincular solo

### Requirement: Seguro declarado
El sistema DEBE (SHALL) permitir que la persona registre la fecha de vencimiento de su póliza y la aseguradora (opcional) y DEBE (MUST) mostrarla como «declarado por usted». NO DEBE (MUST NOT) mostrar una póliza como vigente si el backoffice no verificó su número, sus fechas y el documento emitido.

#### Scenario: Fecha declarada
- **WHEN** la persona registra que su póliza vence en 25 días
- **THEN** el garaje muestra «Vence el … · declarado por usted» y no «vigente»

#### Scenario: Verificación por el backoffice
- **WHEN** un usuario con rol `BACKOFFICE` o `ADMIN` registra el número, el inicio y el fin de la póliza y confirma que revisó el documento
- **THEN** el seguro pasa a `VERIFIED` y se muestra vigente hasta su fin

#### Scenario: Sin documento revisado
- **WHEN** el backoffice intenta marcar la póliza como verificada sin confirmar la revisión del documento
- **THEN** el sistema responde `GARAGE_INSURANCE_DOCUMENT_REQUIRED`

#### Scenario: Cambio del propietario
- **WHEN** la persona cambia la fecha de una póliza verificada
- **THEN** el seguro vuelve a `DECLARED`

### Requirement: Permiso para recordatorios
El sistema DEBE (SHALL) pedir un permiso explícito para enviar recordatorios, guardar la versión del texto aceptado y la fecha, y permitir retirarlo en cualquier momento.

#### Scenario: Aceptar
- **WHEN** la persona marca la casilla y acepta con el texto vigente
- **THEN** el permiso queda con la versión del texto y la fecha de aceptación

#### Scenario: Texto cambiado
- **WHEN** la persona acepta con una versión del texto que ya no es la vigente
- **THEN** el sistema responde `GARAGE_CONSENT_VERSION`

#### Scenario: Retirar
- **WHEN** la persona retira el permiso
- **THEN** no recibe más avisos del garaje

### Requirement: Aviso antes del vencimiento
El sistema DEBE (SHALL) revisar una vez al día los seguros que vencen dentro de los días configurados (30) y, solo con el permiso de la persona, crear un aviso en su bandeja y, si autorizó WhatsApp, dejar la plantilla aprobada en el módulo de mensajería. DEBE (MUST) enviar un solo aviso por carro y fecha de vencimiento.

#### Scenario: Aviso con permiso
- **WHEN** el seguro de un carro vence en 25 días y la persona dio el permiso
- **THEN** recibe el aviso «El seguro de su carro vence pronto» con enlace a `/mi-garaje`

#### Scenario: Plantillas apagadas
- **WHEN** las plantillas proactivas de WhatsApp están apagadas
- **THEN** no sale ningún mensaje por WhatsApp y el aviso queda registrado como `DISABLED`

#### Scenario: Segunda corrida
- **WHEN** el job corre otra vez el mismo día o al día siguiente
- **THEN** no se repite el aviso de ese carro y esa fecha

#### Scenario: Sin permiso
- **WHEN** la persona no dio el permiso o lo retiró
- **THEN** no se crea ningún aviso

### Requirement: Acciones desde cada carro
El sistema DEBE (SHALL) ofrecer en cada carro «Solicitar contacto de {corredora}» con origen `MI_GARAJE`, «Verificar este carro» con la placa prellenada en `/verificar` y «Publicarlo» con la placa prellenada en «Vender mi carro».

#### Scenario: Contacto con la corredora
- **WHEN** la persona pide contacto de la corredora desde un carro de su garaje y autoriza compartir sus datos
- **THEN** la solicitud se registra con origen `MI_GARAJE` y el backoffice la cuenta en Mi Garaje

#### Scenario: Verificar con la placa
- **WHEN** la persona pulsa «Verificar este carro»
- **THEN** `/verificar` abre con la placa del carro escrita

### Requirement: Borrar datos del garaje
El sistema DEBE (SHALL) permitir que la persona borre un carro con su historial del garaje, o todo su garaje con el permiso de avisos, y DEBE (MUST) explicar en la página para qué se usan los datos.

#### Scenario: Borrar todo
- **WHEN** la persona confirma «Borrar todo mi garaje»
- **THEN** se borran sus carros, los informes guardados, los avisos y el permiso; los informes siguen en sus secciones

### Requirement: Vistazo del backoffice
El sistema DEBE (SHALL) mostrar al backoffice, de solo lectura, los carros registrados, los que tienen vencimiento de seguro, los que tienen permiso de avisos, los avisos enviados y los contactos con la corredora desde el garaje, con una lista paginada.

#### Scenario: Conteos
- **WHEN** un usuario `BACKOFFICE` abre `/garage`
- **THEN** ve los conteos del piloto y la lista de carros con su seguro y su permiso

#### Scenario: Rol sin acceso
- **WHEN** una persona sin rol de backoffice pide `/backoffice/garage/summary`
- **THEN** el sistema responde 403
