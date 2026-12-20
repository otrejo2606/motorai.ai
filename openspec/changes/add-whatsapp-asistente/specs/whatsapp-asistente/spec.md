## ADDED Requirements

### Requirement: Canal de WhatsApp intercambiable
El sistema DEBE (SHALL) enviar y recibir mensajes de WhatsApp por un puerto con un adaptador simulador (sin red) y uno de WhatsApp Cloud API, elegido por configuración, y NO DEBE (MUST NOT) guardar credenciales de Meta en el repositorio.

#### Scenario: Demo sin Meta
- **WHEN** `motoria.whatsapp.gateway` es `stub`
- **THEN** los mensajes salientes se guardan en la conversación y no se hace ninguna llamada de red

#### Scenario: Cloud API sin credenciales
- **WHEN** el gateway es `cloud-api` y falta el id del número o el token
- **THEN** cada envío queda `FAILED` con `NOT_CONFIGURED` y el backoffice avisa que el canal no está configurado

### Requirement: Webhook firmado e idempotente
El sistema DEBE (SHALL) aceptar avisos de Meta solo con una firma `X-Hub-Signature-256` válida del secreto de la app y DEBE (MUST) procesar cada mensaje una sola vez por su id.

#### Scenario: Verificación de la suscripción
- **WHEN** Meta llama con `hub.mode=subscribe` y el verify token configurado
- **THEN** el sistema responde el `hub.challenge` y con otro token responde 403

#### Scenario: Firma inválida
- **WHEN** llega un aviso sin firma o firmado con otro secreto
- **THEN** el sistema responde 401 y no procesa nada

#### Scenario: Mensaje repetido
- **WHEN** Meta entrega dos veces el mensaje `wamid.A`
- **THEN** se guarda una sola vez y el asistente responde una sola vez

#### Scenario: Estados fuera de orden
- **WHEN** llega `delivered` después de `read` para un mensaje saliente
- **THEN** el mensaje se queda en `READ`

### Requirement: Ventana de atención de 24 horas
El sistema DEBE (SHALL) permitir texto libre solo si el último mensaje del cliente tiene menos de 24 horas y DEBE (MUST) usar plantillas aprobadas fuera de esa ventana.

#### Scenario: Respuesta fuera de la ventana
- **WHEN** un operador responde 25 horas después del último mensaje del cliente
- **THEN** el sistema rechaza el texto con `WHATSAPP_WINDOW_CLOSED` sin llamar a WhatsApp y ofrece la plantilla para retomar

#### Scenario: Plantilla fuera de la ventana
- **WHEN** el operador envía la plantilla para retomar a una conversación con la ventana cerrada
- **THEN** el mensaje sale como plantilla con su nombre configurado

### Requirement: Pedir una verificación por WhatsApp
El asistente DEBE (SHALL) reunir placa, nivel, autorización del propietario (en la evaluación completa) y nombre, y crear la orden con las mismas reglas que el portal, en estado `PENDING_PAYMENT`, respondiendo el código `VER-XXXXX` y el enlace de pago.

#### Scenario: Expediente digital
- **WHEN** el cliente escribe «1», la placa «bcd 123», elige «1», su nombre y confirma con «sí»
- **THEN** se crea la orden `BASIC` de la placa `BCD123` con el precio configurado y el asistente responde el código y el enlace de pago

#### Scenario: Evaluación completa sin acuerdo del propietario
- **WHEN** el cliente elige la evaluación completa y responde «no» a la autorización del propietario
- **THEN** no se crea la orden y el asistente ofrece el expediente digital

#### Scenario: Servicio no disponible
- **WHEN** no hay precio configurado o no hay proveedor de pago
- **THEN** el asistente explica que por ahora no puede recibir pagos y ofrece el portal o una persona

#### Scenario: Mensaje prellenado del portal
- **WHEN** el cliente envía el mensaje del botón de `/verificar` con «Placa: BCD123» y el nombre del plan
- **THEN** el asistente salta a pedir el nombre

### Requirement: Estado por código solo para el dueño
El asistente DEBE (SHALL) responder el estado de una verificación, solicitud o avería por su código solo al número o la cuenta que le corresponde, y NO DEBE (MUST NOT) revelar si existe un código ajeno.

#### Scenario: Verificación propia
- **WHEN** el número que pidió la orden escribe «VER-ABCDE»
- **THEN** el asistente responde el estado y, si espera el pago, el enlace

#### Scenario: Código ajeno
- **WHEN** otro número escribe ese mismo código
- **THEN** el asistente responde que no encontró ese código asociado al número, igual que con un código inexistente

### Requirement: Paso a una persona
El sistema DEBE (SHALL) pasar la conversación a una persona cuando el cliente lo pide o el asistente no entiende dos mensajes seguidos, avisar al backoffice y dejar de responder automáticamente.

#### Scenario: El cliente pide una persona
- **WHEN** el cliente escribe «quiero hablar con un asesor»
- **THEN** la conversación pasa a `HUMAN`, sin asignar, y los operadores configurados reciben un aviso

#### Scenario: Dos mensajes no entendidos
- **WHEN** el asistente no entiende dos mensajes seguidos
- **THEN** la conversación pasa a `HUMAN`

#### Scenario: Operador asignado
- **WHEN** un operador toma la conversación y el cliente escribe
- **THEN** el asistente no responde y solo ese operador puede contestar sin tomarla antes

### Requirement: Avisos proactivos con consentimiento
El sistema DEBE (SHALL) enviar avisos proactivos por plantilla solo a números con consentimiento vigente, solo si la función está activa, y DEBE (MUST) permitir revocar el consentimiento con «BAJA».

#### Scenario: Informe entregado
- **WHEN** se entrega una verificación cuyo solicitante tiene conversación con consentimiento y los avisos están activos
- **THEN** se envía la plantilla de verificación con el título del aviso

#### Scenario: Sin consentimiento
- **WHEN** el número nunca escribió «ALTA» o escribió «BAJA»
- **THEN** no se envía ninguna plantilla proactiva

#### Scenario: Función apagada
- **WHEN** `motoria.whatsapp.notifications.enabled` es `false`
- **THEN** no se envía ningún aviso proactivo

### Requirement: Atención desde el backoffice
El backoffice DEBE (SHALL) listar las conversaciones con filtros, mostrar la línea de tiempo y lo relacionado, y permitir tomar, devolver al asistente, cerrar y responder; y DEBE (MUST) ofrecer un simulador solo cuando el canal es el simulador.

#### Scenario: Bandeja sin asignar
- **WHEN** el operador filtra «Sin asignar»
- **THEN** ve las conversaciones con una persona que nadie tomó

#### Scenario: Caja de respuesta fuera de la ventana
- **WHEN** la ventana está cerrada
- **THEN** la caja de respuesta está deshabilitada con la explicación y el botón para enviar la plantilla de retomar

#### Scenario: Simulador
- **WHEN** el canal es `stub` y el operador escribe «Hola» como el cliente 8888-7777
- **THEN** se crea la conversación, el asistente responde el menú y todo queda visible en la bandeja
