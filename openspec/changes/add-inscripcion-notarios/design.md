# Design

## D1. Módulo, esquema y migración

- Módulo nuevo `ai.motoria.notary` con la estructura de siempre: `domain`, `dto`, `event`, `exception`, `mapper`, `repository`, `rest`, `service`. Es el módulo `notary` que `define-plataforma-motoria` reservó para `traspaso-notarial`.
- Esquema propio `notary` en `V12__notary.sql`, dentro del rango de F1 (V1 a V19; V11 es `add-caracteristicas-vehiculo`). No se usa el esquema ni la tabla `partner`: el módulo de aliados de F2 (V20 en adelante) vive en otra rama y no está en master.
- Tablas, todas con `created_at`, `created_by`, `updated_at` y `updated_by` (design D2 de `add-mvp-placa-publicacion`):
  - `notary.notary_application`: una por usuario (`UNIQUE (user_id)`), con todos los datos declarados, la verificación por certificación, las vigencias y la revisión. `CHECK` de estado, tipo de identificación, provincia, moneda, monto mayor que cero, listas jsonb y fechas coherentes.
  - `notary.notary_document`: un documento vigente por tipo (`UNIQUE (application_id, document_type)`), con su revisión; `media_id` es un UUID sin clave foránea (otro módulo), validado por el servicio con el puerto de media.
  - `notary.notary_status_change`: historial de estados (quién en `created_by`, cuándo y por qué).
- Horario, modalidades y provincias de cobertura son listas jsonb de textos, como `listing.vehicle_features` (V11). Cada horario se guarda como `"MONDAY 08:00 17:00"`, así la entidad no necesita mapear objetos JSON.
- La provincia es un enum propio del módulo con los mismos códigos que el catálogo de `listing`: los módulos solo comparten `common`.

## D2. Estados y transiciones

| Desde | Acción | Hacia | Quién |
|---|---|---|---|
| (ninguno) | primer guardado | `DRAFT` | solicitante |
| `DRAFT`, `CHANGES_REQUESTED`, `REJECTED` | enviar (completa) | `PENDING` | solicitante |
| `PENDING` | aprobar | `ACTIVE` | ADMIN |
| `PENDING` | pedir correcciones (comentario obligatorio) | `CHANGES_REQUESTED` | ADMIN |
| `PENDING` | rechazar (motivo obligatorio) | `REJECTED` | ADMIN |
| `ACTIVE` | suspender (motivo obligatorio) | `SUSPENDED` | ADMIN |
| `SUSPENDED` | reactivar (nota opcional) | `ACTIVE` | ADMIN |

- `PENDING` es el único estado que el solicitante no puede editar: el administrador está revisando.
- El rechazo no es definitivo: el solicitante corrige y vuelve a enviar (decisión del dueño). La misma fila pasa de `REJECTED` a `PENDING`.
- Después de la primera aprobación (`ACTIVE` o `SUSPENDED`) el solicitante puede renovar vigencias y documentos, pero no cambiar el nombre, la identificación, el carné ni el código de la DNN (`NOTARY_IDENTITY_LOCKED`). Un cambio de identidad se pide a Motoria.
- Cada transición deja una fila en `notary_status_change`, también el primer guardado: (ninguno) a `DRAFT` (`NotaryApplication.creationChange`). El backoffice muestra una fila sin estado de origen como «Solicitud creada como…» (`notary.backoffice.historyCreated`).

## D3. Verificación manual por certificación

- Cuatro certificaciones (`NotaryCredential`): `BAR_STANDING` (al día con el Colegio), `DNN_HABILITATION`, `DIGITAL_SIGNATURE` (solo si el notario la declara) y `LIABILITY_POLICY`.
- El administrador las verifica a mano:
  - el Colegio y la DNN, contra sus consultas públicas y los documentos adjuntos;
  - la póliza, contra la copia o el certificado de cobertura adjunto;
  - la firma digital, sin documento adjunto (decisión: no se pide), contra la consulta pública de certificados de firma digital del BCCR (Soporte Firma Digital).

  Los tres enlaces son configurables en el backoffice (`VITE_DNN_LOOKUP_URL`, `VITE_BAR_LOOKUP_URL` y `VITE_SIGNATURE_LOOKUP_URL`, `notaryLookups` de `config.ts`); las direcciones exactas las confirma el dueño (tasks 0.1). El de firma se muestra junto a la verificación de `DIGITAL_SIGNATURE`. Cada verificación guarda quién y cuándo (`*_verified_by`, `*_verified_at`); también se puede retirar.
- Si el solicitante cambia los datos de una sección (Colegio, DNN, firma o póliza) o reemplaza el documento que la respalda, esa verificación se borra y hay que hacerla de nuevo. Cambiar la persona o la notaría no borra verificaciones.
- Aprobar o reactivar exige: todas las certificaciones exigidas verificadas, los cinco documentos aceptados, todo vigente ese día y los dos consentimientos otorgados (`NOTARY_APPROVAL_INCOMPLETE`, con lo que falta en `details`, incluido `NOTARY_CONSENT_WITHDRAWN`; design D13).
- La cola es solo para `ADMIN`, como pidió el dueño (`@RolesAllowed(ADMIN)` en `/admin/notaries` y ruta del backoffice con `RequireRole ADMIN`). Un administrador no puede revisar su propia solicitud (`NOTARY_SELF_REVIEW_FORBIDDEN`). Los borradores no se ven en el backoffice.
- El detalle compara la cédula declarada con la identidad verificada del perfil (`UserIdentityPort`, hash con llave; `MATCH`, `MISMATCH` o `UNKNOWN`) y muestra el nivel de identidad. Es informativo.

## D4. Unicidad

- Un registro por usuario: `UNIQUE (user_id)`; el primer `PUT` crea y los siguientes actualizan.
- Carné del Colegio y código de la DNN únicos entre las solicitudes en curso o aprobadas: `PENDING`, `CHANGES_REQUESTED`, `ACTIVE` y `SUSPENDED` (índices únicos parciales de V12 más una consulta previa en el servicio, `NOTARY_BAR_CARD_TAKEN` y `NOTARY_DNN_CODE_TAKEN`).
- Decisión: los borradores tampoco reservan el número, además de las rechazadas que pidió el dueño. Si un borrador lo reservara, cualquiera podría bloquear el carné de otro notario con solo guardar un borrador. Al enviar se vuelve a comprobar.
- Dos guardados simultáneos que chocan con un índice único responden 409 `NOTARY_CONFLICT`.

## D5. Documentos

- Clase nueva de `media`: `NOTARY_DOCUMENT`, PDF, JPEG o PNG, privada, con tamaño máximo `motoria.media.max-size.notary-document` (10 MB, igual que los demás documentos). La sube cualquier usuario autenticado; el flujo es el de siempre: URL prefirmada, PUT y confirmación con firma de contenido y tamaño.
- Tipos (`NotaryDocumentType`), todos obligatorios para enviar: `DNN_CERTIFICATE`, `BAR_STANDING_CERTIFICATE`, `BAR_CARD_FRONT`, `IDENTITY_DOCUMENT` y `LIABILITY_POLICY` (copia de la póliza o certificado de cobertura vigente; reemplaza el «opcionalmente póliza o garantía» del primer encargo).
- Al adjuntar se comprueba que el archivo sea del solicitante, esté confirmado, sea `NOTARY_DOCUMENT` y no se use para dos tipos (`NOTARY_DOCUMENT_INVALID`). Reemplazarlo vuelve su revisión a `PENDING`.
- Revisión por documento: `PENDING`, `ACCEPTED` o `REJECTED` con motivo obligatorio (`NOTARY_DOCUMENT_REASON_REQUIRED`); con un documento rechazado no se puede enviar (`NOTARY_DOCUMENT_REJECTED`).
- Vista del administrador: los PDF se muestran como imágenes de página generadas en el servidor (se amplió `MediaPort.ensurePdfPageImages` a `NOTARY_DOCUMENT`, con prefijo `notary-pages/`), como exige el design D5 de `add-mvp-placa-publicacion`. Las imágenes se abren con URL de lectura de corta duración. Cada lectura queda en la bitácora de `media` con el propósito `NOTARY_REVIEW`.
- PDF largos: media solo genera las primeras `motoria.media.pdf.max-pages` páginas (10; el valor global no se cambia) y no guarda el total de páginas del PDF, ni el backoffice lo conoce. Por eso el aviso no puede decir «N de M». La vista devuelve `maxPages` y `pageLimitReached` (se llegó al límite), y el backoffice avisa «Se muestran solo las primeras N páginas: el documento puede tener más» (`notary.backoffice.pageLimit`). Un PDF de exactamente N páginas también muestra el aviso. Si el administrador necesita el resto, pide al notario un archivo más corto.
- La carga en el portal muestra el avance: `uploadFileWithProgress` hace el mismo flujo que `uploadFile`, pero el PUT va por `XMLHttpRequest`.

## D6. Vigencias, alertas y asignación

- Vencimientos que cuentan: constancia de la DNN (`dnn_certificate_expires_on`), constancia del Colegio (`bar_standing_valid_until`, declarada por el notario: la fecha de la constancia sola no dice hasta cuándo vale), certificado de firma digital (si la declara) y póliza (`policy_valid_until`; además la póliza debe haber empezado, `policy_valid_from`).
- `NotaryApplication.isAssignable(fecha)`: estado `ACTIVE`, todas las certificaciones exigidas verificadas, todas vigentes ese día y los dos consentimientos otorgados (design D13). El cambio de citas y compraventa lo consulta por `common/port/NotaryAssignmentPort.isAssignable(userId, fecha)`. Se calcula siempre con la fecha, así un vencido deja de ser asignable aunque el job no haya corrido.
- `earliest_expiry_on` guarda el vencimiento más próximo de las certificaciones exigidas (se recalcula en cada cambio) para filtrar la cola en SQL sin funciones de fecha.
- Alertas (`ExpiryAlert`): `EXPIRED` si alguna fecha ya pasó; `EXPIRING_SOON` si alguna vence dentro de `motoria.notary.expiry-warning-days` (30 por defecto, incluido el día 30); `NONE` en otro caso. La cola filtra por `ANY`, `EXPIRING_SOON` o `EXPIRED`.
- Job diario `NotaryExpiryJob` (`quarkus-scheduler`, ya en el proyecto; `motoria.notary.expiry-job.cron`, por defecto 06:15): marca `lapsed_at` en los `ACTIVE` vencidos y publica `notary.credentials.lapsed` una sola vez por vencimiento. `lapsed_at` se limpia al renovar. Se desactiva con `motoria.notary.expiry-job.enabled=false` (perfil de pruebas).
- Renovación: un `ACTIVE` actualiza la fecha y el documento; esa certificación queda sin verificar y el notario no es asignable hasta que el administrador la verifique de nuevo. Se prefirió eso a dejar asignable un dato sin verificar; el aviso de 30 días da tiempo para renovar antes del vencimiento.

## D7. Validaciones y códigos

- Al guardar (borrador incompleto sí, mal formado no; `400 NOTARY_DATA_INVALID` con los códigos en `details`):
  - cédula de 9 dígitos que no empieza con 0, o DIMEX de 11 o 12 dígitos, después de quitar guiones y espacios (`NOTARY_ID_NUMBER_INVALID`, `NOTARY_ID_TYPE_REQUIRED`); si cambia el tipo hay que escribir el número de nuevo;
  - carné numérico de 1 a 6 dígitos (`NOTARY_BAR_CARD_INVALID`);
  - código de la DNN con letras, dígitos y guiones, hasta 20 (`NOTARY_DNN_CODE_INVALID`; el formato real está por confirmar con la DNN);
  - teléfonos con 8 a 15 dígitos (`NOTARY_PHONE_INVALID`) y correo válido (Bean Validation `@Email`, `VALIDATION_ERROR`);
  - fechas coherentes: incorporación y fecha de la constancia no futuras; vigencia del Colegio no anterior a su constancia; habilitación no futura ni anterior a la incorporación al Colegio; vencimiento de la DNN posterior a la habilitación; fin de la póliza posterior a su inicio;
  - escritura digital solo con firma digital (`NOTARY_DIGITAL_DEED_REQUIRES_SIGNATURE`); cada horario con cierre posterior a la apertura;
  - póliza: monto mayor que cero y de hasta 13 enteros y 2 decimales (`NOTARY_POLICY_AMOUNT_INVALID`), número con letras, dígitos, espacios, `/`, `.` y `-` (`NOTARY_POLICY_NUMBER_INVALID`), fechas (`NOTARY_POLICY_DATES_INVALID`).
- Al enviar (`422 NOTARY_SUBMISSION_INVALID`):
  - campos obligatorios (`NOTARY_FIELDS_MISSING` seguido de los nombres de campo);
  - las dos declaraciones (`NOTARY_DECLARATION_REQUIRED`);
  - consentimientos con la versión vigente (`NOTARY_CONSENT_REQUIRED`);
  - nada vencido ese día (`NOTARY_BAR_STANDING_EXPIRED`, `NOTARY_DNN_EXPIRED`, `NOTARY_SIGNATURE_EXPIRED`, `NOTARY_POLICY_EXPIRED`) y póliza ya iniciada (`NOTARY_POLICY_NOT_IN_FORCE`). «No en el pasado» admite el mismo día;
  - documentos (`NOTARY_DOCUMENTS_MISSING` y `NOTARY_DOCUMENT_REJECTED`, seguidos de los tipos).
- Las reglas viven en `NotaryRules` (dominio, sin framework) para probarlas directamente; el portal repite los formatos con zod para avisar antes de guardar. «Hoy» es la fecha de Costa Rica (`motoria.notary.zone`).

## D8. Eventos

- Por el outbox existente (`DomainEventPublisher`), módulo `notary`, agregado = id de la solicitud: `notary.application.submitted`, `notary.approved`, `notary.rejected`, `notary.changes.requested`, `notary.suspended`, `notary.reinstated` (`NotaryStatusPayload`: ids y estado) y `notary.credentials.lapsed` (`NotaryLapsedPayload`: ids y códigos de las certificaciones vencidas).
- Sin datos personales. Todavía no hay consumidores: las colas para avisar al notario o al administrador las agrega el módulo `notification` cuando se defina el aviso.
- Son nuevos y no duplican los `notary.*` de `define-plataforma-motoria` design D4 (`notary.transfer.requested`, `notary.deed.signed`, `notary.registry.inscribed`), que siguen siendo del traspaso.

## D9. Póliza de responsabilidad civil

- Datos: aseguradora (texto libre con sugerencias, `datalist` del portal, lista abierta de aseguradoras autorizadas por la SUGESE en `apps/portal-cliente/src/pages/notary/insurers.ts`; por verificar y actualizar contra el registro de la SUGESE), número de póliza, monto asegurado mayor que cero en CRC o USD, vigencia desde y hasta (hasta posterior a desde; vigente al enviar). El documento de la póliza es obligatorio y su verificación (`LIABILITY_POLICY`) guarda quién y cuándo, como las demás.
- Su vencimiento cuenta para `isAssignable`, para la alerta y para el job, igual que las otras vigencias.
- Garantía de fidelidad y fondo de garantía notarial: no se piden por separado en esta versión. Son requisitos de la DNN para mantener la habilitación, así que quedan cubiertos al verificar la habilitación vigente. La póliza de responsabilidad civil es un requisito propio de Motoria. Si el dueño o el asesor legal deciden pedir también la garantía, se agrega como certificación y documento nuevos con el mismo patrón (otra columna de vencimiento, otro `NotaryCredential`). Queda por confirmar (tasks 0.3).
- No se fija un monto mínimo de cobertura: queda como decisión del dueño (tasks 0.4); cuando exista irá en configuración.

## D10. Datos personales

- La cédula o DIMEX se guarda cifrada con AES-256-GCM (`common/security/PersonalDataCipher`, misma llave y formato que el módulo `user`, para no depender de `user.service`), con su HMAC con llave (`IdNumberHasher`) y los 4 últimos dígitos.
- El solicitante nunca la recibe de vuelta en claro (solo `idNumberLast4`). El administrador la ve descifrada en el detalle (método `@Audited`, para cotejarla con la consulta pública); si falta la llave, el detalle se muestra sin ella.
- Nada personal va a los logs: los mensajes de error no llevan datos y el job solo registra cuántos marcó.
- No hay ningún endpoint público. El listado público futuro solo mostraría nombre, notaría y provincia, y no forma parte de este cambio.
- Consentimientos: se guardan en la propia solicitud, con versión y fecha (`motoria.notary.data-consent-version` y `motoria.notary.terms-version`). No se usa el libro `usr.consent`, para no tocar el enum `ConsentType` del módulo `user`. Si cambia la versión vigente, hay que aceptar de nuevo antes de enviar. Los textos definitivos de la Ley 8968 y de los términos son puerta del dueño (tasks 0.2). La revocación se describe en D13.

## D11. Rol NOTARY

- El backend no tiene cliente de administración de Keycloak: los roles llegan en el token. Por eso, al aprobar, el sistema no asigna el rol `NOTARY` por sí mismo.
- `notary.approved` lleva el `userId` para que un consumidor futuro lo asigne en Keycloak. Mientras tanto, el dueño asigna el rol a mano en el realm (tasks 0.5).
- Nada de este cambio depende del rol: la asignabilidad sale de la solicitud (`isAssignable`) y el portal del notario usa la cuenta autenticada.

## D12. Frontend

- Portal: página `/notary` (`RequireAuth`, entrada «Notarios aliados» en el menú de usuarios autenticados). Asistente de 7 pasos con el `Stepper` común:
  - en cada paso se guarda el borrador (`PUT`);
  - los documentos y el envío se habilitan después del primer guardado;
  - el estado de la solicitud y el comentario de Motoria se muestran arriba, y las vigencias si está aprobada;
  - en `PENDING` todo queda de solo lectura;
  - los errores `NOTARY_*` se traducen con sus detalles (`NotaryErrorAlert`);
  - responsive con las grillas comunes (`m-form-grid`, `m-grid`) y un CSS propio (`pages/notary/notary.css`) para el horario, las casillas y la barra de progreso. `styles.css` no se toca.
- Backoffice: cola «Notarios» (`/notaries`, solo ADMIN) con filtros por estado y por vencimiento, filas en alerta resaltadas, y detalle (`/notaries/:id`). El detalle trae las consultas públicas, la verificación por certificación, la revisión por documento con vista de páginas, las decisiones con motivo y el historial.
- Textos: bloque propio `notary.*` en `es.ts` y `en.ts`, con trato de usted en español y paridad exacta de claves. Incluye los códigos de error del módulo; los errores comunes siguen en `errors.*`. Los textos con números de días o páginas usan plural de i18next (`{{count}}`, variantes `_one` y `_other`).

## D13. Revocación de los consentimientos

Encaja con «Consentimientos granulares» de `identidad-cumplimiento`: cada consentimiento se puede retirar en cualquier momento y el retiro queda constancia.

- Dos consentimientos (`NotaryConsent`): `DATA_PROCESSING` (Ley 8968) y `TERMS` (términos para notarios aliados).
- Retirarlo se permite en cualquier estado, también en `PENDING` y `ACTIVE`, con `POST /notary/application/consents/{consent}/withdraw`. Al retirarlo:
  - se guarda la última revocación en columnas de V12, con `CHECK` de que, si hay fecha, hay versión y usuario: `data_consent_revoked_at`, `data_consent_revoked_version` y `data_consent_revoked_by`, y lo mismo para `terms_*`;
  - se borran la versión y la fecha de aceptación;
  - otorgarlo de nuevo registra la versión vigente y conserva la última revocación como historia.

  Se eligieron columnas y no filas de historial: alcanza para la constancia que pide el dueño (fecha, versión y usuario de la última revocación) sin otra tabla. Si un día se exige el historial completo de cada otorgamiento y retiro, se agrega una tabla de eventos de consentimiento.
- Sin los dos consentimientos el notario no es asignable (`isAssignable`) y no se puede aprobar ni reactivar (`NOTARY_CONSENT_WITHDRAWN`). La solicitud conserva su estado: un `ACTIVE` sigue `ACTIVE` pero sin recibir citas hasta otorgarlo de nuevo.
- Backoffice: `consentsInForce` en la cola y en el detalle. La fila queda resaltada con la etiqueta «Sin consentimiento vigente», el detalle muestra una alerta y en «Consentimientos» se ven la versión revocada, la fecha y el usuario.
- Portal: los consentimientos se gestionan en la página del notario («Sus consentimientos»), no en `/consents`.
  - El formulario solo los otorga: una casilla sin marcar no retira nada.
  - Retirarlos pide confirmar con una advertencia, más fuerte si la solicitud está en revisión o aprobada: dejará de recibir citas y no podrá ser aprobado.
- En los estados editables, la API acepta también `dataConsent=false` o `termsAccepted=false` en el `PUT`, y registra la revocación igual. El portal no lo usa.
