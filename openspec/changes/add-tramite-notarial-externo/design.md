# Diseño: trámite notarial externo

## Marco (no se inventan reglas)
- Motoria **no es una notaría**: coordina y guarda evidencia. En un trámite externo, además, **no vendió ni verificó el vehículo**.
- **Ley 8968**: los datos de las partes los declara el notario bajo su responsabilidad profesional y con la autorización que declara tener; Motoria los usa solo para invitar. Cada parte consiente por su cuenta al entrar. El texto de esa declaración y el del correo de invitación deben validarse con asesoría legal: **por confirmar**.
- **Ley 8454**: aceptar la invitación no es firmar ni aceptar el borrador; solo da acceso al expediente.
- No se cita ninguna norma, tarifa ni API de terceros nueva.

## D1. Un solo expediente, dos orígenes
`notary.transfer_request.origin` = `LISTING` (por defecto, todo lo existente) o `EXTERNAL`. En `EXTERNAL`: `listing_id`, `vehicle_id`, `appointment_id` y `requested_by_party` son NULL; `external_plate/brand/model/year` y el precio declarado (`listing_price`/`listing_currency`, que ya eran «precio de referencia») son obligatorios; nace en `NOTARY_ASSIGNED` con el notario que lo abre. Un CHECK (`transfer_request_origin_data_ck`) impide mezclar: un `LISTING` conserva todas sus columnas obligatorias. No se crea una tabla paralela ni un flujo paralelo.

## D2. Las partes se vinculan después
`seller_id` y `buyer_id` son NULL hasta que cada parte acepta su invitación. Mientras falte una, el expediente solo puede prepararse (`NOTARY_ASSIGNED`, `DOCUMENTS_PENDING`, `DRAFTING`) o cancelarse: lo exige el dominio (`sendForReview` → `CASE_PARTIES_NOT_LINKED`) y un CHECK (`transfer_request_parties_linked_ck`). Las verificaciones, los avisos y las vistas toleran la parte sin cuenta.

## D3. Invitación (`notary.transfer_party_invite`)
Una fila por parte: nombre, tipo de identificación, número cifrado (`PersonalDataCipher`) + huella con clave (`IdNumberHasher`) + últimos 4, correo, teléfono, huella del token, vencimiento, envíos, y la cuenta vinculada con la versión del consentimiento.
- **Token**: 32 bytes de `SecureRandom` en base64url; en la base solo `SHA-256(token)` (índice único). Vence a los 14 días (`motoria.notary.external.invite-ttl`). Un solo uso: la vinculación bloquea la fila (`FOR UPDATE`) y marca la cuenta. Hasta 5 envíos por parte (`invite-max-sends`); cada envío nuevo reemplaza la huella, así que el enlace anterior deja de servir.
- **Transporte**: enlace `…/transfers/invite#<token>`. El fragmento no llega al servidor ni a sus bitácoras; el portal lo guarda en `sessionStorage`, lo quita de la dirección y lo envía en el **cuerpo** de `POST /transfer-invites/preview|accept`. Nunca se escribe en logs ni en la bitácora del expediente.
- **Canales**: correo de Motoria (`ExternalInvitationPort` → `InvitationMailer`, después de confirmar la transacción) y, además, el enlace se devuelve **una vez** al notario para que lo comparta. Motoria **no** escribe por WhatsApp a quien no optó por recibirlo: el botón «Compartir por WhatsApp» abre el WhatsApp del propio notario.
- **Aceptación** (`accept`): exige sesión, `consent=true` y la versión vigente del texto; rechaza token desconocido, vencido, usado por otra cuenta, expediente cancelado, la cuenta del notario, la cuenta que ya es la otra parte, y —si la cuenta tiene identidad verificada— un número que no coincide con el declarado (comparación por huella). La misma cuenta que repite obtiene el mismo resultado (idempotente).

## D4. Autorización
`CaseAccess` no cambia de regla: notario asignado (y vigente), parte vinculada o backoffice; cualquier otro, 404 `TRANSFER_NOT_FOUND`. Una parte no vinculada todavía no es parte: 404. Revisión del aislamiento (hallazgos en tasks 3.x):
- Todas las operaciones por expediente de `NotaryCaseResource` y `NotaryTransferResource` pasan por `CaseAccess.forNotary`/`findAssigned`: notario B recibe 404 en el expediente de A, igual que si no existiera.
- **Corregido**: la bandeja `GET /notary/cases` no exigía inscripción vigente (un notario suspendido podía seguir listando sus expedientes); ahora responde `NOTARY_NOT_IN_GOOD_STANDING` como el resto.
- Las listas se consultan solo con el id de quien llama; documentos, borradores, pedidos de cambio y plantillas se filtran por expediente o dueño.

## D5. Qué ve cada quien de una parte declarada
- Notario: lo que él mismo declaró mientras la parte no entra; cuando entra, rige el consentimiento de esa parte (si lo revoca, se oculta, como en cualquier expediente).
- Backoffice: número enmascarado y contacto.
- Las partes: número enmascarado, sin contacto, sin las invitaciones.
- «Identidad verificada» solo si la cuenta vinculada tiene identidad verificada en Motoria; lo declarado nunca cuenta como verificado.

## D6. Vehículo sin verificar
Sin `vehicle_id` no corren las verificaciones automáticas (gravámenes, VIN): quedan `PENDING` para la notaría, con evidencia. No se registra valor fiscal desde Motoria. El borrador toma placa, marca, modelo y año declarados y deja VIN y color como campos pendientes. El aviso «sin sello ni certificación de Motoria» sale en el formulario, el expediente del notario, la invitación, la revisión de la parte, «Mis traspasos» y el backoffice.

## D7. Límites y abuso
Solo notarios asignables hoy (`isAssignable`); máximo de expedientes externos abiertos por notario (`max-open-per-notary`, 200); un expediente abierto por notario y placa (índice único parcial); interruptor `motoria.notary.external.enabled`. Vendedor y comprador no pueden ser la misma identificación ni el propio notario. Los envíos de invitación están limitados. Motoria puede cancelar un externo; no puede reasignarlo (lo abrió ese notario con datos que las partes le confiaron a él).

## D8. Cobro
El módulo no cobra hoy una comisión de plataforma por expediente: cobra los **gastos del traspaso** (`TransferCostPort`, tarifa versionada). El trámite externo usa exactamente eso. No se creó una propiedad de tarifa externa porque no hay monto aprobado: si el dueño decide cobrarla, debe ser una propiedad de configuración (p. ej. `motoria.notary.external.platform-fee`) con valor solo en el perfil demo — **pendiente de decisión**.

## D9. Retención y minimización
Las invitaciones se borran con el resto del expediente en `CaseRetentionJob`. Al cancelar, las invitaciones no vinculadas se eliminan de inmediato. Pendiente: purga periódica de invitaciones vencidas y nunca vinculadas de expedientes que siguen abiertos.

## D10. Rol NOTARY
Se buscó un cliente de administración de Keycloak en el backend: no existe (aliados, repuestos y financiamiento también asignan sus roles a mano). No se agregó una integración con credenciales. Sigue pendiente en `add-inscripcion-notarios` 0.5.
