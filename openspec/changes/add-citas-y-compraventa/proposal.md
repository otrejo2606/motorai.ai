# Citas en puntos seguros y compraventa con notario aliado

## Why

La propuesta de valor de `define-plataforma-motoria` es «de la placa al traspaso en un solo lugar». Con el anuncio publicado (`publicacion-anuncios`) y los notarios aliados inscritos y verificados (`add-inscripcion-notarios`, V12), falta el tramo final de la venta: que comprador y vendedor se vean en un lugar seguro y que un **notario público aliado e independiente** haga el traspaso. Este cambio implementa la parte de coordinación de la capacidad `traspaso-notarial` (fase F5 del design de `define-plataforma-motoria`) y amplía `publicacion-anuncios` con las condiciones de venta. Motoria coordina; **no es notaría**: la escritura, la firma y la inscripción son trabajo del notario.

## What Changes

- **Condiciones de venta en el anuncio**: el vendedor puede marcar «Incluir el traspaso con un notario aliado (escritura de compraventa e inscripción)» (decisión 1 del dueño, redactada para no presentar a Motoria como notaría) y elegir quién paga honorarios y gastos (`SELLER`, `BUYER` o `SPLIT`). Se muestra como insignia en el detalle y como bandera booleana de búsqueda y faceta (`notarialTransfer`), con el patrón de banderas de `ListingSearchSql` y `ListingFacetService` (V13).
- **Puntos seguros**: catálogo administrado en el backoffice (nombre, provincia, cantón, dirección, horario semanal, activo); sin coordenadas. BACKOFFICE lo consulta y ADMIN lo edita.
- **Disponibilidad del vendedor**: franjas semanales por día y fechas bloqueadas, en un paso nuevo «Venta y citas» del asistente de venta.
- **Citas**: el comprador autenticado elige un punto seguro activo y una hora libre (cuadrícula fija, hora de Costa Rica); Motoria confirma, propone otra hora, cancela con motivo y registra si la visita se hizo o si alguien no asistió. Estados `REQUESTED`, `CONFIRMED`, `RESCHEDULE_PROPOSED`, `CANCELLED_BY_BUYER`, `CANCELLED_BY_SELLER`, `CANCELLED_BY_MOTORIA`, `COMPLETED`, `NO_SHOW`. Sin doble reserva del vehículo (índices únicos parciales y validación); si la hora se ocupa, el error trae otras horas libres.
- **Traspaso con notario aliado**: después de una cita realizada, comprador o vendedor pide el traspaso; quién paga y el precio se copian del anuncio. El backoffice asigna un notario **asignable** (habilitación, póliza y consentimientos vigentes según V12). El notario ve sus traspasos asignados y avanza el estado. Estados `REQUESTED`, `NOTARY_ASSIGNED`, `DOCUMENTS_PENDING`, `SCHEDULED`, `SIGNED`, `REGISTERED`, `CANCELLED`. Sin pagos en línea ni firma digital integrada.
- **Privacidad (Ley 8968)**: el teléfono y el correo de la otra parte solo se muestran con la cita `CONFIRMED` o `COMPLETED`; los datos que se comparten con el notario requieren el consentimiento separado y revocable de cada parte, guardado con fecha y versión del texto. La placa completa sigue fuera de la búsqueda pública.
- **Eventos por el outbox**: `appointment.requested`, `appointment.confirmed`, `appointment.reschedule.proposed`, `appointment.cancelled`, `notary.transfer.requested` y `notary.transfer.assigned`. No hay consumidor de correo: se publican y se documenta la limitación.
- **Migración V14** (`V14__citas_compraventa.sql`, rango F1): esquema nuevo `appointment`, tabla `notary.transfer_request` y dos columnas en `listing.listing`.

## Impact

- Specs: deltas de `traspaso-notarial` y `publicacion-anuncios`.
- Backend: módulo nuevo `appointment`; en `notary`, la solicitud de traspaso (`TransferRequest` y sus servicios y recursos); en `listing`, condiciones de traspaso, bandera de búsqueda y faceta; puertos `common/port` (`ListingSalePort`, `AppointmentPort`, `UserContactPort`) con sus adaptadores; `EventType`; `application.properties` (`motoria.appointment.*`, `motoria.notary.transfer-consent-version`).
- Frontend: `@motoria/api` (`appointments.ts`), `@motoria/ui` (fechas en hora de Costa Rica, cobertura i18n), `@motoria/i18n` (es y en), portal (paso de venta, detalle, «Mis citas», «Mis traspasos», portal del notario) y backoffice (puntos seguros, citas, traspasos).
- Sin variables de entorno nuevas obligatorias ni dependencias nuevas.
- Por verificar (puertas del dueño en tasks): lista real de puntos seguros y sus horarios, rol del operador en Keycloak, textos legales del consentimiento revisados por un abogado y honorarios de referencia del notario. Los aranceles notariales y los derechos de inscripción del Registro Nacional no se calculan en este cambio.
