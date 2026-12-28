# Design: canal oficial de WhatsApp con asistente

## D1. Puerto y adaptadores

`WhatsAppGateway` (`sendText`, `sendTemplate`, `configured`, `name`) se elige con `motoria.whatsapp.gateway`:

| Valor | Adaptador | Uso |
|---|---|---|
| `stub` (defecto) | `StubWhatsAppGateway`: guarda en memoria los últimos 500 envíos y responde un id `wamid.stub-…`; nunca usa la red | Desarrollo, pruebas, demo con el simulador |
| `cloud-api` | `CloudApiWhatsAppGateway`: `POST {graph-url}/{api-version}/{phone-number-id}/messages` con `Authorization: Bearer {access-token}` (`java.net.http`) | Producción, tras la verificación del negocio |

El token, el secreto de la app y el token de verificación solo vienen del gestor de secretos (entorno). Ningún adaptador escribe textos ni números en los registros; un error se guarda con el código de Meta (`error.code`) o `HTTP_{status}`. Sin número o token, `cloud-api` falla cada envío con `NOT_CONFIGURED` y el backoffice lo avisa.

## D2. Webhook

- `GET /whatsapp/webhook?hub.mode=subscribe&hub.verify_token=…&hub.challenge=…`: responde el `challenge` en texto plano solo si el token coincide (comparación en tiempo constante); si no, 403. Sin token configurado no se acepta ninguna suscripción.
- `POST /whatsapp/webhook`: cuerpo crudo de hasta 1 MiB; se valida `X-Hub-Signature-256: sha256=<hex>` = HMAC-SHA256(secreto de la app, cuerpo) en tiempo constante **antes** de interpretar el JSON (401 si falla). Sin secreto configurado se rechaza todo.
- Se procesan `entry[].changes[].value.messages[]` (texto, botón, respuesta interactiva; el resto se guarda como `OTHER` sin contenido) y `statuses[]`. Cada mensaje entra en su propia transacción: si uno falla, los demás no se pierden; Meta reintenta y los repetidos se saltan.
- **Idempotencia**: índice único parcial sobre `message.wa_message_id`; un id ya guardado no cambia nada ni dispara respuestas. Dos entregas simultáneas del mismo id: la segunda choca con el índice y se cuenta como repetida.
- **Estados de entrega**: `SENT → DELIVERED → READ` solo avanzan; `FAILED` puede llegar después de cualquiera salvo `READ`. Llegan fuera de orden y se ignoran los que retroceden.
- Responde 200 cuando terminó (también con repetidos) para que Meta deje de reintentar.

## D3. Modelo (V75, esquema `messaging`)

- `conversation`: una por `wa_id` (solo dígitos con código de país; un número local de 8 dígitos recibe `506`). `user_id` se enlaza al crearla si exactamente un perfil tiene el mismo teléfono (últimos 8 dígitos); un número ambiguo no enlaza nada. `state` `BOT | HUMAN | CLOSED`, `assigned_to` (sujeto del operador), `last_inbound_at`, `bot_flow`/`bot_data` (paso del asistente y respuestas reunidas), `unknown_count`, `handoff_at`/`handoff_reason`, `closed_at`. CHECK de estado, de cierre y de paso a persona.
- `message`: dirección, tipo (`TEXT | TEMPLATE | INTERACTIVE | OTHER`), autor (`CUSTOMER | BOT | OPERATOR | SYSTEM`), texto (≤ 4096), plantilla, id de Meta, estado, código de error, operador, fechas. CHECK: un entrante siempre es del cliente y queda `RECEIVED`; una plantilla tiene nombre.
- `consent`: libro de solo inserción (número, usuario si lo hay, otorgado o no, versión del texto, origen, evidencia, fecha). Vale el último registro del número.
- `conversation_link`: `VERIFICATION_ORDER | PARTNER_REQUEST | CLAIM` con id y código; sin claves foráneas entre esquemas (regla de módulos).

Los textos de los clientes se guardan para la atención y nunca se escriben en los registros de la aplicación.

## D4. Quién atiende

| Desde | Evento | Hacia |
|---|---|---|
| — | Primer mensaje de un número | `BOT` |
| `BOT` | El cliente pide una persona, o el asistente no entiende `handoff-after-unknown` (2) mensajes seguidos | `HUMAN` sin asignar + aviso al backoffice |
| `BOT`, `HUMAN` | Un operador toma la conversación | `HUMAN` asignada a él |
| `HUMAN` | «Devolver al asistente» | `BOT` (el asistente empieza de cero) |
| `BOT`, `HUMAN` | «Cerrar» | `CLOSED` |
| `CLOSED` | El cliente escribe de nuevo | `BOT` |

Con `HUMAN` el asistente calla. Un operador no responde una conversación asignada a otro sin tomarla antes (`WHATSAPP_NOT_ASSIGNED`); responder una conversación con el asistente la toma. El aviso de «espera a una persona» va al inbox (y correo) de los operadores de `motoria.whatsapp.handoff.notify-user-ids`, con el número enmascarado y sin el texto del cliente; además la bandeja muestra el conteo «sin asignar».

## D5. Ventana de 24 h y plantillas

`CustomerServiceWindow`: hay ventana si el último mensaje del cliente tiene menos de 24 h. Dentro: texto libre (asistente y operador). Fuera: solo plantillas; un texto se rechaza con `WHATSAPP_WINDOW_CLOSED` antes de llamar al gateway. El asistente siempre responde justo después de un mensaje del cliente, así que siempre está dentro.

Registro de plantillas (`TemplateKey`, nombres desde configuración, idioma `es`, categoría *Utility*, un parámetro de cuerpo):

| Clave | Nombre por defecto | Texto propuesto a Meta |
|---|---|---|
| `VERIFICATION_UPDATE` | `motoria_verificacion_estado` | «Hola. Su verificación Motoria tiene novedades: {{1}}. Escríbanos aquí para más detalle.» |
| `COVERAGE_UPDATE` | `motoria_respaldo_estado` | «Hola. Su solicitud o caso de respaldo tiene novedades: {{1}}. Escríbanos aquí para más detalle.» |
| `REOPEN` | `motoria_retomar_conversacion` | «Hola, {{1}}. Tenemos una respuesta a su consulta en Motoria. Responda este mensaje para continuar.» |

Los parámetros se limpian como exige Meta (sin saltos de línea ni tabulaciones, ≤ 1024 caracteres, nunca vacíos).

## D6. Integración con otros módulos

`messaging` no lee tablas ni clases de otros módulos:

- `VerificationOrderingPort` (implementa `verification`): `price(level)`, `place(...)` que llama a `VerificationOrderService.create` con el precio configurado como precio aceptado (mismas validaciones, límite de órdenes sin pagar, cobro abierto en la misma transacción) y `findByCode`.
- `CoverageCaseLookupPort` (implementa `coverage`): estado de `MOT-XXXXX` / `MOT-A-XXXXX` con los mismos textos de los avisos y el dueño.
- `UserLookupPort.findUserIdByPhone` (implementa `user`).

**Solicitante de una orden sin cuenta**: si el número no está enlazado a un perfil, la orden queda a nombre de la conversación (`requester_id` = id de la conversación; la tabla no tiene clave foránea a usuarios). El cliente paga con el enlace de pago y consulta por WhatsApp; enlazarla luego a una cuenta del portal queda pendiente (tasks).

**Quién puede ver un estado**: una verificación si fue pedida por la conversación o su cuenta, o si su teléfono de contacto es el número que escribe; una solicitud o avería si pertenece a la cuenta enlazada. Un código ajeno o inexistente responde lo mismo («no encontramos … asociado a este número») y cuenta como no entendido, de modo que dos intentos fallidos pasan la conversación a una persona (no se pueden adivinar códigos).

## D7. Asistente

- `IntentClassifier` es el punto de cambio; hoy `RuleIntentClassifier` (palabras clave en español sin tildes ni mayúsculas; un código de seguimiento en el texto gana siempre; los números 1–7 solo son opciones del menú fuera de un paso). Un clasificador con el `LlmPort` existente puede reemplazarlo sin tocar los pasos (tasks).
- Intenciones: saludo/menú, verificar, estado, precios, qué revisamos, garantía, sello, persona, `ALTA`, `BAJA`, cancelar, sí, no.
- Flujo de verificación: `VERIFY_PLATE` (misma normalización que `normalizePlate` del portal y `VerificationPlate`; en una frase larga se toma la primera palabra con un dígito) → `VERIFY_LEVEL` (1 expediente digital, 2 evaluación completa, con precios de la configuración; un nivel sin precio o sin pagos no se ofrece) → `VERIFY_CONSENT` (solo completa: sin acuerdo del propietario vuelve al nivel) → `VERIFY_NAME` → `VERIFY_CONFIRM` → orden `PENDING_PAYMENT`, enlace del cobro (o `/mis-verificaciones` si el proveedor no da uno), código y, si no hay consentimiento, la invitación a `ALTA`. El mensaje prellenado del portal («Placa: BCD123» con el nombre del plan) salta los pasos ya contestados.
- Errores del módulo de verificación se traducen: demasiadas órdenes sin pagar, servicio no disponible, error genérico con la opción de hablar con una persona.
- Textos en `messaging/assistant_es.properties` (UTF-8, `MessageFormat`), editables sin tocar código.

## D8. Avisos proactivos

`NotificationInbox.notify` dispara `PersonNotifiedSignal` (tipo, título, enlace). `ProactiveNotifier` lo observa **después del commit**, solo si `motoria.whatsapp.notifications.enabled=true`, solo para `VERIFICATION_ORDER` y `COVERAGE`, y envía la plantilla correspondiente con el título del aviso a cada conversación de esa persona (por cuenta enlazada o como solicitante invitado) cuyo número tiene consentimiento vigente. Corre en su propia transacción; un fallo nunca afecta el cambio que lo originó.

Consentimiento (Ley 8968): explícito (`ALTA` por WhatsApp; luego portal o backoffice), por número, con versión (`motoria.whatsapp.consent-version`) y evidencia; `BAJA` lo revoca de inmediato. Escribirnos no es consentimiento para avisos proactivos.

## D9. Configuración

| Clave | Defecto | Notas |
|---|---|---|
| `motoria.whatsapp.gateway` | `stub` | `stub` o `cloud-api` |
| `motoria.whatsapp.cloud.graph-url` / `.api-version` | `https://graph.facebook.com` / `v21.0` | |
| `motoria.whatsapp.cloud.phone-number-id` | — | entorno |
| `motoria.whatsapp.cloud.access-token` | — | **secreto** |
| `motoria.whatsapp.cloud.app-secret` | — | **secreto**; firma del webhook |
| `motoria.whatsapp.cloud.verify-token` | — | **secreto**; suscripción del webhook |
| `motoria.whatsapp.default-country-code` | `506` | |
| `motoria.whatsapp.portal-base-url` | `MOTORIA_PORTAL_BASE_URL` | enlaces en las respuestas |
| `motoria.whatsapp.consent-version` | `2026-12` | |
| `motoria.whatsapp.assistant.handoff-after-unknown` | `2` | |
| `motoria.whatsapp.handoff.notify-user-ids` | vacío | operadores avisados |
| `motoria.whatsapp.notifications.enabled` | `false` | avisos proactivos |
| `motoria.whatsapp.templates.language` / `.verification-update` / `.coverage-update` / `.reopen` | `es` / nombres de D5 | |

## D10. Backoffice

Página «WhatsApp» (grupo Operación, roles `BACKOFFICE` y `ADMIN`): estado del canal (simulador o Cloud API, credenciales y webhook listos, avisos activos, plantillas esperadas), bandeja con filtros y número enmascarado, detalle con línea de tiempo (autor, hora, estado de entrega, plantilla, fallos), insignias de ventana (tiempo restante), consentimiento y cuenta, enlaces a `/verifications/{id}`, `/coverage/requests/{id}`, `/coverage/claims/{id}`, acciones según estado y caja de respuesta deshabilitada con la razón (cerrada, ventana cerrada, de otro operador). El **simulador** (solo `stub`) envía mensajes como un cliente por el mismo camino del webhook (sin firma, porque no sale de la red de Motoria) para demostrar el flujo completo.

## D11. Seguridad

- Webhook público solo por necesidad: confianza en la firma; límite de tamaño; nada se interpreta antes de validarla.
- Sin secretos en el repositorio: `.env.example` deja vacías las credenciales de Meta (con `stub`), el verify token lo genera `generate-secrets.sh`.
- Mensajes con datos personales: solo visibles para el personal; números enmascarados en la bandeja y en los avisos internos; registros sin textos ni números.
- El límite general de solicitudes por IP (100/min) también aplica al webhook; con volumen alto habrá que eximir esa ruta (tasks).
