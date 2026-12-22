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

## Anexo A: inventario de endpoints

El inventario con el rol efectivo de los 606 endpoints, tal como estaba al inicio de la auditoría, está en `inventario-endpoints-2026-12.txt`, junto a este informe. Las decisiones de negocio tomadas durante la corrección están en los mensajes de commit de la rama, con el prefijo «Seguridad» o la referencia al hallazgo.
