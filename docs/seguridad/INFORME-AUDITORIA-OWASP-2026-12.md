# Motoria: informe de auditoría de seguridad OWASP (diciembre 2026)

Rama `feat/catalogo-vehiculos`. Auditoría hecha sobre el código en `b232256`. Correcciones y re-verificación hasta el cierre descrito al final.

## 1. Alcance y método

**Referencias**
- OWASP Top 10 2021 (A01–A10).
- OWASP API Security Top 10 2023 (API1–API10).
- OWASP ASVS 4.0 nivel 2, como guía de profundidad.

**Qué se revisó**
- Backend Quarkus: 94 recursos JAX-RS y 606 endpoints. El inventario está en el anexo A.
- Frontend: portal y backoffice.
- Configuración: `application.properties`, nginx, Caddy, docker compose de demo y de producción, y los realms de Keycloak.
- Dependencias: 544 paquetes Maven y npm consultados en la base OSV (api.osv.dev).

**Cómo se trabajó**
1. **Auditoría inicial.** Cuatro revisores independientes, en paralelo y en modo solo lectura:
   - control de acceso e IDOR;
   - inyección, archivos y SSRF;
   - configuración, autenticación y dependencias;
   - lógica de negocio y pagos.

   Cada hallazgo se confirmó en el código y, cuando fue posible, contra la demo local con peticiones no destructivas. Entre esas pruebas: un PDF de 519 bytes que agotaba la memoria, la fuga del «precio a consultar» y la lectura de placas ajenas.
2. **Corrección.** Cinco equipos trabajaron en ramas aisladas: acceso, negocio, archivos, configuración y plataforma Quarkus. Cada corrección lleva su prueba automatizada.
3. **Re-verificación independiente.** Un revisor nuevo revisó hallazgo por hallazgo y buscó regresiones causadas por las propias correcciones. Lo que marcó como parcial o abierto se corrigió en una segunda ronda.
4. **Comprobación final.**
   - Suites completas del backend y del frontend.
   - Demo reconstruida desde cero: base de datos, Keycloak y almacenamiento nuevos.
   - Recorrido con 9 roles por 31 pantallas, sin errores de consola, sin violaciones de CSP y sin errores 500.

## 2. Resumen ejecutivo

| Severidad | Encontrados | Cerrados | Aceptados y documentados |
|---|---|---|---|
| Crítica | 1 | 1 | 0 |
| Alta | 7 | 7 | 0 |
| Media | 19 | 19 | 0 |
| Baja | 26 | 22 | 4 |
| Notas y solo demo | 3 | 3 | 0 |
| Regresiones de la ronda 1 | 2 | 2 | 0 |

Los hallazgos que dos revisores reportaron por separado se cuentan una sola vez.

No se encontró forma de marcar un cobro como pagado sin un pago real, ni inyección SQL o HQL, XXE, deserialización insegura, SSRF o inyección de comandos.

**Lo más grave que se cerró:**
- Keycloak 26.0, vulnerable a la toma de cuentas por el flujo de recuperación de contraseña.
- Un PDF diminuto que tumbaba el servidor.
- Lectura de placas y datos del Registro de vehículos ajenos.
- Fuga del precio oculto de gama alta.
- Ausencia de cabeceras de seguridad (clickjacking, CSP).
- Plataforma Quarkus 3.15 sin soporte, con vulnerabilidades conocidas.
- Pago de honorarios notariales con un monto desactualizado.

## 3. Hallazgos y correcciones

Estados: **Cerrado**, o **Aceptado** cuando el riesgo se aceptó y quedó documentado en `deploy/prod/README.md` §6.

### 3.1 Control de acceso (A01, API1, API3, API5)

| # | Sev. | Hallazgo | Corrección | Estado |
|---|---|---|---|---|
| AC-1 | Alta | `GET /vehicles/{id}`, la consulta al Registro y la carga de documentos estaban abiertos a cualquier usuario con sesión. Exponían la placa completa, consumían la cuota pagada del Registro y bloqueaban al vendedor legítimo. | Reclamo por usuario y placa (V107). Quien no tiene reclamo recibe 404. La vista mínima va sin datos del Registro. Los datos completos solo los ven: quien hizo la consulta, el dueño verificado con coincidencia, el vendedor con anuncio que ya pasó de borrador o el backoffice. Hay cuotas diarias por usuario y por vehículo, y `vehicleId` ya no aparece en las vistas públicas. | Cerrado |
| AC-2 | Alta | El «precio a consultar» de gama alta se filtraba por el precio justo, el comparador de precios, el simulador y el comparador de crédito, las alertas guardadas y los filtros `minPrice`/`maxPrice`, que servían de oráculo. | Un único punto decide si el precio es visible (`publicPrice`). Esos anuncios quedan fuera de los filtros y del orden por precio. El crédito exige que el comprador escriba el precio (`CREDIT_PRICE_REQUIRED`). | Cerrado |
| AC-3 | Media | Se lograba «titularidad verificada» con una cédula autodeclarada en el perfil. Además, había un oráculo de dueño (`ownerMatch`). | Solo se compara con identidad verificada (nivel 2 o más). `ownerMatch` solo se devuelve al vendedor verificado. | Cerrado |
| AC-4 | Media | Un notario suspendido o con credenciales vencidas seguía operando sus expedientes. | Se exige inscripción ACTIVE con credenciales vigentes en cada acceso (403 `NOTARY_NOT_IN_GOOD_STANDING`). Sus expedientes quedan marcados para reasignar. | Cerrado |
| AC-5 | Media | El teléfono del vendedor se podía obtener sin sesión desde el enlace de WhatsApp. | Requiere sesión. Tope de 30 vendedores por día y usuario, con un conjunto en Redis que no se evade repitiendo la petición. Si Redis no responde, falla cerrado (503). | Cerrado |
| AC-6 | Baja | «Solo compradores verificados» se aplicaba únicamente a WhatsApp. | También se aplica a preguntas, citas, crédito y traspaso. | Cerrado |
| AC-7 | Baja | El rol BACKOFFICE podía hacer reembolsos, cambiar comisiones y conciliar o registrar pagos de liquidaciones. | Solo ADMIN. Los botones se ocultan a los demás roles. | Cerrado |
| AC-8 | Baja | La comisión de las tiendas aparecía en vistas públicas, y las notas internas del taller en el informe público de inspección. | Ambos datos se retiraron de las vistas públicas. | Cerrado |
| AC-9 | Baja | Las denuncias de preguntas no se deduplicaban. Las preguntas de anuncios no publicados eran legibles. | Una denuncia por usuario y pregunta (V103). Responde 404 si el anuncio no está publicado. | Cerrado |
| AC-10 | Baja | Defensa en profundidad: endpoints sin anotación de seguridad quedaban abiertos; un GET del banco cambiaba el estado; un banco desactivado conservaba el acceso; la firma digital no validaba el acceso. | `deny-unannotated-endpoints=true`. Se añadió `POST /review`. Responde `BANK_INACTIVE` y se valida el acceso antes de firmar. | Cerrado |
| AC-11 | Baja | Todos los usuarios tienen el rol SELLER por defecto. | 60 autorizaciones dependen de ese rol y no existe un mecanismo para asignarlo al publicar. | Aceptado (§6.3) |

### 3.2 Inyección, archivos e integridad (A03, A08, A10)

| # | Sev. | Hallazgo | Corrección | Estado |
|---|---|---|---|---|
| IN-1 | Alta | Un PDF de 519 bytes con una página gigante provocaba `OutOfMemoryError` en TIVE, OBD, Registro y notarios. | `SafePdf`: caché en archivo temporal, máximo de páginas, 25 MP por página con reducción de escala, semáforo y tope de texto. Probado con el mismo PDF. | Cerrado |
| IN-2 | Media | La URL prefirmada servía después de confirmar la subida, lo que permitía cambiar un original ya validado. | Al confirmar se copian los bytes validados a `confirmed/` y se borra la clave de subida. La URL dura 5 minutos. | Cerrado |
| IN-3 | Media | Bomba de descompresión en fotos: hasta unos 700 MB por petición. | `SafeImages`: se lee la cabecera antes de decodificar, se decodifica con submuestreo hasta 24 MP y un semáforo limita la concurrencia. | Cerrado |
| IN-4 | Baja | Escapes CSS que pasaban el saneador de SVG. | Se rechazan `\`, at-rules, `image-set()`, `src()` y expresiones. | Cerrado |
| IN-5 | Baja | Neutralización incompleta de fórmulas en los CSV exportados. | `CsvCells` en el backend y `csvCell` en el frontend. | Cerrado |
| IN-6 | Baja | ReDoS en la importación de texto: unos 58 s con 60 000 dígitos. | Cuantificadores acotados. | Cerrado |
| IN-7 | Baja | Las fotos de ofertas aceptaban cualquier URL. | Solo se aceptan subidas propias de la tienda. | Cerrado |
| IN-8 | Baja | `LIKE` sin escapar en la búsqueda de códigos DTC. | Se escapan `%`, `_` y `\`. | Cerrado |
| IN-9 | Nota | La aprobación automática por IA de documentos del Registro se podía activar en producción. | Se ignora en producción: los documentos siempre van al analista. | Cerrado |

### 3.3 Configuración, autenticación y componentes (A02, A05, A06, A07, A09, API4, API8, API9)

| # | Sev. | Hallazgo | Corrección | Estado |
|---|---|---|---|---|
| CF-1 | **Crítica** | Keycloak 26.0, con CVE-2026-18963 (toma de cuentas por el flujo de reseteo de contraseña), además de otros avisos. | Keycloak 26.7.2 en producción, redirect URIs exactas y rotación de refresh tokens. | Cerrado |
| CF-2 | Alta | Quarkus 3.15.1 sin soporte. Vulnerabilidades en vertx-http (bypass de autenticación), rest, netty, jackson, pgjdbc, amqp-client, micrometer y guava. | Quarkus 3.27.6.1 LTS y versiones forzadas en el pom. `DependencySecurityVersionsTest` comprueba los mínimos. | Cerrado |
| CF-3 | Alta | Sin CSP ni X-Frame-Options, porque los `add_header` de nginx no se heredaban a las `location`. | CSP por aplicación generada al arrancar, sin `unsafe-inline` ni `unsafe-eval`. Además X-Frame-Options DENY, nosniff, Referrer-Policy, Permissions-Policy y COOP en cada location. | Cerrado |
| CF-4 | Alta | Sin verificación en dos pasos para los roles privilegiados. | Flujo con OTP condicional por rol `MFA_REQUIRED` para ADMIN, BACKOFFICE, BANK, NOTARY, STORE y PARTNER. | Cerrado |
| CF-5 | Media | El backend no verificaba la audiencia del token. | Mapper `motoria-backend` y `quarkus.oidc.token.audience`. | Cerrado |
| CF-6 | Media | `/q/metrics` y `/q/openapi` estaban expuestos, con evasión por normalización de rutas. | Interfaz de administración en el puerto 9000, que no se publica. OpenAPI y Swagger apagados en producción. Caddy 2.11.9, fijado por digest. | Cerrado |
| CF-7 | Media | Backoffice, consola de Keycloak y API del backoffice abiertos a internet. | Lista de IP obligatoria, `/realms/master` restringido y `/api/backoffice/*` y `/api/admin/*` limitados por IP, con `client_ip` detrás de un balanceador. | Cerrado |
| CF-8 | Media | Consumo sin límites: IA, Credid, preguntas, crédito, cuerpos de 20 MB y un `incr`/`expire` no atómico. | Contador atómico y cuotas diarias por usuario en 9 operaciones costosas (tabla en §6.6). Cuerpo de 2 MB por defecto, con excepciones. Los webhooks de más de 64 KB se rechazan por Content-Length. | Cerrado |
| CF-9 | Media | La auditoría solo quedaba en stdout y se perdía. | Tabla `audit.audit_log` de solo agregar (V106), escrita al terminar la transacción con el resultado real. Vista para ADMIN. `adminEventsDetailsEnabled`. | Cerrado |
| CF-10 | Media | Documentos privados en S3 sin cifrado del lado del servidor. | SSE AES256 en subidas directas y prefirmadas, activado en producción. | Cerrado |
| CF-11 | Baja | El adaptador falso de firma digital se podía activar en producción. | No arranca sin el perfil demo. | Cerrado |
| CF-12 | Baja | Clave de OTP aleatoria por proceso y reinicio de intentos al reenviar. | La clave es obligatoria en producción. Ya no se reinician los intentos y hay un tope diario. | Cerrado |
| CF-13 | Baja | react-router, zod e i18next vulnerables; `safeReturnTo` aceptaba `\`. | Versiones corregidas y validación endurecida. Los tokens se revocan al cerrar sesión. | Cerrado |
| CF-14 | Baja | Imágenes flotantes, contenedores como root y respaldos CBC sin MAC con frase vacía. | Versiones exactas, nginx sin privilegios, respaldos sin root, AES-256 con HMAC-SHA256 verificado al restaurar y frase obligatoria. | Cerrado |
| CF-15 | Baja | CORS con credenciales, `smallrye-jwt` sin uso y rol STORE ausente en el realm de producción. | Corregido. | Cerrado |
| CF-16 | Baja | MediaPipe cargado desde CDN, con hosts enteros permitidos en la CSP. | Se sirve desde el propio origen, o se restringe a rutas exactas (§6.5). | Cerrado |
| CF-17 | Baja | OpenTelemetry API 1.44, con un aviso moderado en el análisis de `tracestate`. | Ninguna versión de Quarkus publicada trae la versión corregida. Mitigado: solo se propaga tracecontext y el proxy quita esas cabeceras. | Aceptado (`backend/SECURITY-DEPENDENCIES.md`) |
| CF-18 | Baja | Captcha en el registro y límite por IP en el borde. | Requieren claves del proveedor y el balanceador. Procedimiento documentado. | Aceptado (§6.3, §6.6) |
| CF-19 | Baja | Fijar las imágenes por digest. Pasar RabbitMQ a 4.x. | Procedimiento documentado. Exige descargar las imágenes en el servidor de despliegue. | Aceptado (§6.10) |
| CF-20 | Demo | Correo real de una persona como ADMIN en el realm de la demo. | Se retiró del repositorio. Script local `crear-admin` para crear un administrador propio. | Cerrado |
| CF-21 | Demo | `X-Forwarded-For` falsificable en el nginx de la demo, que permitía evadir el límite de peticiones. | `real_ip` solo desde proxies de confianza. | Cerrado |

### 3.4 Lógica de negocio y pagos (A04, API6)

| # | Sev. | Hallazgo | Corrección | Estado |
|---|---|---|---|---|
| NG-1 | Alta | Los gastos notariales se podían pagar con un monto desactualizado, menor que el vigente. | `onPaid` exige un cobro PENDING con el monto vigente; si no, reembolsa. Cerrar una cuota cierra su cobro. Los términos no cambian con un cobro abierto. | Cerrado |
| NG-2 | Media | La ruta antigua de estados permitía firmar sin borrador aceptado y sin pago. | El notario solo puede mover NOTARY_ASSIGNED a DOCUMENTS_PENDING. | Cerrado |
| NG-3 | Media | Un comprador podía bloquear anuncios de colección abriendo reservas sin pagar. | Solo la reserva pagada bloquea el anuncio. Una pendiente por comprador, con 6 h de espera si vence. | Cerrado |
| NG-4 | Media | «Pagar en tienda»: retención de existencias sin límite y cancelación para evadir la comisión. | Máximo 3 pedidos abiertos y 1 por tienda, con 12 h de reserva y bloqueo por comprador. Si la tienda cancela un pedido ya confirmado, paga la comisión. Una liquidación negativa queda como saldo a cobrar a la tienda. | Cerrado |
| NG-5 | Media | Carreras en OTP, aceptación, cancelación y pago. | `@Version` y bloqueos pesimistas por expediente. | Cerrado |
| NG-6 | Media | Honorarios sin tope y términos que se podían cambiar después de la aceptación. | Rango de 100–125 % del arancel; fuera de él lo revisa el backoffice. Cualquier cambio anula las aceptaciones. | Cerrado |
| NG-7 | Media | Al cancelar se reembolsaba todo, aunque el notario ya hubiera trabajado. | Los honorarios quedan retenidos (HELD) hasta que un ADMIN decide, con motivo. | Cerrado |
| NG-8 | Media | La aprobación de «colección» sobrevivía a cambios en la declaración. | Cualquier cambio devuelve el anuncio a revisión. | Cerrado |
| NG-9 | Media | El vendedor podía presentar como «leídos por IA» datos de la TIVE inventados. | Solo cuentan con el sello de la vista previa del servidor; si no, la fuente es MANUAL y se resalta al analista. | Cerrado |
| NG-10 | Baja | La moderación de preguntas se evadía con dígitos de ancho completo o caracteres invisibles. | Normalización NFKC y eliminación de `\p{Cf}`. | Cerrado |
| NG-11 | Baja | El monto desembolsado de un crédito se registraba sin límite. | Debe estar entre el 50 y el 110 % del monto solicitado. | Cerrado |
| NG-12 | Baja | Registro manual de pagos sin referencia. | Referencia obligatoria. | Cerrado |
| NG-13 | Baja | Aceptación del borrador no ligada a la versión mostrada. | Se valida la versión y la huella SHA-256 (`CASE_DRAFT_OUTDATED`). | Cerrado |
| NG-14 | Baja | CyberSource aceptaba una respuesta sin `auth_amount` firmado. | Se rechaza. | Cerrado |
| NG-15 | Baja | Reenviar la misma versión del borrador bloqueaba el expediente. | Ahora es idempotente. | Cerrado |

### 3.5 Regresiones detectadas en la re-verificación y cerradas

- **R1.** La regla «solo quien registró la placa publica» permitía secuestrar una placa ajena. Se reemplazó por reclamos por usuario (AC-1). Ahora el siguiente dueño de un carro vendido sí puede publicar, y un borrador ya no abre los datos registrales de otro.
- **R2.** La auditoría se escribía antes del commit y podía registrar como «OK» una acción revertida. Ahora se escribe en `afterCompletion`, con el resultado real.

## 4. Pruebas

**Resultados de la comprobación final**
- Backend: 1872 pruebas, 0 fallos, 0 errores, 6 omitidas. Al inicio de la auditoría eran 1677.
- Frontend: typecheck limpio y vitest con 351 pruebas en verde.
- Demo reconstruida desde cero: recorrido con 9 roles por 31 pantallas, sin errores de consola, sin violaciones de CSP y sin errores 500.

**Comprobado en vivo en la demo**
- Cabeceras de seguridad presentes.
- `/api/q/*` responde 404.
- El «precio a consultar» no se filtra por el detalle, el precio justo, los filtros ni el comparador de crédito.

## 5. Antes de desplegar a producción

1. Definir en el `.env` real: `MOTORIA_NOTARY_OTP_HASH_KEY`, `motoria.inspection.tive.preview-key`, `BACKUP_ENCRYPTION_PASSPHRASE`, `BACKOFFICE_ALLOWED_CIDRS`, `KEYCLOAK_ADMIN_ALLOWED_CIDRS` y `TRUSTED_PROXIES`, si hay balanceador. Usar `generate-secrets.sh` y `check-env.sh`.
2. En un realm de producción ya importado, añadir a mano el mapper de audiencia `motoria-backend` y el flujo de OTP por rol (README §6.3). Si falta el mapper, todos los inicios de sesión fallarán con 401.
3. Configurar el límite por IP y, si se desea, el captcha en el balanceador o en Keycloak (§6.6).
4. Fijar las imágenes por digest en el servidor de despliegue (§6.10).
5. Probar en el sandbox de la pasarela un segundo reembolso parcial del mismo cobro (honorarios retenidos).
6. Retención del registro de auditoría: guarda direcciones IP, que son datos personales. Definir el plazo (§6.7).

## 6. Segunda auditoría (d88d592)

Revisión independiente, de solo lectura, sobre el commit `d88d592` (después de las portadas por categoría y los
servicios para el carro). **Sin hallazgos críticos ni altos**: 2 medios confirmados, 7 bajos y 2 probables. Lo
corregido en la primera auditoría sigue corregido (CSP, cabeceras, `/q/*` 404, CORS, `alg=none`, roles, acceso cruzado
entre usuarios y entre aliados).

### 6.1 Hallazgos y estado

| # | Sev. | Hallazgo | Corrección | Estado |
|---|---|---|---|---|
| S1 | Media | La lista de IP del backoffice (Caddy, `BACKOFFICE_ALLOWED_CIDRS`) se evadía con parámetros de matriz: `/api/backoffice;x/...` llegaba al mismo endpoint (el backend descarta `;x`) y la regla del proxy no coincidía. Solo caía la capa de IP; rol y OTP seguían exigiéndose. Lo mismo valía para `/api/q;x/...` y para la restricción por IP de la consola de Keycloak (`/admin;x`, `/realms/master;x`: el Keycloak de la demo responde 200 a `/realms/master;x/.well-known/openid-configuration`). | Tres capas: Caddy responde 400 a cualquier ruta con `;` o `%3B` antes de las demás reglas, en los tres dominios; el nginx de las SPA, 400; el backend, 400 antes de enrutar y autenticar (`MatrixParameterFilter`). La cadena de consulta no se toca. | Cerrado |
| S2 | Media | Las fotos de una solicitud de cotización (`SERVICE_PHOTO`) llegaban a los talleres tal como las subió el cliente, con EXIF: GPS de su casa, dispositivo y fecha. | Al confirmar se guarda solo la copia JPEG recodificada, sin metadatos; el original no se conserva. Las ya subidas se limpian con `POST /backoffice/media/service-photos/sanitize` (ADMIN, idempotente, por lotes). | Cerrado en código. **Pendiente operativo:** ejecutar la limpieza una vez en cada entorno (README de despliegue §6.12). |
| S3 | Baja | El valor fiscal del vehículo es visible para las dos partes en el expediente notarial. | Decisión de producto, no técnica. | **Pendiente** (decisión del dueño) |
| S4 | Baja | La ficha pública de un anuncio traía el id interno del vehículo (`vehicle.id`), aunque `vehicleId` ya se ocultaba. | `vehicle.id` solo para el dueño y el backoffice. El portal no lo usa en la vista pública. | Cerrado |
| S5 | Baja | El tamaño de vehículo que elige el cliente puede bajar el precio de un servicio. | Se corrige en otra rama (servicios para el carro). | **Pendiente** (otra rama) |
| S6 | Baja | Cancelar parte de un paquete conserva el descuento del resto. | Ídem. | **Pendiente** (otra rama) |
| S7 | Baja | El aliado puede marcar «terminado» antes de la hora de la cita. | Ídem. | **Pendiente** (otra rama) |
| S8 | Baja | `/api/internal/*` (API del worker de video, con su propio token) era alcanzable desde internet. | Caddy y nginx responden 404; el worker habla con el backend por la red interna. | Cerrado |
| S9 | Baja | Dependencias de construcción y pruebas del frontend con avisos (vite, esbuild, vitest, tinypool, parse5; no llegan al navegador). La demo usa Keycloak 26.0 y producción 26.7.2. | — | **Pendiente.** npm: fuera del alcance de esta ronda. Demo: la imagen 26.7.2 no está en el Docker local y cambiar la etiqueta impediría arrancar la demo sin descarga; se actualiza cuando se pueda descargar (ya anotado en README §6.3). |
| P1 | Media (probable) | Secuestro previo de cuenta al vincular Google o Facebook: el flujo estándar `first broker login` permite a la víctima vincular su identidad, por enlace al correo, a una cuenta local que un atacante creó antes con ese correo y su propia contraseña. | No se cambió el JSON del realm: no se puede probar sin un proveedor real y un flujo mal importado impide entrar. Queda el riesgo, el cambio recomendado (vincular solo re-autenticando, y borrar cuentas sin confirmar a las 48 h) y la prueba de seis pasos en el README de despliegue §4.2. | **Pendiente.** No explotable hoy: los proveedores están apagados. Bloquea encenderlos. |
| P2 | Baja (probable) | El perfil guardaba el correo del token sin mirar `email_verified`, y varias funciones buscan usuarios por ese correo (miembros de tienda y de banco, garantía incluida). | El perfil guarda el correo solo si viene verificado, y lo completa en la primera petición posterior a la verificación. La búsqueda por correo no devuelve a nadie si dos perfiles comparten la dirección. | Cerrado, con dos notas (§6.2) |

### 6.2 Notas

- **P2, alcance real.** En producción el realm tiene `verifyEmail=true`: Keycloak no termina el ingreso de una cuenta
  nueva hasta que confirma el correo, así que los tokens ya llegaban verificados. La corrección es defensa en
  profundidad (cuentas creadas por un administrador, cambios futuros del realm). En la demo el realm no verifica
  correos (no hay SMTP): los diez usuarios sembrados tienen `email_verified=true` (comprobado con un token real de la
  demo) y siguen igual; para quien se registre en la demo, `deploy/demo/docker-compose.yml` pone
  `MOTORIA_USER_EMAIL_REQUIRE_VERIFIED=false`. Esa variable **no** debe usarse en producción.
- **P2, índice único sobre `lower(email)`: no se creó.** Tres razones. (1) No se pueden ver los datos de producción:
  si hubiera dos perfiles con el mismo correo, la migración fallaría y el backend no arrancaría. La demo no tiene
  repetidos (11 perfiles, 11 correos distintos), pero eso no dice nada de producción. (2) El perfil sobrevive a la
  cuenta de Keycloak: si alguien borra su cuenta y otra persona (o la misma) se registra después con ese correo, el
  índice impediría crear el perfil nuevo y esa persona no podría usar Motoria. (3) Los correos guardados antes de
  esta corrección no se sabe si estaban verificados. Para crearlo hace falta primero: contar repetidos en producción
  (`select lower(email), count(*) from usr.user_profile where email is not null group by 1 having count(*) > 1`),
  decidir qué perfil conserva el correo, y que la creación del perfil resuelva el choque (quitar el correo al perfil
  antiguo). Mientras tanto, la búsqueda trata un correo repetido como «nadie».
- **S2, otros tipos de archivo.** `LISTING_PHOTO` e `INSPECTION_PHOTO` ya publicaban solo la copia sin metadatos.
  `IDENTITY_DOCUMENT` y `REGISTRY_DOCUMENT` solo los leen su dueño y el backoffice. `NOTARY_DOCUMENT` (PDF, JPEG o
  PNG) lo lee además el notario asignado al expediente, nunca la otra parte: si alguien sube la **foto** de un
  documento tomada con el teléfono, el notario recibe sus metadatos. No se recodifica porque es un documento del
  expediente (se conserva el archivo exacto y su huella) y quien lo lee es un profesional sujeto a secreto; queda
  como decisión abierta. Las preguntas de un anuncio no llevan fotos.
- **S2, tamaño y huella.** En una foto de cotización, `size_bytes`, `sha256` y `content_type` describen ahora la copia
  guardada (siempre JPEG), no el archivo subido. `capture_metadata` conserva si el original traía EXIF o GPS.
- **S4, frontend.** Ninguna pantalla lee `listing.vehicle.id`. El tipo `ListingVehicle.id` de
  `frontend/packages/api` sigue declarado como no nulo; conviene pasarlo a `Uuid | null` (no se tocó el frontend).
- **S1, Keycloak.** La regla de Caddy también rechaza `;` en `id.DOMINIO`. Ninguna ruta estándar de Keycloak usa
  parámetros de matriz; si un cliente antiguo los usara, vería 400.

### 6.3 Pruebas de esta ronda

- Backend: suite completa (`mvn -o -q test`), 2096 pruebas, 0 fallos, 0 errores, 6 omitidas (informes de surefire). Pruebas nuevas: `MatrixParameterFilterTest`, `MediaUploadServiceTest` (foto con GPS que se guarda sin EXIF), `ServicePhotoSanitizerTest`, `MediaMaintenanceResourceTest`, `ListingVehicleViewsTest` y `VerifiedEmailTest`.
- Regla de Caddy probada con el `Caddyfile` real de producción en un contenedor temporal de `caddy:2-alpine` (misma
  imagen que fija producción) y servicios simulados: antes del cambio `/api/backoffice;x/services/bookings`,
  `/api/admin;x/users`, `/api/q;x/metrics`, `/realms/master;x/x` y `/admin;x/master/console/` respondían 200 desde una
  IP no permitida; después, 400. `/api/backoffice/...` sigue en 403 desde fuera, `/api/listings?q=a;b` en 200,
  `/api/internal/...` en 404 y las páginas del portal en 200.
- nginx: `nginx -t` correcto y las mismas peticiones probadas en un contenedor temporal de la imagen del portal.

### 6.4 Pendiente tras esta ronda

1. **P1** antes de encender Google o Facebook (README de despliegue §4.2).
2. **S2:** ejecutar la limpieza de fotos ya subidas en cada entorno.
3. **S3:** decidir si las partes del expediente notarial deben ver el valor fiscal.
4. **S5, S6 y S7:** en la rama de servicios para el carro.
5. **S9:** dependencias de construcción del frontend y Keycloak de la demo.
6. **P2:** índice único del correo, después de revisar los datos de producción.
7. No cubierto por la segunda auditoría: revisión a fondo de los módulos anteriores (bancos, notarios, cobertura,
   inspección, WhatsApp) y aislamiento banco-banco y notario-notario (la demo solo tiene un usuario de cada uno).

## Anexo A: inventario de endpoints

El inventario con el rol efectivo de los 606 endpoints, tal como estaba al inicio de la auditoría, está en `inventario-endpoints-2026-12.txt`, junto a este informe. Las decisiones de negocio tomadas durante la corrección están en los mensajes de commit de la rama, con el prefijo «Seguridad» o la referencia al hallazgo.
