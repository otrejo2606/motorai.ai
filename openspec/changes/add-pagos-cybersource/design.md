# Design: pagos en línea con CyberSource

## Contexto

El módulo `payment` (`add-cobros-motoria`) ya resuelve lo que no depende del proveedor: monto fijado al abrir el cobro,
pago exacto (monto y moneda), cada evento una vez (`payment.provider_event` único por proveedor y id), devolución del
dinero que no compra un servicio y reintento de reembolsos. Este change agrega CyberSource como proveedor real sin
cambiar esas reglas.

La documentación se leyó en `developer.cybersource.com` (único host de CyberSource permitido en este entorno; los hosts
de prueba `apitest` y `testsecureacceptance` no se llamaron). Fuentes al final; lo que la documentación no deja claro está
en «Pendiente de verificar» y en `tasks.md` sección 0.

## Decisiones

### D1. Secure Acceptance Hosted Checkout (y no Unified Checkout, por ahora)

CyberSource ofrece dos páginas de pago que dejan la tarjeta fuera del comercio:

- **Secure Acceptance Hosted Checkout** (SA): página completa alojada por CyberSource; el comercio firma con HMAC-SHA256
  los campos del pedido y el navegador los envía por POST; la respuesta vuelve firmada al navegador y al *merchant POST
  URL*. La guía sigue mantenida (revisión 26.10.01, octubre 2026) y dice que la tarjeta «bypasses your network».
- **Unified Checkout** (UC): CyberSource publica una guía de migración SA→UC y lo presenta como la solución más nueva
  (más medios de pago: Click to Pay, Apple Pay, Google Pay). Requiere una sesión creada por REST, el SDK JavaScript de
  CyberSource dentro de la página de Motoria y procesar el pago con un token transitorio.

Se elige **SA Hosted Checkout** porque: (a) la página entera es de CyberSource y Motoria no carga JavaScript de pago
(alcance PCI más chico, cuestionario SAQ A); (b) solo necesita HMAC del JDK, sin dependencias nuevas, y se prueba entero
sin red; (c) es el flujo que el dueño pidió. UC queda como evolución: el puerto ya separa «crear checkout», «formulario»
y «verificar respuesta», y el cliente REST (JWT) que UC exige ya está hecho. **Pendiente con CyberSource/el adquirente:
confirmar que SA se habilita a comercios nuevos**; si solo ofrecen UC, se agrega como otro adaptador.

### D2. Flujo del pago

1. El módulo que cobra abre el cobro por `ChargePort` (sin cambios). `CybersourcePaymentGateway.createCheckout` elige el
   perfil por moneda (D7) y valida el monto; la URL del checkout es la página del cobro en el portal
   (`/payments/{id}`), así quien redirige a `checkoutUrl` no cambia.
2. El portal ve `checkoutForm: true` en el cobro y muestra «Pagar con tarjeta». Al pulsarlo pide
   `POST /payments/charges/{id}/checkout-form` (solo el pagador, cobro `PENDING` y vigente). Es POST porque cada llamada
   crea un intento nuevo.
3. El backend arma y firma los campos de **ese intento**: `access_key`, `profile_id`, `transaction_uuid` (UUID nuevo,
   32 caracteres, máx. 50), `signed_date_time` (UTC `yyyy-MM-dd'T'HH:mm:ss'Z'`), `locale`, `transaction_type=sale`,
   `reference_number` = id del cobro (máx. 50), `amount`, `currency`, y si están configuradas
   `override_custom_receipt_page`, `override_custom_cancel_page` y `override_backoffice_post_url`; `signed_field_names`
   los nombra a todos (incluido él mismo) y `signature` es Base64(HMAC-SHA256(secret key, "nombre=valor" unidos por
   comas en ese orden)). No se envía ningún campo de tarjeta ni datos personales (`bill_to_*` los pide la página de
   CyberSource según el perfil).
4. El componente `AutoSubmitForm` crea un `<form method="post">` con campos ocultos y lo envía (no es un `fetch`). Solo
   envía a `https:`.
5. CyberSource devuelve el resultado: al navegador (POST a `/api/payments/returns/cybersource`) y al servidor (POST a
   `/api/payments/webhooks/cybersource`). Ver D4.

`transaction_type=sale` (autorización y captura juntas): el servicio se presta al confirmarse el pago y no hay envío
físico que justifique autorizar y capturar después.

### D3. Verificación de respuestas

- Se verifica la firma **antes de leer nada**: perfil por `req_profile_id`, secreto por `req_access_key` (clave actual o
  la anterior en rotación, D9), comparación en tiempo constante.
- Solo se leen campos incluidos en `signed_field_names` (la guía: «Ignore any response fields in the POST that are not in
  the signed fields»). `req_profile_id` y `req_access_key` deben estar firmados.
- Un campo repetido invalida el cuerpo (evita firmar un valor y leer otro). Decisión desconocida: se rechaza.
- Firma inválida o alterada: `401`, nada se procesa. Notificación repetida: mismo id de evento, se procesa una vez.

### D4. Mapeo de decisiones y fuente de verdad

| `decision` | Evento | Efecto | Página |
|---|---|---|---|
| `ACCEPT` (100, 110) | `PAID`, id `txn:<transaction_id>` | Pagado si monto y moneda coinciden; si no, reembolso (regla existente) | Pago aprobado |
| `DECLINE` | `NOTICE` | Se registra; el cobro sigue pendiente (puede reintentar) | Pago rechazado |
| `REVIEW` | `NOTICE` | Nunca es pago; si luego se acepta en el Business Center lo encuentra la conciliación | Pago en revisión |
| `ERROR` | `NOTICE` | Se registra | Error |
| `CANCEL` | `NOTICE` | Se registra; el cobro vence a su plazo | Pago cancelado |

- El monto del evento es `auth_amount` (lo aprobado; 110 = aprobación parcial) o `req_amount`: una aprobación parcial
  nunca paga el cobro y se devuelve.
- **La respuesta al navegador no cambia el cobro**, aunque venga firmada: solo redirige a
  `/payments/{id}?resultado=approved|declined|review|cancelled|error`. El cobro cambia con el *merchant POST* verificado
  o con la conciliación (D6). La guía recomienda el *merchant POST* como respaldo «que no depende del navegador»; aquí
  es la fuente principal y la conciliación el respaldo. El portal consulta el cobro cada 3 s mientras está pendiente.
- `DECLINE` no cierra el cobro porque la página alojada permite reintentar (límite configurable hasta 5) y porque cerrar y
  luego recibir un `ACCEPT` obligaría a reembolsar un pago bueno.
- El evento `NOTICE` es genérico del puerto: `ChargeService` lo registra (`IGNORED`) sin tocar el cobro.

### D5. Montos y monedas

CRC y USD (restricción existente de `payment.charge`). SA pide `amount` como «Amount String (15)» y los ejemplos usan
dos decimales; REST pide `totalAmount` igual. ISO 4217 da dos decimales a CRC y USD. Motoria guarda el monto como
`numeric(12,2)` (entero de céntimos en la práctica) y lo envía con `setScale(2, UNNECESSARY)`: un monto con más
decimales se rechaza, nunca se redondea. **Pendiente con el adquirente:** si su procesador exige CRC sin decimales.

### D6. Conciliación, anulación y reembolso (REST, solo JDK)

- **Conciliación**: `ChargeMaintenanceJob` (cada 5 min) pregunta por los cobros pendientes de proveedores
  `reconcilable()` abiertos hace más de `motoria.payment.reconcile-after` (10 min), primero los que vencen antes, como
  máximo 15 por corrida (guía de búsquedas: ≤ 15 identificadores, ventana ≤ 7 días, sin reintentos en bucle).
  `POST /tss/v2/searches` con `clientReferenceInformation.code:<id del cobro> AND submitTimeUtc:[NOW/DAY-7DAYS TO
  NOW/DAY+1DAY}`. Un resumen con `ics_bill` exitoso y sin `ics_void` es un pago: se procesa con el **mismo id de evento**
  que su notificación (`txn:<id>`), así se aplica una sola vez venga primero lo que venga. La llamada remota no
  ocurre dentro de una transacción de base de datos (`ChargeReconciliation`).
- **Devolución** (`refund`), corregida tras la auditoría (hallazgo 1). Cada devolución de un cobro viaja con su propio
  `clientReferenceInformation.code`: `<id del cobro>-r<n>` (n = 1 para la primera devolución, 2 para la segunda...; un
  reintento conserva su número). Antes de enviar busca lo ya hecho (una llamada anterior pudo vencer por tiempo y haber
  funcionado): un `ics_credit` o `ics_void` exitoso con el código de ESTA devolución, o un `ics_void` de la venta, →
  aceptado sin volver a enviar; un crédito de OTRA devolución del mismo cobro ya no cuenta (antes cualquier crédito
  previo daba por hecha la devolución parcial siguiente). Para la primera devolución también vale un `ics_credit` con el
  código antiguo (el id del cobro), por las devoluciones enviadas antes de este cambio. Si la búsqueda falla no se
  envía nada (el job reintenta). `POST /pts/v2/payments/{id}/voids` anula la venta completa, así que solo se intenta
  cuando la devolución es por todo lo pagado y no hubo devoluciones antes (venta no liquidada, sin costo para el
  tarjetahabiente; éxito `status=VOIDED`); en cualquier otro caso, o si la anulación no procede,
  `POST /pts/v2/payments/{id}/refunds` con el monto y la moneda (`status=PENDING` = aceptado). El reembolso vinculado
  vale dentro de 180 días. La llamada ocurre fuera de la transacción de base de datos, después de confirmarse la
  decisión (`RefundDispatcher`), con reintentos de espera creciente y tope (`motoria.payment.refund.*`).
- El id de transacción llega en el `PAID` y reemplaza la referencia de checkout del cobro (`Charge.recordProviderRef`,
  solo si el cobro estaba `PENDING`, `EXPIRED` o `FAILED`), así el reembolso sabe qué pago devolver.

### D7. Agnóstico al adquirente: perfiles por id lógico

- Ranuras `MOTORIA_CYBERSOURCE_P1_*` a `_P4_*` (compose pasa P1 y P2). Cada una: `ID` lógico libre (`a-z0-9-`),
  `CURRENCIES`, `MERCHANT_ID`, `PROFILE_ID`, `ACCESS_KEY`, `SECRET_KEY`, `PREVIOUS_ACCESS_KEY`, `PREVIOUS_SECRET_KEY`,
  `REST_KEY_ID`, `REST_SECRET_KEY`, `NEW_CHARGES`.
- Cobro nuevo: primera ranura con `NEW_CHARGES=true` que acepte la moneda. La referencia del cobro guarda el id lógico,
  así un cobro viejo se concilia y reembolsa con las credenciales de su perfil aunque ya haya otro banco.
- Cambio de banco sin tocar código: perfil nuevo en otra ranura y el anterior con `NEW_CHARGES=false` hasta pasar 180
  días. Todo lo propio del adquirente (monedas habilitadas, 3-D Secure, descriptor, reintentos, campos de facturación)
  vive en la cuenta y el perfil de CyberSource, no en Motoria.
- Agregar otra pasarela distinta de CyberSource = otro `PaymentGateway`; los módulos que cobran no cambian.

### D8. Autenticación REST: JWT por defecto, HTTP Signature disponible

La guía «Getting Started with REST» marca HTTP Signature como «Deprecating March 2027» y recomienda JWT a integraciones
nuevas; la referencia de la API lista para estos endpoints «JWT with Symmetric», «JWT with Asymmetric» y «HTTP
Signature (Deprecating)», con MLE opcional. Por eso `MOTORIA_CYBERSOURCE_REST_AUTH=jwt` (HS256 con el secreto
compartido en Base64, `kid`, y los claims `digest`, `digestAlgorithm`, `iat`, `exp` ≤ 2 min, `iss`, `jti` UUID v4,
`request-host`, `request-method`, `request-resource-path`, `v-c-jwt-version=2`, `v-c-merchant-id`) y `http-signature`
queda como alternativa (`v-c-merchant-id`, `v-c-date` RFC 1123, `digest: SHA-256=…`, `signature: keyid, algorithm
HmacSHA256, headers "host date request-target digest v-c-merchant-id"`). Las dos usan el mismo par de claves
compartidas. **No se implementa MLE** (cifrado de mensajes); hoy es opcional para estas rutas.

### D9. Configuración y secretos

Solo por entorno o gestor de secretos; ningún secreto tiene valor por defecto y `.env.example` solo lista nombres. Al
arrancar con `cybersource`, `checkConfiguration` valida entorno (`test|production`), URLs `https`, perfiles completos e
ids únicos, sin imprimir secretos (`CybersourceProfile.toString` los oculta); el backend no arranca si falta algo. Las
URL de CyberSource salen del entorno documentado (`testsecureacceptance`/`secureacceptance` y `apitest`/`api`) y pueden
sobrescribirse. Las URL de Motoria se derivan de `MOTORIA_PORTAL_BASE_URL` + `/api/...` (Caddy quita `/api`).

### D10. 3-D Secure (autenticación del pagador)

SA soporta 3-D Secure 1.0 y 2.x (Visa Secure, Mastercard Identity Check, American Express SafeKey, J/Secure, Diners
ProtectBuy, UnionPay) **dentro de la página alojada**: si el perfil lo tiene activo, la página desafía al tarjetahabiente
antes de autorizar; Motoria no hace nada extra. Requisitos: soporte de CyberSource habilita *Payer Authentication* en el
merchant ID y el comercio elige la versión en «Payment Settings» del perfil. La respuesta trae
`payer_authentication_eci`, `payer_authentication_specification_version` y otros; la guía recomienda guardar esa
evidencia 12 meses para contracargos: se consulta en el Business Center (Motoria no la copia). El idioma del desafío lo
decide el emisor.

### Buenas prácticas aplicadas

- **Idempotencia**: id de evento estable (`txn:<transaction_id>`) para notificación y conciliación; tabla de eventos
  única; reembolso que busca antes de enviar; `transaction_uuid` nuevo por intento (CyberSource lo usa contra duplicados).
- **Verificación de firma** antes de leer, en tiempo constante, solo campos firmados, campos repetidos rechazados.
- **Conciliación** periódica acotada y fuera de transacciones; antes de vencer un cobro se pregunta al proveedor.
- **Reembolsos**: void si no liquidó, refund si liquidó; montos exactos del cobro; reintentos del job sin duplicar.
- **Montos** en decimal exacto con dos decimales, nunca redondeados ni tomados del cliente.
- **Auditoría sin datos de tarjeta**: se registran evento, decisión y código de razón; nunca el cuerpo, la tarjeta
  enmascarada, firmas ni claves; los errores REST no incluyen el cuerpo de la respuesta.
- **Rotación de claves** de Secure Acceptance con clave anterior aceptada en la ventana; claves REST rotables cambiando
  `REST_KEY_ID`/`REST_SECRET_KEY` (una por perfil).
- **Separación de entornos**: `test` avisa en el log; el `sandbox` sigue prohibido en producción.

## Pendiente de verificar (con CyberSource o el banco adquirente)

1. Cadena firmada de SA (`nombre=valor` unidos por comas): la guía remite a los scripts de ejemplo
   (`apps.cybersource.com`, bloqueado aquí). Probar en el entorno de pruebas con el perfil real.
2. La guía nombra `signed_fields` en un párrafo y `signed_field_names` en la tabla de respuesta; se usa este último.
3. HTTP Signature: la guía mezcla `v-c-date`/`date` y `request-target` con o sin paréntesis; y fecha la obligación de
   JWT en septiembre de 2026 en una página y marzo de 2027 en otra. JWT: la tabla da `iat`/`exp` como texto y el ejemplo
   como número (se envía número).
4. Forma de la respuesta de Transaction Search (`_embedded.transactionSummaries[]`, `applicationInformation.
   applications[].rFlag`/`reasonCode`) y que `reference_number` de SA llegue como `clientReferenceInformation.code` y
   `transaction_id` sea el `id` de la búsqueda: la referencia de la API no se pudo leer sin el navegador.
5. Estados de reembolso aceptados además de `PENDING` y de anulación `VOIDED`.
6. CRC con dos decimales en el procesador del adquirente; locale (`es-mx` por defecto, configurable).
7. Si el contrato permite anular el mismo día o solo reembolsar; si la aprobación parcial (110) puede desactivarse.
8. Si los campos `override_*` están habilitados para el perfil y la firma de `override_custom_cancel_page`.
9. Si el *merchant POST* se envía por cada intento rechazado dentro del límite de reintentos.
10. MLE: si será obligatorio para estas rutas.
11. (Auditoría, hallazgo 1) Que el `clientReferenceInformation.code` enviado en `/refunds` y `/voids`
    (`<id del cobro>-r<n>`) sea el que devuelve Transaction Search para esa transacción de crédito o anulación, y que
    la búsqueda `clientReferenceInformation.code:<valor>` sea exacta (el código compara igualdad sobre lo devuelto, por
    si la búsqueda es por prefijo o por palabras). Largo máximo del código (se envían hasta ~42 caracteres).
12. Si una anulación aparece en la búsqueda como aplicación `ics_void` de la venta original o como transacción aparte
    (el código acepta ambas formas).
13. Que un *follow-on refund* parcial se acepte sobre una venta aún no liquidada (mismo día), ya que en ese caso no
    se anula; y que CyberSource rechace créditos que superen lo capturado.
14. La ventana de 7 días de la búsqueda frente a un reintento manual tardío: pasado ese plazo la búsqueda ya no ve una
    devolución anterior con el mismo código (los reintentos automáticos terminan antes, ~1,5 días).

## Fuentes (developer.cybersource.com, leídas el 2026-12-22)

Secure Acceptance Hosted Checkout (`/docs/cybs/en-us/sa/developer/all/sa-hosted/secure-acceptance/`):
`sa-about-guide.html` (revisiones 26.10.01), `home-merch.html` (flujo, PCI, merchant POST, go-live),
`sa-payment-txns.html` (endpoints, campos firmados obligatorios, ejemplos), `sa-wm-api-fields.html` (campos de pedido y
respuesta: `amount`, `currency`, `locale`, `reference_number`, `signed_date_time`, `transaction_uuid`, `override_*`,
`decision`, `auth_amount`, `transaction_id`, `payer_authentication_*`, `signed_field_names`),
`sa-notification-types.html` (ACCEPT/REVIEW/DECLINE/ERROR/CANCEL), `sa-reason-codes.html` (100, 110, 104, 200, 201, 230,
475, 476, 481, 520), `sa-payment-configuration.html` (Payer Authentication, Security Keys HMAC-SHA256, Merchant POST
URL TLS 1.2, Customer Response Page, retry limit), `sa-checkout-lang-localization.html` (locales),
`sa-test-view-txns.html` (Business Center de pruebas, perfiles por entorno), `sa-samples-scripting-languages.html`,
`sa-visa-secure-response-codes.html`.

Migración SA→UC (`/docs/cybs/en-us/sa-uc/migration/all/na/sa-uc/`): `sa-uc-introduction.html`, `sa-uc-overview.html`,
`sa-uc-overview/sa-uc-api-diffs.html`, `sa-uc-pymnt-pg-options.html`, `sa-uc-faq.html`.

REST (`/docs/cybs/en-us/platform/developer/all/rest/rest-getting-started/`): `restgs-http-message-intro.md`,
`restgs-http-message-intro/restgs-http-message-conf-intro.md`, `restgs-jwt-shared-secret-intro.md`,
`restgs-jwt-shared-secret-intro/restgs-jwt-con-shared-secret-intro.md`,
`restgs-jwt-shared-secret-intro/restgs-mle-shared-secret-intro.md`.

Pagos (`/docs/cybs/en-us/payments/developer/ctv/rest/payments/payments-processing-basic-intro/`):
`payments-processing-basic-refund-intro.md` (follow-on refund, 180 días, campos y ejemplo),
`payments-processing-sale-void-intro.md` (void de una venta, `VOIDED`).

Transaction Search (`/docs/cybs/en-us/txn-search/developer/all/rest/txn-search/`): `txn-search-intro/txn-search-request.md`,
`txn-search-intro/txn-search-example.md`, `txn-search-intro/txn-filtering.md`, `txn-best-practice.md`,
`txn-applications.md` (`ics_auth`, `ics_bill`, `ics_credit`, `ics_void`), `txn-details-intro/txn-details-request.md`.

Referencia de la API (`/api-reference-assets/`): tipos de autorización por ruta («HTTP Signature (Deprecating)», MLE
«optional») para `/tss/v2/searches`, `/pts/v2/payments/{id}/refunds` y `/pts/v2/payments/{id}/voids`.
