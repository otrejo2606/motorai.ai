## ADDED Requirements

### Requirement: Pago con tarjeta en la página alojada de CyberSource
El sistema DEBE (SHALL) cobrar con tarjeta mediante la página de pago alojada por CyberSource (Secure Acceptance Hosted
Checkout) cuando `motoria.payment.provider=cybersource`, de modo que los datos de la tarjeta NO DEBEN (MUST NOT) pasar por
los servidores de Motoria. El formulario lo envía el navegador por POST con campos firmados por Motoria para cada
intento.

#### Scenario: Intento de pago
- **WHEN** el pagador de un cobro pendiente pulsa «Pagar con tarjeta»
- **THEN** el backend devuelve los campos firmados (HMAC-SHA256, `transaction_uuid` nuevo, `signed_date_time` UTC,
  `reference_number` = id del cobro, monto con dos decimales y moneda CRC o USD) y el portal los envía por POST a la
  página `https` de CyberSource

#### Scenario: Sin campos de tarjeta
- **WHEN** se arman los campos del formulario
- **THEN** ninguno es dato de tarjeta y todos, salvo `signature`, están en `signed_field_names`

#### Scenario: Otro usuario o cobro cerrado
- **WHEN** alguien que no es el pagador, o un cobro que no está pendiente, pide los campos
- **THEN** la API lo rechaza y no firma nada

### Requirement: Solo una notificación verificada cambia el cobro
El sistema DEBE (SHALL) marcar un cobro de CyberSource como pagado solo con la notificación servidor a servidor
(*merchant POST*) cuya firma verifique con la clave del perfil, o con la conciliación por la REST API; la respuesta al
navegador NO DEBE (MUST NOT) cambiar el cobro y solo elige la página de resultado.

#### Scenario: Notificación aceptada
- **WHEN** llega una notificación `ACCEPT` con firma válida y el monto y la moneda del cobro
- **THEN** el cobro pasa a pagado una sola vez y guarda el id de transacción para un eventual reembolso

#### Scenario: Firma inválida o alterada
- **WHEN** la firma no verifica, un campo firmado fue alterado o un campo viene repetido
- **THEN** se responde 401 y no se procesa nada

#### Scenario: Notificación repetida
- **WHEN** la misma notificación llega dos veces, o la conciliación encuentra el mismo pago
- **THEN** el pago se aplica una sola vez

#### Scenario: Otras decisiones
- **WHEN** la decisión es `DECLINE`, `REVIEW`, `ERROR` o `CANCEL`
- **THEN** se registra el evento y el cobro sigue pendiente; el portal muestra «Pago rechazado», «Pago en revisión»,
  «Pago cancelado» o el error, en usted, en español o inglés

#### Scenario: Aprobación parcial
- **WHEN** el monto autorizado es distinto del cobro
- **THEN** el cobro no se paga y el dinero se devuelve

### Requirement: Conciliación y devolución idempotentes
El sistema DEBE (SHALL) preguntar a CyberSource por los cobros pendientes sin notificación y devolver el dinero que no
compra un servicio anulando la venta si no se liquidó o reembolsándola si ya se liquidó, sin enviar nunca dos
devoluciones del mismo pago.

#### Scenario: Notificación perdida
- **WHEN** un cobro sigue pendiente después del plazo de conciliación y CyberSource tiene una venta liquidada con su
  referencia
- **THEN** el cobro se paga con el mismo efecto que la notificación

#### Scenario: Reintento de reembolso
- **WHEN** un reembolso anterior venció por tiempo pero CyberSource ya registra la anulación o el crédito
- **THEN** se da por devuelto sin enviar otro

#### Scenario: Búsqueda no disponible
- **WHEN** la búsqueda de CyberSource falla
- **THEN** no se envía ninguna devolución y el job reintenta después

### Requirement: Agnóstico al banco adquirente
El sistema DEBE (SHALL) funcionar con cualquier banco adquirente que procese con CyberSource: ningún banco se nombra en
el código ni en la configuración, cada perfil tiene un id lógico, monedas y credenciales propias, y puede haber varios a
la vez.

#### Scenario: Perfil por moneda
- **WHEN** se abre un cobro en USD y hay un perfil para CRC y otro para USD
- **THEN** el cobro usa el perfil de USD

#### Scenario: Cambio de banco
- **WHEN** el perfil anterior queda con `NEW_CHARGES=false` y hay uno nuevo
- **THEN** los cobros nuevos usan el nuevo y los anteriores se concilian y reembolsan con el suyo

### Requirement: Configuración solo por entorno, validada al arrancar
El sistema DEBE (SHALL) leer las credenciales de CyberSource solo del entorno o del gestor de secretos y NO DEBE (MUST
NOT) arrancar con el proveedor `cybersource` si falta un dato, una URL no es `https` o hay ids repetidos; ningún mensaje
ni registro DEBE incluir un secreto ni datos de tarjeta.

#### Scenario: Configuración incompleta
- **WHEN** falta la clave REST de un perfil
- **THEN** el backend no arranca y el error nombra el campo, no su valor

#### Scenario: Rotación de claves
- **WHEN** la respuesta viene firmada con la clave anterior configurada en `PREVIOUS_*`
- **THEN** se verifica igual hasta que la clave anterior se quite
