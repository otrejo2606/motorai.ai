## ADDED Requirements

### Requirement: Puntos seguros de Motoria
El sistema DEBE (SHALL) mantener un catálogo de puntos seguros con nombre único por país, provincia, cantón, dirección, horario semanal y estado activo, sin coordenadas obligatorias; BACKOFFICE y ADMIN DEBEN (MUST) poder consultarlo, solo ADMIN DEBE (MUST) poder crearlo y editarlo, y el sistema NO DEBE (MUST NOT) aceptar citas nuevas en un punto inactivo.

#### Scenario: Punto con nombre repetido
- **WHEN** un ADMIN crea «Punto Motoria Escazú» y ya existe «punto motoria escazú» en Costa Rica
- **THEN** el sistema responde `APPOINTMENT_SAFE_POINT_NAME_TAKEN` y no guarda nada

#### Scenario: BACKOFFICE intenta editar
- **WHEN** un usuario con solo el rol BACKOFFICE intenta editar un punto seguro
- **THEN** el sistema responde 403 y el punto no cambia

#### Scenario: Punto inactivo
- **WHEN** un comprador pide una cita en un punto seguro que un ADMIN desactivó
- **THEN** el sistema responde `APPOINTMENT_SAFE_POINT_INACTIVE`

### Requirement: Disponibilidad semanal del vendedor
El sistema DEBE (SHALL) permitir que el vendedor dueño del anuncio declare franjas semanales por día (hora de Costa Rica, sin traslapes, inicio antes del fin) y fechas bloqueadas futuras, y DEBE (MUST) ofrecer al comprador solo franjas de la cuadrícula configurada que caben enteras en una ventana del vendedor y en el horario del punto seguro, dentro del horizonte y con el aviso mínimo configurados, fuera de las fechas bloqueadas.

#### Scenario: Ventanas traslapadas
- **WHEN** el vendedor guarda el lunes de 08:00 a 12:00 y el lunes de 11:00 a 14:00
- **THEN** el sistema responde `APPOINTMENT_AVAILABILITY_INVALID` con `APPOINTMENT_WINDOW_OVERLAP`

#### Scenario: Intersección con el punto seguro
- **WHEN** el vendedor está disponible el sábado de 08:00 a 12:00 y el punto seguro abre el sábado de 10:00 a 16:00, con franjas de 60 minutos
- **THEN** el comprador ve el sábado solo las franjas de las 10:00 y las 11:00, en hora de Costa Rica

#### Scenario: Fecha bloqueada
- **WHEN** el vendedor bloquea el 24 de diciembre
- **THEN** ese día no aparece ninguna franja aunque haya ventana semanal

### Requirement: Solicitud de cita sin doble reserva
El sistema DEBE (SHALL) permitir que un comprador autenticado, que no es el dueño del anuncio publicado, pida una cita eligiendo un punto seguro activo y una franja ofrecida, en estado `REQUESTED`, y NO DEBE (MUST NOT) permitir dos citas vigentes del mismo vehículo en la misma hora ni dos citas vigentes del mismo comprador en el mismo anuncio, con restricción en la base de datos además de la validación del servicio.

#### Scenario: El comprador pide una franja ya tomada
- **WHEN** el comprador pide el sábado a las 10:00 y otra persona tomó esa hora un instante antes
- **THEN** el sistema responde 409 `APPOINTMENT_SLOT_TAKEN` con otras horas libres en los detalles y el portal se las ofrece para elegir

#### Scenario: El mismo comprador pide dos veces a la vez
- **WHEN** el comprador envía al mismo tiempo, desde dos pestañas, dos solicitudes con horas distintas para el mismo anuncio
- **THEN** solo una cita queda guardada y la otra solicitud recibe `APPOINTMENT_ALREADY_ACTIVE`

#### Scenario: Hora fuera de la disponibilidad
- **WHEN** el comprador envía una hora que no está entre las franjas ofrecidas
- **THEN** el sistema responde `APPOINTMENT_SLOT_UNAVAILABLE`

#### Scenario: Cita en el propio anuncio
- **WHEN** el vendedor intenta pedir una cita en su propio anuncio
- **THEN** el sistema responde `APPOINTMENT_OWN_LISTING`

### Requirement: Estados de la cita
El sistema DEBE (SHALL) validar en el dominio las transiciones de la cita entre `REQUESTED`, `CONFIRMED`, `RESCHEDULE_PROPOSED`, `CANCELLED_BY_BUYER`, `CANCELLED_BY_SELLER`, `CANCELLED_BY_MOTORIA`, `COMPLETED` y `NO_SHOW`: el backoffice confirma, propone otra hora libre, cancela con motivo obligatorio y marca `COMPLETED` o `NO_SHOW` desde la hora de inicio; el comprador acepta la hora propuesta; cada parte cancela su cita vigente. Cualquier otra transición DEBE (MUST) responder `APPOINTMENT_INVALID_TRANSITION`.

#### Scenario: Aceptar la nueva hora
- **WHEN** Motoria propone el domingo a las 09:00 y el comprador acepta
- **THEN** la cita queda `CONFIRMED` el domingo a las 09:00 y se libera la hora anterior

#### Scenario: Cancelación de Motoria sin motivo
- **WHEN** el backoffice cancela una cita sin escribir motivo
- **THEN** el sistema responde `APPOINTMENT_REASON_REQUIRED`

#### Scenario: Marcar realizada antes de tiempo
- **WHEN** el backoffice marca `COMPLETED` una cita confirmada para mañana
- **THEN** el sistema responde `APPOINTMENT_NOT_STARTED`

#### Scenario: Persona ajena
- **WHEN** un usuario que no es comprador ni vendedor pide ver una cita
- **THEN** el sistema responde 404, sin revelar que existe

### Requirement: Contacto solo con la cita confirmada
El sistema NO DEBE (MUST NOT) mostrar a una parte el teléfono ni el correo de la otra antes de que la cita esté `CONFIRMED` o `COMPLETED` (Ley 8968), y NO DEBE (MUST NOT) incluir datos personales en los eventos de la cita.

#### Scenario: El comprador no ve el teléfono del vendedor hasta que la cita está confirmada
- **WHEN** el comprador abre «Mis citas» con su cita en `REQUESTED`
- **THEN** no ve el teléfono ni el correo del vendedor y el portal le dice que se mostrarán cuando Motoria confirme

#### Scenario: Cita confirmada
- **WHEN** el backoffice confirma la cita
- **THEN** el comprador ve el nombre, el teléfono y el correo del vendedor, y el vendedor los del comprador

### Requirement: Solicitud de traspaso con notario aliado
El sistema DEBE (SHALL) permitir que el comprador o el vendedor de una cita `COMPLETED` pida el traspaso cuando el anuncio lo incluye, copiando del anuncio quién paga, el precio y la moneda; NO DEBE (MUST NOT) aceptar un segundo traspaso abierto del mismo anuncio, y NO DEBE (MUST NOT) presentar a Motoria como notaría: el traspaso lo hace un notario público aliado e independiente.

#### Scenario: Sin visita realizada
- **WHEN** el comprador pide el traspaso sin una cita `COMPLETED` en ese anuncio
- **THEN** el sistema responde `TRANSFER_APPOINTMENT_REQUIRED`

#### Scenario: Anuncio sin traspaso incluido
- **WHEN** el anuncio no incluye la compraventa con notario aliado
- **THEN** el sistema responde `TRANSFER_NOT_OFFERED`

#### Scenario: Pagador del anuncio
- **WHEN** el anuncio indica que paga el comprador y el vendedor pide el traspaso
- **THEN** el traspaso queda `REQUESTED` con quien paga `BUYER` y no cambia aunque luego se edite el anuncio

### Requirement: Asignación de notario habilitado
El sistema DEBE (SHALL) permitir que el backoffice asigne o reasigne un notario a un traspaso antes de la firma, y DEBE (MUST) aceptar solo notarios `ACTIVE` que hoy son asignables según la inscripción de notarios (habilitación de la DNN, Colegio, firma digital declarada y póliza de responsabilidad civil vigentes, con consentimientos vigentes) y que no son parte de la venta.

#### Scenario: El backoffice solo puede asignar notarios con habilitación y póliza vigentes
- **WHEN** el backoffice intenta asignar un notario cuya póliza venció ayer
- **THEN** el sistema responde `TRANSFER_NOTARY_NOT_ASSIGNABLE` y ese notario no aparece en la lista de asignables

#### Scenario: Asignación válida
- **WHEN** el backoffice asigna un notario asignable
- **THEN** el traspaso pasa a `NOTARY_ASSIGNED`, el notario lo ve en «Traspasos asignados» y se publica `notary.transfer.assigned`

### Requirement: Avance del traspaso por el notario
El sistema DEBE (SHALL) permitir que solo el notario asignado avance el traspaso por `DOCUMENTS_PENDING`, `SCHEDULED`, `SIGNED` y `REGISTERED` según las transiciones permitidas, y DEBE (MUST) exigir para `SCHEDULED` una fecha futura y el consentimiento vigente de ambas partes. Las partes DEBEN (MUST) poder cancelar antes de la firma; el backoffice, con motivo obligatorio.

#### Scenario: Programar sin consentimientos
- **WHEN** el notario programa la firma y el vendedor no ha autorizado compartir sus datos
- **THEN** el sistema responde `TRANSFER_CONSENT_PENDING`

#### Scenario: Salto de estado
- **WHEN** el notario intenta pasar de `NOTARY_ASSIGNED` a `REGISTERED`
- **THEN** el sistema responde `TRANSFER_INVALID_TRANSITION`

#### Scenario: Notario no asignado
- **WHEN** otro notario pide ver el traspaso
- **THEN** el sistema responde 404

### Requirement: Consentimiento separado para compartir datos con el notario
El sistema DEBE (SHALL) pedir a cada parte un consentimiento explícito, separado y revocable para compartir su nombre, teléfono y correo con el notario asignado, mostrando el texto completo antes de otorgarlo y guardando fecha y versión del texto; un consentimiento DEBE (MUST) considerarse vigente solo si no fue revocado y su versión es la vigente, y el sistema NO DEBE (MUST NOT) mostrar al notario los datos de una parte sin ese consentimiento vigente ni aceptar una versión del texto distinta de la vigente.

#### Scenario: Versión vieja del texto
- **WHEN** una parte envía su consentimiento con una versión anterior del texto
- **THEN** el sistema responde `TRANSFER_CONSENT_VERSION_OUTDATED` y no lo guarda

#### Scenario: Revocación
- **WHEN** el comprador revoca su consentimiento
- **THEN** el notario deja de ver los datos del comprador y la revocación queda con su fecha

#### Scenario: Cambia el texto del consentimiento
- **WHEN** Motoria publica una versión nueva del texto y el vendedor había autorizado con la anterior
- **THEN** el notario deja de ver los datos del vendedor, no puede programar la firma y «Mis traspasos» le muestra al vendedor el texto nuevo para autorizar de nuevo

### Requirement: Eventos de citas y traspasos sin envío de correo
El sistema DEBE (SHALL) publicar por el outbox transaccional `appointment.requested`, `appointment.confirmed`, `appointment.reschedule.proposed`, `appointment.cancelled`, `notary.transfer.requested` y `notary.transfer.assigned` sin datos personales, y NO DEBE (MUST NOT) afirmar en el portal que se envían correos mientras no exista un consumidor de notificaciones.

#### Scenario: Confirmación publicada
- **WHEN** el backoffice confirma una cita
- **THEN** se guarda en el outbox `appointment.confirmed` con el id de la cita, del anuncio y el estado, sin nombres, teléfonos ni correos
