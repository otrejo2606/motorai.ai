# Design: citas en puntos seguros y compraventa con notario aliado

## D1. Esquemas, módulos y migración

- **`appointment`** (esquema y módulo nuevos): `safe_point`, `availability_window`, `availability_exception` (fechas bloqueadas) y `appointment`. Un esquema propio, como cada módulo del repositorio, porque las citas no pertenecen ni al anuncio ni al notario: las usa el comprador antes de que exista traspaso.
- **`notary.transfer_request`**: la solicitud de traspaso vive en el esquema y el módulo `notary`. El traspaso solo existe para asignarse a un notario inscrito en V12 y la regla de asignabilidad (`NotaryApplication.isAssignable`) ya está en ese módulo; un esquema `transfer` aparte obligaría a otro puerto solo para leerla.
- **`listing.listing`**: columnas `includes_notarial_transfer boolean NOT NULL DEFAULT false` y `transfer_cost_payer varchar(10)` con CHECK (`SELLER`, `BUYER`, `SPLIT`) y la coherencia «incluido ⇔ hay pagador»; índice parcial para la bandera de búsqueda.
- **Sin FK ni joins entre esquemas**: los módulos se hablan por puertos de `common/port`. `ListingSalePort` (listing → appointment y notary: anuncio publicado, vendedor, vehículo, condiciones de venta), `AppointmentPort` (appointment → notary: cita realizada y sus partes) y `UserContactPort` (user → appointment y notary: nombre, teléfono y correo, solo cuando la regla de privacidad lo permite).
- **Migración `V14__citas_compraventa.sql`** en el rango de F1 (V1 a V19; F2 reserva V20 a V39). Revisado el 2026-12-02: ninguna rama local o remota ni worktree de `D:/motor.ai/*` usa V14. Auditoría completa (las cuatro columnas `created_at`, `created_by`, `updated_at` y `updated_by` de `AuditableEntity`) en todas las tablas nuevas; el archivo es ASCII puro, como V1 a V13; CHECK de estados iguales a los enums Java. Sin GRANT ni RLS: ninguna migración del repositorio los usa (un solo usuario de base de datos).

## D2. Puntos seguros

Nombre (único por país sin distinguir mayúsculas), provincia, cantón, dirección, horario semanal (lista JSON de textos `DAY HH:mm HH:mm`, por ejemplo `MONDAY 08:00 17:00`) y activo. Sin coordenadas. `GET /safe-points` (autenticado) lista los activos; `/admin/safe-points` lista todos para BACKOFFICE y ADMIN y solo ADMIN crea y edita. Un punto inactivo no recibe citas nuevas; las existentes siguen su curso.

## D3. Estados de la cita

| Desde | Hacia | Quién |
|---|---|---|
| (ninguno) | `REQUESTED` | comprador autenticado, no dueño del anuncio |
| `REQUESTED` | `CONFIRMED` | backoffice |
| `REQUESTED`, `CONFIRMED`, `RESCHEDULE_PROPOSED` | `RESCHEDULE_PROPOSED` | backoffice (propone otra hora libre) |
| `RESCHEDULE_PROPOSED` | `CONFIRMED` (en la hora propuesta) | comprador |
| `REQUESTED`, `CONFIRMED`, `RESCHEDULE_PROPOSED` | `CANCELLED_BY_BUYER` / `CANCELLED_BY_SELLER` | la parte (motivo opcional) |
| `REQUESTED`, `CONFIRMED`, `RESCHEDULE_PROPOSED` | `CANCELLED_BY_MOTORIA` | backoffice (motivo obligatorio, `APPOINTMENT_REASON_REQUIRED`) |
| `CONFIRMED` | `COMPLETED` / `NO_SHOW` | backoffice, solo desde la hora de inicio (`APPOINTMENT_NOT_STARTED`) |

Otra transición responde 409 `APPOINTMENT_INVALID_TRANSITION`. Un comprador tiene como máximo una cita vigente por anuncio (`APPOINTMENT_ALREADY_ACTIVE`) y no puede citarse en su propio anuncio (`APPOINTMENT_OWN_LISTING`). Quien no es parte recibe 404 (no se revela que la cita existe).

## D4. Rol del operador

Se reutilizan `BACKOFFICE` y `ADMIN`, que ya operan las demás bandejas (`STAFF_ROLES` del backoffice). Crear `APPOINTMENT_OPERATOR` exigiría configurarlo en Keycloak antes de poder probar nada y no separa hoy ninguna responsabilidad real. Si el dueño quiere separar el equipo de citas, el cambio es agregar el rol a `Roles`, a los `@RolesAllowed` de `BackofficeAppointmentResource` y `BackofficeTransferResource` y a `STAFF_ROLES` (puerta 0.2). El catálogo de puntos seguros solo lo edita ADMIN.

## D5. Franjas y zona horaria

- Todo se calcula en `America/Costa_Rica` (UTC-6, sin horario de verano) y se guarda como `timestamptz`; el portal muestra las horas con `Intl` en esa zona aunque el navegador esté en otra.
- **Cuadrícula fija** de `motoria.appointment.slot-minutes` (60 por defecto, entre 15 y 240) desde la medianoche: una franja se ofrece si cabe entera dentro de una ventana del vendedor **y** del horario del punto seguro ese día, y el día no está bloqueado.
- Horizonte de `horizon-days` (14) y aviso mínimo de `min-notice-hours` (24) para el comprador. El backoffice puede proponer horas con menos aviso (no aplica el mínimo).
- Disponibilidad: hasta 28 ventanas sin traslapes (`APPOINTMENT_WINDOW_OVERLAP`, `APPOINTMENT_WINDOW_RANGE_INVALID`, `APPOINTMENT_TOO_MANY_WINDOWS`) y hasta 60 fechas bloqueadas futuras dentro de 366 días (`APPOINTMENT_BLOCKED_DATE_INVALID`). Se reemplaza completa con `PUT /appointments/listings/{id}/availability` (vendedor dueño o ADMIN).
- En el portal, el paso «Venta y citas» permite una ventana por día; el backend admite varias.

## D6. Doble reserva

- En la base: índices únicos parciales `ux_appointment_vehicle_slot (vehicle_id, starts_at)` y `ux_appointment_vehicle_proposed_slot (vehicle_id, proposed_starts_at)` sobre las citas vigentes, y `ux_appointment_listing_buyer_active (listing_id, buyer_id)`. Índice `ix_appointment_vehicle_starts (vehicle_id, starts_at)` para la consulta de horas ocupadas del vehículo (`ACTIVE_FOR_VEHICLE`).
- En el servicio: antes de guardar se calculan las horas libres alternativas (sin la pedida) y se comprueba que la hora sigue ofrecida y libre; si está tomada, 409 `APPOINTMENT_SLOT_TAKEN` con hasta 5 de esas horas en `details` (ISO-8601).
- Carrera: se guarda con `persistAndFlush` (o `flush`); si otra solicitud gana, la violación de unicidad (`23505`) se traduce sin consultar dentro del `catch` (la transacción quedó abortada) según el nombre de la restricción: `ux_appointment_listing_buyer_active` responde `APPOINTMENT_ALREADY_ACTIVE` (el mismo comprador dos veces) y cualquier otra responde `APPOINTMENT_SLOT_TAKEN` con las alternativas calculadas antes de guardar. Igual cuando el backoffice propone otra hora y cuando el comprador acepta la propuesta. El portal ofrece las alternativas como botones. Límite: si el mismo comprador pide la misma hora en dos pestañas a la vez, PostgreSQL puede reportar primero el índice de la hora y la respuesta es `APPOINTMENT_SLOT_TAKEN`; en ambos casos solo queda una cita. Si el servidor no da el nombre de la restricción (mensajes en otro idioma), también responde `APPOINTMENT_SLOT_TAKEN`.

## D7. Traspaso con notario aliado

| Desde | Hacia | Quién |
|---|---|---|
| (ninguno) | `REQUESTED` | comprador o vendedor de una cita `COMPLETED` |
| `REQUESTED`, `NOTARY_ASSIGNED`, `DOCUMENTS_PENDING`, `SCHEDULED` | `NOTARY_ASSIGNED` | backoffice (asignar o reasignar; borra la fecha programada) |
| `NOTARY_ASSIGNED` | `DOCUMENTS_PENDING`, `SCHEDULED` | notario asignado |
| `DOCUMENTS_PENDING` | `SCHEDULED` | notario asignado |
| `SCHEDULED` | `DOCUMENTS_PENDING`, `SIGNED` | notario asignado |
| `SIGNED` | `REGISTERED` | notario asignado |
| antes de `SIGNED` | `CANCELLED` | una parte (motivo opcional) o el backoffice (motivo obligatorio) |

- Solo se pide si el anuncio incluye el traspaso (`TRANSFER_NOT_OFFERED`), hay una cita `COMPLETED` del usuario en ese anuncio (`TRANSFER_APPOINTMENT_REQUIRED`) y no hay otro traspaso abierto del anuncio (`TRANSFER_ALREADY_REQUESTED`, con índice único parcial).
- `SCHEDULED` exige fecha futura (`TRANSFER_SCHEDULE_REQUIRED`, `TRANSFER_SCHEDULE_IN_PAST`) y el consentimiento vigente de ambas partes con la versión vigente del texto (`TRANSFER_CONSENT_PENDING`, D8).
- El backoffice solo puede asignar notarios `ACTIVE` y asignables hoy (`isAssignable`: DNN, Colegio, firma digital si se declaró y póliza vigentes, y consentimientos vigentes), que no sean parte de la venta (`TRANSFER_NOTARY_NOT_ASSIGNABLE`).
- Al pasar a `REGISTERED` el anuncio **no** se marca vendido automáticamente; el vendedor lo marca como hoy (fuera de alcance).

## D8. Privacidad y consentimiento (Ley 8968)

- **Cita**: cada parte ve el nombre, teléfono y correo de la otra solo con la cita `CONFIRMED` o `COMPLETED`. Antes, el portal dice que se mostrarán al confirmar. El backoffice ve ambos contactos para coordinar. Los eventos no llevan datos personales.
- **Traspaso**: el notario ve los datos de cada parte solo si esa parte dio su consentimiento, no lo revocó y lo dio sobre el texto vigente. Las partes no ven los datos de la otra en el traspaso (ya los tienen por la cita). El consentimiento es por parte, separado de cualquier otro, revocable en «Mis traspasos» y se guarda con fecha y versión del texto (`motoria.notary.transfer-consent-version`, servida en `GET /transfers/consent-version`). Si la versión enviada no es la vigente: 400 `TRANSFER_CONSENT_VERSION_OUTDATED`.
- **Vigencia por versión**: un consentimiento está vigente solo si se dio, no se revocó y su versión es la vigente (`TransferRequest.hasConsent(parte, versiónVigente)`, usado en la puerta de `SCHEDULED`, en lo que ve el notario y en `granted` de la respuesta). Al cambiar el texto, los consentimientos anteriores dejan de valer y «Mis traspasos» muestra el texto nuevo con el botón «Autorizar»; el registro anterior (versión y fecha) se conserva hasta que la parte autoriza de nuevo.
- El texto completo del consentimiento se muestra siempre antes de la casilla o del botón que lo otorga.
- La placa completa sigue fuera de la búsqueda y del detalle públicos; la cita y el traspaso usan ids, no la placa.

## D9. Quién paga

El vendedor elige `SELLER`, `BUYER` o `SPLIT` al incluir el traspaso (`PUT /listings/{id}/notarial-transfer`; sin pagador: `LISTING_TRANSFER_PAYER_REQUIRED`). Al pedir el traspaso, el pagador, el precio y la moneda se **copian** del anuncio: un cambio posterior del anuncio no altera un traspaso en curso. Motoria no calcula ni cobra honorarios en esta versión.

## D10. Eventos y limitación del correo

Se publican por el outbox transaccional (`EventType`): `appointment.requested`, `appointment.confirmed`, `appointment.reschedule.proposed`, `appointment.cancelled`, `notary.transfer.requested` y `notary.transfer.assigned`. Los payloads llevan ids, estado y fechas, sin datos personales. **El módulo `notification` no tiene hoy consumidor de correo ni de SMS**: nadie recibe avisos todavía; las partes ven los cambios en «Mis citas» y «Mis traspasos». El consumidor es un cambio aparte.

## D11. Frontend y accesibilidad

- Portal: paso «Venta y citas» en el asistente (después de «Equipamiento», antes de «Fotos»), insignia y panel «Agendar cita para ver el vehículo» en el detalle, «Mis citas» (pestañas comprador y vendedor), «Mis traspasos» y «Traspasos asignados» del notario (`/notary/transfers`, enlazado desde su página).
- Backoffice: «Puntos seguros», «Citas» y «Traspasos» en el menú del personal.
- `fieldset` y `legend` en cada grupo de opciones, foco al abrir el panel de agenda, controles de 44 px como mínimo, tokens de color que cambian en modo oscuro, móvil primero, mensajes con `aria-live` al cargar horas.
- Agregar el paso «sale» corre una posición el índice del paso más lejano guardado en `sessionStorage`; como mucho, un borrador abierto muestra un paso más como visitado (brecha aceptada, tasks 2.3). Igual el paso «Venta y citas», que admite una ventana por día aunque el backend admite varias (D5).
- Las horas del horario semanal («HH:mm») se muestran con el formato del idioma (`useFormat().hhmm`).
- Índices de las bandejas del traspaso según sus consultas reales: `ix_transfer_request_status (status, status_changed_at, id)` (`pageByStatuses`) y `ix_transfer_request_notary (notary_user_id, status_changed_at DESC)` (`pageByNotary`).

## D12. Fuera de alcance

Pagos en línea y cobro de honorarios, firma digital integrada (Ley 8454), escritura y presentación al Registro Nacional desde Motoria, recordatorios automáticos y envío de correos o SMS, coordenadas y mapas de los puntos seguros, cálculo de aranceles y derechos de inscripción, y marcar el anuncio vendido al inscribirse el traspaso.
