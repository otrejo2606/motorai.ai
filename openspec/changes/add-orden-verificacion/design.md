# Design: orden de verificación

## D1. Alcance y reutilización

No se crean módulos de registro ni de inspección nuevos: la consulta registral usa `VehicleRegistryPort` (registra la placa con `registerPlate` y consulta con `checkForVerification`, propósito `ANALYST`, que reutiliza datos frescos igual que la consulta de anuncios); los aliados salen de `PartnerSchedulingPort`; una inspección existente se vincula por id. El cobro es el de `add-cobros-motoria`.

La revisión visual con IA de fotos que no pertenecen a un anuncio de Motoria todavía no tiene flujo propio (la inspección exige un anuncio): el analista resume el análisis en la orden y puede vincular la inspección cuando el vehículo también está publicado en Motoria. Ver D8.

## D2. Estados y pago

| Desde | Evento | Hacia |
|---|---|---|
| — | La persona crea la orden (precio aceptado = configurado) | `PENDING_PAYMENT` + cobro abierto en la misma transacción |
| `PENDING_PAYMENT` | `onPaid` del cobro de la orden | `PAID` (cola del backoffice) |
| `PENDING_PAYMENT` | `onUnpaid` (vencido o rechazado) o cancelación de la persona | `CANCELLED` |
| `PAID` | El operador la toma | `IN_PROGRESS` |
| `IN_PROGRESS` | `FULL` con aliado asignado: esperar al propietario | `WAITING_OWNER` |
| `WAITING_OWNER` | El propietario llevó el vehículo | `IN_PROGRESS` |
| `IN_PROGRESS` | Registro con datos (`DATA` o `NO_DATA`), revisión visual, conclusión y resultado; en `FULL` además aliado y revisión mecánica | `DELIVERED` |
| `PAID`, `IN_PROGRESS`, `WAITING_OWNER` | El `ADMIN` devuelve el pago con motivo | `REFUNDED` y `ChargePort.refundPaid` |

`onPaid` responde `false` si la orden ya no espera ese cobro (cancelada): el módulo de pagos la reembolsa (design D3 de cobros). Cada transición se valida en la entidad y en CHECK de V73.

## D3. Código

`VER-` + 5 caracteres de `23456789ABCDEFGHJKMNPQRSTUVWXYZ` (sin 0/O ni 1/I/L), `SecureRandom`, único en la base; el servicio reintenta ante una colisión.

## D4. Precios y límites

`motoria.verification.price.basic` (29) y `.full` (99) en `motoria.verification.currency` (USD). Precio vacío o sin proveedor de pago: el nivel no se ofrece (`VERIFICATION_NOT_AVAILABLE`). El portal envía `acceptedPrice` y el backend lo compara (`VERIFICATION_PRICE_MISMATCH`). Máximo 3 órdenes sin pagar por persona (`VERIFICATION_TOO_MANY_OPEN`, OWASP A04).

## D5. Informe compartido

- Token de 32 bytes aleatorios en base64url (43 caracteres); se guarda solo `SHA-256` (índice único parcial). La persona lo ve una vez al crearlo; puede crear otro (reemplaza) o desactivarlo.
- `GET /verification-reports/{token}`: público, valida la forma antes de consultar, y responde 404 igual para token mal formado, desconocido, desactivado o vencido. Cabeceras `X-Robots-Tag: noindex, nofollow`, `Cache-Control: no-store`, `Referrer-Policy: no-referrer`. El portal marca `/informe/` y `/mis-verificaciones` como privados (meta `noindex` y `robots.txt`).
- El informe no lleva datos de contacto: código, placa, nivel, fechas, sección registral (estado, impedimentos, atributos públicos), resúmenes, aliado (nombre y provincia), conclusión y resultado.

## D6. Backoffice

`/backoffice/verification-orders` (`BACKOFFICE`, `ADMIN`): sin filtro lista las pagadas sin entregar, de la más antigua a la más nueva. Acciones: `start`, `registry-check` (fuera de transacción, como la consulta de anuncios), `partner`, `waiting-owner`, `owner-ready`, `inspection`, `results`, `deliver` y `refund` (`ADMIN`, auditado). La vista indica qué falta para entregar.

## D7. Datos personales y seguridad

Contacto (nombre, teléfono, correo opcional) solo para coordinar; visible al operador, nunca en el informe. La declaración de autorización del propietario guarda su versión (`motoria.verification.consent-version`); el texto debe revisarlo un abogado antes de producción. Otra persona que pida una orden ajena recibe 404 (sin enumeración, A01).

## D8. Pendiente

- Revisión con IA de fotos externas: hoy la resume el analista; falta permitir una inspección sin anuncio (o subir fotos a la orden) para correr `InspectionVisionPort`.
- Agenda con el aliado: hoy el operador coordina y marca `WAITING_OWNER`; falta reservar la cita con `PartnerSchedulingPort` desde la orden.
- Facturación electrónica del cobro (puerta 0.7 de cobros) y liquidación al aliado.
