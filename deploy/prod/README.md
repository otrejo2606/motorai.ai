# Motoria en producción: un servidor Linux con Docker

Esta carpeta pone Motoria en internet en **un solo servidor (VPS)** con Docker Compose y HTTPS automático.
Se basa en el demo (`deploy/demo`), pero sin contraseñas fijas, sin datos de ejemplo, sin pagos simulados,
con Keycloak en modo producción y con respaldos diarios.

| Dirección | Qué es |
| --- | --- |
| `https://DOMINIO` | Portal del cliente. La API está en `https://DOMINIO/api` |
| `https://admin.DOMINIO` | Backoffice (misma API en `/api`) |
| `https://id.DOMINIO` | Keycloak: inicio de sesión, registro y consola de administración (`/admin`) |

`DOMINIO` es el valor de `MOTORIA_DOMAIN` en `.env` (por ejemplo `motoriacr.com`).

## Qué contiene

| Archivo | Para qué |
| --- | --- |
| `docker-compose.yml` | Postgres 16, Redis, RabbitMQ, Keycloak, backend, portal, backoffice, Caddy y respaldos |
| `Caddyfile` | Proxy con HTTPS (Let's Encrypt), cabeceras de seguridad y restricciones por IP |
| `.env.example` | Todas las variables, comentadas. Se copia a `.env` (que nunca se sube al repositorio) |
| `keycloak/motoria-realm.json` | Realm de producción: sin usuarios de prueba, con los dominios y secretos como `${VARIABLE}` |
| `postgres/init/10-create-databases.sh` | Crea las bases `motoria` y `keycloak`, cada una con su propio usuario |
| `backup/` | Contenedor de respaldos: `backup.sh` (diario, 14 días, copia opcional a S3) y `restore.sh` |
| `s3/cors.template.json` | Reglas CORS para el bucket de fotos y documentos |
| `scripts/generate-secrets.sh` | Llena en `.env` los secretos aleatorios |
| `scripts/check-env.sh` | Revisa el `.env` antes de arrancar |

El tema de inicio de sesión **motoria** se monta desde `deploy/demo/keycloak/themes/motoria` (una sola copia en el
repositorio). Por eso en el servidor se clona el repositorio completo, no solo esta carpeta.

### Qué corre y qué no

- **Sí corren en el servidor:** Postgres (no expuesto), Redis (límite de peticiones y contador de vistas), RabbitMQ
  (eventos internos del backend; sin consola web), Keycloak, backend, portal, backoffice, Caddy y respaldos.
  El backend necesita Redis y RabbitMQ: no se pueden quitar.
- **No corre en el servidor:** el almacenamiento de fotos y documentos. Se usa un **S3 compatible externo**
  (AWS S3, Cloudflare R2, Backblaze B2, Wasabi, DigitalOcean Spaces...) configurado con `MOTORIA_S3_*`.
- **Opcional:** el generador de videos para redes (`docker compose --profile videos up -d`, imagen de ~4 GB).
- Solo Caddy publica puertos (80 y 443). Postgres, Redis y RabbitMQ están en una red interna sin salida a internet.

## 1. Requisitos

### Servidor

| | Mínimo (piloto) | Recomendado |
| --- | --- | --- |
| CPU | 2 vCPU | 4 vCPU |
| RAM | 4 GB (construyendo las imágenes fuera del servidor) | 8 GB (permite construir en el servidor) |
| Disco | 40 GB SSD | 80 GB SSD |
| Sistema | Ubuntu 24.04 LTS o Debian 12 | igual |

- Docker Engine 27 o superior con el plugin Compose v2 (`docker compose version`).
- Los límites de memoria de `.env` (`*_MEMORY_LIMIT`) están pensados para 8 GB. Con 4 GB bájelos
  (por ejemplo Postgres 1g, Keycloak 768m, backend 1g) y `POSTGRES_SHARED_BUFFERS=256MB`.

### DNS

Cree estos registros apuntando a la IP pública del servidor **antes** del primer arranque (Caddy los necesita
para obtener los certificados):

| Tipo | Nombre | Valor |
| --- | --- | --- |
| A | `DOMINIO` (raíz, `@`) | IP del servidor |
| A | `www` | IP del servidor (Caddy redirige a la raíz) |
| A | `admin` | IP del servidor |
| A | `id` | IP del servidor |
| AAAA | los mismos cuatro | IPv6 del servidor, solo si tiene |

Para el correo (SMTP) configure además los registros SPF, DKIM y DMARC que indique su proveedor de correo; sin
ellos los correos de verificación de Keycloak suelen llegar a spam.

### Servicios externos

- **Almacenamiento S3 compatible:** dos buckets (privado y público) y, para respaldos, un tercero.
- **SMTP transaccional** (Amazon SES, Postmark, Brevo, Mailgun, Google Workspace...): Keycloak lo exige porque la
  verificación de correo está activa.
- Según lo que vaya activando: Credid (registros), proveedor de IA, pasarela de pago, Meta/TikTok, servicio de
  indicadores económicos del BCCR (tipo de cambio diario: registro gratuito con correo y token).

## 2. Primer despliegue, paso a paso

### 2.1 Preparar el servidor

```bash
# Como root, una sola vez
adduser despliegue && usermod -aG sudo despliegue
# Copie su llave pública SSH a /home/despliegue/.ssh/authorized_keys y PRUEBE entrar con ella antes de seguir.

# SSH solo con llave y sin root
sed -i 's/^#\?PasswordAuthentication.*/PasswordAuthentication no/; s/^#\?PermitRootLogin.*/PermitRootLogin no/' /etc/ssh/sshd_config
systemctl restart ssh

# Cortafuegos: solo 22, 80 y 443
apt-get update && apt-get install -y ufw fail2ban unattended-upgrades
ufw default deny incoming && ufw default allow outgoing
ufw allow 22/tcp && ufw allow 80/tcp && ufw allow 443/tcp && ufw allow 443/udp
ufw enable

# Docker (repositorio oficial)
curl -fsSL https://get.docker.com | sh
usermod -aG docker despliegue
```

> Docker publica puertos por encima de `ufw`. Por eso en `docker-compose.yml` **solo Caddy** tiene `ports:`.
> No agregue `ports:` a Postgres, Redis, RabbitMQ, Keycloak ni al backend.

### 2.2 Traer el código

```bash
sudo mkdir -p /opt/motoria && sudo chown despliegue: /opt/motoria
git clone <URL-del-repositorio> /opt/motoria
cd /opt/motoria/deploy/prod
```

### 2.3 Configurar `.env`

```bash
cp .env.example .env
./scripts/generate-secrets.sh .env     # contraseñas internas y llaves de cifrado al azar
nano .env                              # complete los CHANGE_ME restantes y revise el resto
./scripts/check-env.sh .env            # debe terminar sin ERROR
```

- `.env` queda con permisos `600`. **Guarde una copia en un gestor de contraseñas**: si se pierden
  `MOTORIA_USER_CRYPTO_KEY` o `MOTORIA_IDENTITY_HASH_KEY`, las cédulas cifradas de la base y de los respaldos no se
  pueden recuperar. Esas dos llaves **no se cambian** una vez que hay datos.
- `MOTORIA_PAYMENT_PROVIDER=none` hasta contratar una pasarela. `sandbox` está prohibido: el backend no arranca.
- Los proveedores en `stub` (Credid, IA, clasificador de fotos, visión) devuelven respuestas simuladas.
  `check-env.sh` los avisa. Cámbielos cuando tenga cada contrato.
- **Patrocinantes** (`MOTORIA_SPONSORS_ENABLED`, por defecto `false`): los espacios de patrocinantes de la búsqueda del portal
  quedan apagados en producción. El demo los enciende solo con contenido ficticio. Actívelos
  (`MOTORIA_SPONSORS_ENABLED=true`) **cuando exista el primer patrocinante** con contrato firmado y su contenido real
  cargado en lugar del de demostración; como la variable queda fija en la imagen del portal, después reconstruya y
  despliegue el portal (paso 2.5).

- **WhatsApp oficial** (`add-whatsapp-asistente`): con `MOTORIA_WHATSAPP_GATEWAY=stub` el canal funciona solo con el
  simulador del backoffice (página WhatsApp). Para conectarlo a Meta:
  1. Verifique el negocio en Meta Business Manager, cree la app y agregue el producto WhatsApp; registre el número.
  2. Cree un usuario del sistema con permiso `whatsapp_business_messaging` y genere su token permanente:
     `MOTORIA_WHATSAPP_ACCESS_TOKEN`. Copie el *Phone number ID* en `MOTORIA_WHATSAPP_PHONE_NUMBER_ID` y el *App secret*
     en `MOTORIA_WHATSAPP_APP_SECRET`. Invente `MOTORIA_WHATSAPP_VERIFY_TOKEN` (al azar, 32+ caracteres).
  3. En la app de Meta, configure el webhook con la URL `https://<MOTORIA_DOMAIN>/api/whatsapp/webhook` (Caddy
     quita `/api`) y el mismo verify token; suscríbase al campo `messages`.
  4. Pida la aprobación de las plantillas (categoría *Utility*, español, un parámetro `{{1}}`) con los nombres de
     `MOTORIA_WHATSAPP_TEMPLATE_*`. Solo después ponga `MOTORIA_WHATSAPP_NOTIFICATIONS_ENABLED=true`.
  5. Cambie `MOTORIA_WHATSAPP_GATEWAY=cloud-api`. Las variables `MOTORIA_WHATSAPP_*` deben pasarse al servicio `backend`
     en `docker-compose.yml` (pendiente de agregar en ese archivo).
- **OmniaBrain** (`add-integracion-omniabrain`): contratos, facturación electrónica, cobro, liquidaciones y tickets de
  reclamos. Con `MOTORIA_OMNIABRAIN_ENABLED=false` (por defecto) nada cambia. Para encenderla:
  1. `MOTORIA_OMNIABRAIN_ENABLED=true` con `MOTORIA_OMNIABRAIN_ADAPTER=manual`: no sale nada de Motoria; los eventos
     quedan en el backoffice (página «Integración OmniaBrain») para exportarlos y cargarlos a mano, y un ADMIN
     registra ahí los pagos confirmados (con la clave del comprobante) y el estado de los contratos de agencias.
  2. Para cobrar con OmniaBrain: `MOTORIA_PAYMENT_PROVIDER=omniabrain` (exige la integración encendida).
  3. Cuando llegue la documentación de OmniaBrain: `MOTORIA_OMNIABRAIN_ADAPTER=http`, `MOTORIA_OMNIABRAIN_BASE_URL`,
     `MOTORIA_OMNIABRAIN_API_KEY` y dos claves HMAC al azar (32+ caracteres) `MOTORIA_OMNIABRAIN_OUTBOUND_SECRET` y
     `MOTORIA_OMNIABRAIN_WEBHOOK_SECRET`, compartidas con OmniaBrain por un canal seguro. El webhook de entrada es
     `https://<MOTORIA_DOMAIN>/api/integrations/omniabrain/webhook` (firma `X-OmniaBrain-Signature` sobre
     `timestamp.cuerpo` y `X-OmniaBrain-Timestamp`, ventana de 5 minutos). Rutas y nombres de cabeceras se ajustan con
     las variables `MOTORIA_OMNIABRAIN_PATH_*` y `MOTORIA_OMNIABRAIN_*_HEADER` de `application.properties`.
  4. El adaptador `simulator` es solo para la demo: el backend no arranca con él en producción.
- **Cobros con CyberSource / Visa Acceptance** (`add-pagos-cybersource`): pago con tarjeta en la página segura de
  CyberSource (Secure Acceptance Hosted Checkout); la tarjeta nunca pasa por Motoria. Funciona con cualquier banco
  adquirente que procese con CyberSource: nada del código depende del banco. Para encenderlo:
  1. Con el banco adquirente y CyberSource: cuenta (merchant ID) en el entorno de **pruebas**
     (`businesscentertest.cybersource.com`) y luego en **producción** (los perfiles no se copian entre entornos).
  2. En el Business Center, cree el perfil de Secure Acceptance (tipo *Hosted Checkout*), habilite CRC y/o USD,
     tarjetas y 3-D Secure (Payer Authentication, lo activa el soporte de CyberSource), pida la página de respuesta
     «hosted by you» y el *Merchant POST URL* con estas URL (Motoria también las envía firmadas en cada pago):
     - respuesta al navegador y cancelación: `https://<MOTORIA_DOMAIN>/api/payments/returns/cybersource`
     - notificación servidor a servidor: `https://<MOTORIA_DOMAIN>/api/payments/webhooks/cybersource`
  3. Genere la *Security Key* del perfil (firma HMAC-SHA256): `access key` y `secret key`. Genere también una clave
     REST *shared secret* (Key Management): `key id` y `shared secret`.
  4. En `.env` (o el gestor de secretos): `MOTORIA_PAYMENT_PROVIDER=cybersource`,
     `MOTORIA_CYBERSOURCE_ENVIRONMENT=test|production`, `MOTORIA_CYBERSOURCE_REST_AUTH=jwt` y, por perfil (ranuras
     `P1`, `P2`): `_ID` (id lógico libre, por ejemplo `crc`), `_CURRENCIES` (`CRC`, `USD` o `CRC,USD`), `_MERCHANT_ID`,
     `_PROFILE_ID`, `_ACCESS_KEY`, `_SECRET_KEY`, `_REST_KEY_ID`, `_REST_SECRET_KEY` y `_NEW_CHARGES` (`true`).
     Cada cobro nuevo usa el primer perfil que acepte su moneda. El backend no arranca si falta algo.
  5. Rotación de claves: ponga la clave anterior en `_PREVIOUS_ACCESS_KEY`/`_PREVIOUS_SECRET_KEY` y la nueva en
     `_ACCESS_KEY`/`_SECRET_KEY`; al terminar la ventana, borre las anteriores.
  6. Cambio de banco: configure el perfil nuevo en otra ranura y deje el anterior con `_NEW_CHARGES=false` hasta que
     pase el plazo de reembolsos (180 días): sus cobros se siguen consultando y reembolsando con sus credenciales.
  7. Un job concilia cada 5 minutos los cobros pendientes (Transaction Search) y reintenta reembolsos sin duplicarlos.
- **Cobros con Facturero** (`add-pagos-facturero`): el anuncio destacado (y, si se quiere, la publicación) se cobra con
  tarjeta en la página de Facturero, que emite el tiquete electrónico al aprobarse el pago. Funciona junto a
  `MOTORIA_PAYMENT_PROVIDER`, que sigue cobrando lo demás. Repuestos, notarios y servicios de aliados no se aceptan aquí:
  es dinero de terceros. Para encenderlo:
  1. En Facturero, registre a Motoria como emisor (certificado y credenciales de Hacienda), active el pago con tarjeta y
     cree una llave de API: `test_...` primero, `fk_...` para cobrar de verdad.
  2. En Facturero, Configuración → Integración API → Callbacks, ponga
     `https://<MOTORIA_DOMAIN>/api/payments/webhooks/facturero` en el mismo modo de la llave y copie el secreto.
  3. En `.env`: `MOTORIA_FACTURERO_PURPOSES=PROMOTION`, `_BASE_URL`, `_API_KEY`, `_WEBHOOK_SECRET` y `_CABYS`. Agregue el
     origen de Facturero a `MOTORIA_PAYMENT_CHECKOUT_ORIGINS` y **reconstruya el portal** (paso 2.5): sin eso, el portal no
     abre la página de pago.
  4. La tarifa (`MOTORIA_PROMOTION_FEE_FEATURED_15`) va en colones y con IVA incluido.
  5. Si el callback no llega, un job consulta a Facturero cada 5 minutos los cobros con más de 10 minutos.
  6. **Reembolsos:** el dinero se devuelve solo, pero la **nota de crédito la emite una persona** en Facturero. El registro
     avisa con `payment.facturero.credit_note_required`. Ponga en `MOTORIA_PAYMENT_REFUND_EXHAUSTED_NOTIFY` los usuarios que
     deben enterarse de un reembolso que no se pudo completar; vacía, solo queda en el registro.
- **Tipo de cambio diario del BCCR** (`add-tipo-cambio-bccr`): las conversiones colón/dólar (ficha del anuncio,
  financiamiento, venta asistida, gama alta, simulador de seguros) usan la tasa de referencia de **venta** del Banco
  Central (indicador 318; la compra es el 317). Para encenderlo:
  1. Regístrese gratis en el sitio del BCCR (suscripción al servicio web de indicadores económicos): le envía un
     **token** ligado a su correo.
  2. En `.env`: `MOTORIA_BCCR_EMAIL` y `MOTORIA_BCCR_TOKEN` (solo por variables de entorno, nunca en el repositorio).
     `check-env.sh` los exige mientras `MOTORIA_BCCR_ENABLED` no sea `false`.
  3. **Verifique la ruta antes de producción.** El cliente usa el servicio clásico
     `wsindicadoreseconomicos.asmx/ObtenerIndicadoresEconomicosXML` (GET con `Indicador`, `FechaInicio` y `FechaFinal`
     en dd/MM/aaaa, `Nombre`, `SubNiveles=N`, `CorreoElectronico` y `Token`). El BCCR renovó su sitio en noviembre de
     2025: confirme con su documentación oficial la URL (`MOTORIA_BCCR_URL`) y el formato de la respuesta. Si el
     servicio cambió, se implementa otro `ExchangeRateSource` sin tocar el resto.
  4. El job carga a las 06:20 y a las 18:20 (hora de Costa Rica; el BCCR publica la tasa del día siguiente por la
     tarde) y, al arrancar, rellena en una sola consulta los días que falten de los últimos 90. Sin credenciales no
     llama al BCCR (lo deja en el log) y no falla el arranque. Un día sin tasa (fin de semana, BCCR caído) usa la
     última anterior; sin ninguna tasa cargada se usa `MOTORIA_FINANCING_USD_CRC_RATE` como respaldo.
  5. Backoffice → «Tipo de cambio»: tasa vigente, estado de la última carga, «Cargar ahora» y registro manual de una
     tasa (fuente MANUAL) si el BCCR falla. Las operaciones que guardan la tasa usada (venta asistida, comisiones,
     liquidaciones) la mantienen congelada: una tasa nueva no recalcula históricos.

### 2.4 Preparar los buckets S3

1. Cree `MOTORIA_S3_BUCKET` (privado: documentos de identidad y del registro, fotos originales) y
   `MOTORIA_S3_PUBLIC_BUCKET` (lectura pública: fotos publicadas de los anuncios).
2. Solo el bucket público permite lectura anónima. El privado nunca.
3. Cree una llave de acceso limitada a esos dos buckets (no una llave de administrador de la cuenta).
4. Reglas CORS (los navegadores suben las fotos directo al bucket con URL firmadas):

   ```bash
   sed "s/MOTORIA_DOMAIN/$(grep ^MOTORIA_DOMAIN= .env | cut -d= -f2)/g" s3/cors.template.json > s3/cors.json
   aws s3api put-bucket-cors --bucket motoria-private --cors-configuration file://s3/cors.json [--endpoint-url ...]
   aws s3api put-bucket-cors --bucket motoria-public  --cors-configuration file://s3/cors.json [--endpoint-url ...]
   ```

   (En Cloudflare R2 y otros proveedores también se puede pegar desde su panel.)
5. Active el **versionado** de objetos en el bucket privado: es el respaldo de las fotos y documentos
   (los respaldos de este README cubren solo las bases de datos).
6. Para respaldos, cree otro bucket (`BACKUP_S3_BUCKET`) con su propia llave y una regla de ciclo de vida que borre
   lo que tenga más de 30-90 días.

### 2.5 Construir las imágenes

**Opción A: en el servidor** (más simple; necesita 8 GB de RAM; la primera vez tarda 10-20 minutos):

```bash
docker compose build
```

**Opción B: en otra máquina y publicar en un registro privado** (recomendado cuando hay CI):

```bash
# En la máquina de construcción, con el MISMO .env de producción (el portal y el backoffice llevan la URL de
# Keycloak fija en la imagen: una imagen construida para motoriacr.com solo sirve para motoriacr.com).
export MOTORIA_IMAGE_PREFIX=ghcr.io/su-organizacion/motoria MOTORIA_VERSION=2026.12.20
docker compose --env-file .env build backend portal backoffice backup
docker compose --env-file .env push backend portal backoffice backup

# En el servidor: ponga los mismos MOTORIA_IMAGE_PREFIX y MOTORIA_VERSION en .env y
docker login ghcr.io
docker compose pull
```

### 2.6 Arrancar

```bash
# Carpeta de respaldos (BACKUP_DIR): el contenedor de respaldos corre como postgres (uid 70), sin root.
sudo install -d -o 70 -g 70 -m 700 /var/backups/motoria
docker compose up -d
docker compose ps                      # todos deben llegar a "healthy" (el backend tarda 1-2 minutos)
docker compose logs -f backend         # Flyway aplica todas las migraciones en el primer arranque
```

El primer arranque de Keycloak importa el realm `motoria` (ver sección 4) y tarda un poco más.

### 2.7 Asegurar Keycloak

1. Entre a `https://id.DOMINIO/admin` con `KEYCLOAK_ADMIN_USER` / `KEYCLOAK_ADMIN_PASSWORD` (usuario temporal).
2. En el realm **master**: cree su usuario administrador nominal, asígnele el rol `admin`, póngale la acción
   requerida **Configure OTP** (segundo factor) y entre con él.
3. Borre el usuario temporal. (Keycloak solo crea el temporal si no existe ningún administrador, así que no vuelve
   a aparecer.)
4. En el realm **motoria** → *Realm settings* → *Email*: use **Test connection** para confirmar el SMTP.
5. La consola (`/admin`) y el realm `master` solo responden desde `KEYCLOAK_ADMIN_ALLOWED_CIDRS` (obligatoria en
   `.env`); desde otras IP Caddy responde 403.

**Antes de borrar el usuario temporal (paso 3)** aplique la configuración del registro: la casilla obligatoria de
Términos y Política de privacidad guarda la fecha de aceptación solo si la acción requerida «Terms and Conditions»
está habilitada, y esa parte no viaja en el archivo del realm (sección 4.3 explica por qué):

```bash
docker compose exec -T -e KC_ADMIN_USER="$(grep ^KEYCLOAK_ADMIN_USER= .env | cut -d= -f2)" \
  -e KC_ADMIN_PASSWORD="$(grep ^KEYCLOAK_ADMIN_PASSWORD= .env | cut -d= -f2)" \
  keycloak sh -s < scripts/keycloak-registro.sh
```

### 2.8 Crear el primer usuario del equipo

1. Regístrese en `https://DOMINIO` como cualquier persona (recibirá el correo de verificación).
2. En la consola de Keycloak → realm **motoria** → *Users* → su usuario → *Role mapping*: asigne `BACKOFFICE`
   (y `ADMIN` si corresponde). En el siguiente inicio de sesión Keycloak le pedirá configurar el segundo factor
   (OTP): es obligatorio para `ADMIN`, `BACKOFFICE`, `BANK`, `NOTARY`, `STORE` y `PARTNER` (sección 6.3).
3. Entre a `https://admin.DOMINIO`.

### 2.9 Verificar

```bash
D=$(grep ^MOTORIA_DOMAIN= .env | cut -d= -f2)
curl -sI https://$D | head -1                               # 200
curl -s  https://$D/api/catalog/makes | head -c 200; echo   # JSON del catálogo
curl -sI https://$D/api/q/metrics | head -1                 # 404: las rutas internas no se publican
curl -s  https://$D/robots.txt | head -3                    # lo genera el backend
curl -s  https://id.$D/realms/motoria/.well-known/openid-configuration | grep -o '"issuer":"[^"]*"'
docker compose exec backup backup.sh                        # primer respaldo manual
```

## 3. Actualizar a una nueva versión

```bash
cd /opt/motoria && git pull
cd deploy/prod
docker compose exec backup backup.sh          # 1. respaldo antes de cambiar nada
docker compose build                          # 2a. construir en el servidor, o
# docker compose pull                         # 2b. con MOTORIA_VERSION nuevo en .env, si usa registro
docker compose up -d                          # 3. recrea solo lo que cambió
docker compose logs -f backend                # 4. Flyway aplica las migraciones nuevas al arrancar
```

- Las migraciones de Flyway solo van hacia adelante. Si una versión nueva falla **después** de migrar, volver a la
  imagen anterior no deshace la migración: restaure el respaldo del paso 1 (sección 5.3) y luego la imagen anterior.
  Por eso conviene etiquetar las imágenes con versión (`MOTORIA_VERSION=2026.12.20`) y no solo `latest`.
- Imágenes base (Postgres, Redis, RabbitMQ, Keycloak, Caddy): `docker compose pull && docker compose up -d` una vez
  al mes. Para subir de versión mayor de Keycloak lea antes sus notas de migración. Postgres 16 → 17 requiere
  `pg_dump`/restauración, no basta cambiar la etiqueta.
- Cambios en `.env`: `docker compose up -d` recrea los servicios afectados.
- **Al actualizar desde una versión anterior a diciembre de 2026** (contenedores sin root): el portal y el
  backoffice escuchan en el puerto 8080 interno (Caddy ya apunta ahí) y el contenedor de respaldos corre como
  postgres: antes del `up -d`, `sudo chown -R 70:70 "$BACKUP_DIR"` (los respaldos anteriores eran de root y la
  rotación no podría borrarlos).

## 4. Realm de Keycloak

`keycloak/motoria-realm.json` se deriva del realm del demo con estos cambios:

- **Sin usuarios** (ni los de prueba ni sus contraseñas). Las cuentas nuevas reciben `BUYER` y `SELLER` (sección 6.3).
- Clientes `motoria-portal-cliente` y `motoria-backoffice` con PKCE y URIs **exactas**: retorno
  `https://DOMINIO/callback` y `https://admin.DOMINIO/callback`, cierre de sesión solo hacia `https://DOMINIO/` y
  `https://admin.DOMINIO/`. Ambos agregan la audiencia `motoria-backend` a sus tokens; `motoria-backend` usa el secreto
  `MOTORIA_OIDC_SECRET`.
- Roles `BUYER`, `SELLER`, `DEALER`, `STORE`, `BACKOFFICE`, `ADMIN`, `BANK`, `NOTARY`, `PARTNER`… y el rol interno
  `MFA_REQUIRED` (lo heredan `ADMIN`, `BACKOFFICE`, `BANK`, `NOTARY`, `STORE` y `PARTNER`): el flujo de inicio de
  sesión `motoria-browser` exige OTP a quien lo tenga.
- Refresh tokens de un solo uso (`revokeRefreshToken`), eventos de administración con detalle.
- Tema de inicio de sesión **motoria**, idioma español por defecto.
- **Verificación de correo** obligatoria y recuperación de contraseña activas (requieren SMTP). Los correos usan el
  tema **motoria** (`emailTheme`): español de «usted», sin imágenes externas (sección 4.4).
- **Casilla obligatoria de Términos y Política de privacidad** en el registro y fecha de aceptación en el access
  token (`terms_accepted_at`), con la que el backend registra el consentimiento de tratamiento de datos (sección 4.3).
- **Protección contra fuerza bruta:** 5 intentos fallidos, espera creciente desde 1 minuto hasta 15.
- **Política de contraseñas:** 12 caracteres o más, mayúscula, minúscula y número, distinta del usuario y del correo,
  sin repetir las 5 anteriores.
- SSL exigido para conexiones externas, eventos de inicio de sesión y de administración guardados 30 días.

**Cómo se importa.** Los valores `${MOTORIA_DOMAIN}`, `${MOTORIA_OIDC_SECRET}`, `${MOTORIA_SMTP_*}` y
`${KEYCLOAK_SMTP_FROM}` del archivo son **marcadores que Keycloak reemplaza con sus variables de entorno** al importar
(función estándar de `--import-realm`; el compose le pasa esas variables). Así ningún secreto queda escrito en disco.
La importación ocurre **solo la primera vez** (si el realm `motoria` no existe). Después, los cambios se hacen en la
consola; editar el JSON ya no tiene efecto.

Si prefiere generar un archivo ya resuelto (por ejemplo para revisarlo), puede usar `envsubst`:

```bash
set -a; . ./.env; set +a; export KEYCLOAK_SMTP_FROM=$MOTORIA_EMAIL_FROM
envsubst '${MOTORIA_DOMAIN} ${MOTORIA_OIDC_SECRET} ${MOTORIA_SMTP_HOST} ${MOTORIA_SMTP_PORT} ${MOTORIA_SMTP_USERNAME} ${MOTORIA_SMTP_PASSWORD} ${KEYCLOAK_SMTP_FROM}' \
  < keycloak/motoria-realm.json > /tmp/realm-resuelto.json   # contiene secretos: bórrelo al terminar
```

Para volver a importar desde cero en un servidor **sin usuarios reales**: borre el realm `motoria` en la consola y
reinicie Keycloak (`docker compose restart keycloak`).

### 4.1 Iniciar sesión y crear cuenta con Google y Facebook

El realm trae los proveedores `google` y `facebook` (los nativos de Keycloak) **apagados** hasta que el `.env` los
encienda. Con un proveedor encendido, la página de ingreso y la de «Crear cuenta» muestran «Continuar con Google» /
«Continuar con Facebook»; apagado, el botón no aparece.

**Qué se configuró (y por qué):**

- **Datos mínimos (Ley 8968):** se piden solo `openid email profile` (Google) y `email public_profile` (Facebook);
  Keycloak guarda nombre, apellidos y correo. No se guarda la foto ni el token de la red social (`storeToken=false`).
  Los datos se copian solo en el primer ingreso (`syncMode=IMPORT`): después el usuario los edita en Motoria.
- **Cuentas nuevas:** reciben los mismos roles que el registro normal (`default-roles-motoria`: `BUYER` y `SELLER`) y
  ningún nivel de identidad: la verificación de cédula sigue igual. El backend solo usa el `sub` y el correo del token,
  así que no cambia nada para ellas.
- **Correo que ya existe (primer ingreso):** flujo estándar `first broker login`. **No vincula solo por coincidir el
  correo:** muestra «Ya existe una cuenta con ese correo» y pide probar que la cuenta es suya, con un enlace al correo
  o ingresando con su contraseña (y su OTP si lo tiene). `trustEmail` es `true` en Google (verifica el correo) y
  `false` en Facebook: con Facebook la cuenta nueva debe confirmar el correo como en el registro normal.
- **OTP por rol también con redes sociales:** el formulario `motoria-browser` no corre cuando se entra por Google o
  Facebook, así que cada proveedor usa el flujo posterior `motoria-red-social-otp-por-rol`: pide OTP (o configurarlo)
  a quien tenga `MFA_REQUIRED` y deja pasar a los demás (`allow-access`; un flujo con solo un paso condicional falso
  rechazaría el ingreso).
- **CSP:** los botones son enlaces y Google/Facebook vuelven por redirección (GET), así que no hace falta abrir
  `form-action` ni otra directiva. Las páginas de Keycloak traen su propia CSP (Caddy no pone la suya encima).

**Qué debe hacer usted (una vez):**

1. **Google** — en [Google Cloud Console](https://console.cloud.google.com/) → *APIs y servicios*:
   - *Pantalla de consentimiento de OAuth*: tipo **Externo**, nombre «Motoria», correo de soporte, logo, dominio
     autorizado `DOMINIO`, enlaces a la política de privacidad y a las condiciones; alcances solo `openid`, `email` y
     `profile` (no requieren revisión de Google). Publíquela («En producción»).
   - *Credenciales* → *Crear ID de cliente de OAuth* → **Aplicación web**. URI de redireccionamiento autorizado,
     exacto: `https://id.DOMINIO/realms/motoria/broker/google/endpoint`.
   - Copie el ID y el secreto a `MOTORIA_GOOGLE_CLIENT_ID` y `MOTORIA_GOOGLE_CLIENT_SECRET`, y ponga
     `MOTORIA_GOOGLE_ENABLED=true`.
2. **Facebook** — en [Meta for Developers](https://developers.facebook.com/apps/) cree una app de tipo
   **Consumidor** con el caso de uso «Autenticar y solicitar datos a los usuarios con el inicio de sesión con Facebook»:
   - Permisos: solo `email` y `public_profile`.
   - *Inicio de sesión con Facebook* → *Configuración*: «URI de redireccionamiento de OAuth válidos», exacto:
     `https://id.DOMINIO/realms/motoria/broker/facebook/endpoint`; deje activos «Inicio de sesión con OAuth web» y
     «Usar modo estricto para URI de redireccionamiento».
   - *Configuración de la app* → *Básica*: URL de la **política de privacidad**, de las **condiciones del servicio** y
     de las **instrucciones de eliminación de datos**: `https://DOMINIO/eliminar-mis-datos` (página pública del
     portal; ponga en `MOTORIA_PRIVACY_EMAIL` el correo que atiende esas solicitudes: la imagen del portal no se
     construye si no hay un correo válido ahí ni un número en `MOTORIA_WHATSAPP`). Ícono, categoría y dominio.
   - **Verificación del negocio** (*Configuración del negocio* → *Centro de seguridad*) y paso de la app a modo
     **Activo/En vivo**: mientras esté en desarrollo solo pueden ingresar los usuarios de prueba de la app.
   - Copie el identificador y la clave secreta de la app a `MOTORIA_FACEBOOK_CLIENT_ID` y
     `MOTORIA_FACEBOOK_CLIENT_SECRET`, y ponga `MOTORIA_FACEBOOK_ENABLED=true`.
3. `./scripts/check-env.sh` rechaza un proveedor encendido sin ID o secreto.

**Servidor nuevo:** con esas variables en el `.env` antes del primer `up -d`, la importación crea los proveedores ya
encendidos (los marcadores `${MOTORIA_GOOGLE_ENABLED:false}`, `${MOTORIA_GOOGLE_CLIENT_ID:}`… se reemplazan al importar).

**Realm ya importado** (el JSON ya no se vuelve a leer). En la consola, realm **motoria**:

1. *Authentication* → *Create flow* `motoria-red-social-otp-por-rol` (tipo *Basic flow*). Dentro: *Add sub-flow*
   `motoria-red-social-otp-condicional` con requisito **Conditional**; en el subflujo *Add condition* «Condition -
   user role» (**Required**, configuración: rol `MFA_REQUIRED`) y *Add step* «OTP Form» (**Required**). En el flujo
   principal, *Add step* «Allow access» (**Required**).
2. *Identity providers* → **Google**: Client ID y secreto; *Scopes* `openid email profile`; *Trust email* activo;
   *Store tokens* apagado; *Sync mode* **Import**; *First login flow* `first broker login`; *Post login flow*
   `motoria-red-social-otp-por-rol`. Revise que el *Redirect URI* que muestra coincide con el registrado en Google.
3. *Identity providers* → **Facebook**: igual, con *Scopes* `email public_profile` y *Trust email* **apagado**.
4. Pruebe en una ventana privada: botón visible, cuenta nueva con `BUYER`/`SELLER`, y que un usuario con rol
   `BACKOFFICE` que entra por Google recibe la pantalla de OTP.

Quitar la conexión: el usuario la quita en `https://id.DOMINIO/realms/motoria/account` → *Seguridad de la cuenta* →
*Cuentas vinculadas*; un administrador, en *Users* → usuario → *Identity provider links*.

### 4.2 Antes de encender Google o Facebook: secuestro previo de cuenta (auditoría P1, pendiente)

**Estado: no corregido en el JSON del realm.** Los proveedores vienen apagados, así que hoy no es explotable; debe
resolverse en *staging* **antes** de poner `MOTORIA_GOOGLE_ENABLED=true` o `MOTORIA_FACEBOOK_ENABLED=true`. No se
cambió el flujo en `keycloak/motoria-realm.json` porque no se pudo probar con un proveedor real y un flujo de
autenticación mal importado deja a los usuarios sin poder entrar.

**El riesgo.** El registro es abierto y el flujo `first broker login` es el estándar de Keycloak:

1. El atacante crea una cuenta local con el correo de la víctima y **su** contraseña. No confirma el correo (no puede),
   así que no logra entrar, pero la cuenta queda creada con esa contraseña.
2. Tiempo después la víctima pulsa «Continuar con Google» con ese mismo correo. Keycloak responde «Ya existe una
   cuenta con ese correo» y le ofrece probar que es suya **con un enlace enviado a su correo**. La víctima, que sí
   recibe el correo, lo confirma: su identidad de Google queda vinculada a la cuenta que creó el atacante, y el correo
   de esa cuenta pasa a verificado.
3. La contraseña del atacante sigue siendo válida en esa cuenta: entra con ella y ve lo que la víctima haga en Motoria.

**Cambio recomendado** (dos medidas, se complementan):

- **A. Vincular solo re-autenticando, no por enlace al correo.** En la consola, realm **motoria** → *Authentication*
  → duplique el flujo `first broker login` (p. ej. `motoria-first-broker-login`) y, en la copia, dentro del subflujo
  de verificación de la cuenta existente, ponga en **Disabled** el paso de verificación por correo (en la consola de
  Keycloak 26 aparece como «Verify existing account by Email»; confirme el nombre en su versión) y deje el de
  re-autenticación con usuario y contraseña. Asigne la copia como *First login flow* de Google y de Facebook. Efecto:
  quien entra por Google con un correo que ya tiene cuenta local debe escribir la contraseña de esa cuenta; la
  víctima del paso 2 no la conoce, no vincula, y el atacante no gana nada. Costo: un usuario legítimo que olvidó su
  contraseña debe usar «¿Olvidó su contraseña?» antes de vincular.
- **B. Borrar las cuentas que nunca confirmaron el correo.** Una cuenta local sin `emailVerified` después de 24–48 h
  es basura o un intento de este ataque. Bórrelas con una tarea periódica (Admin API de Keycloak: usuarios con
  `emailVerified=false` creados hace más de 48 h y sin identidades vinculadas). Hoy **no existe** esa tarea en el
  despliegue. Con B sola el ataque sigue siendo posible durante esas 48 h; con A sola, la cuenta del atacante bloquea
  el ingreso por Google de la víctima hasta que soporte la borre. Por eso van las dos.

**Prueba en staging** (con un proveedor real encendido; repítala para Google y para Facebook):

1. Registre una cuenta local con el correo `X` (una cuenta de Google de prueba) y contraseña `P`; **no** confirme el
   correo.
2. En una ventana privada, «Continuar con Google» con `X`. Esperado con la medida A: Keycloak pide la contraseña de
   la cuenta existente y **no** ofrece el enlace por correo. Sin conocer `P` no se puede continuar.
3. Compruebe en *Users* → usuario `X` → *Identity provider links* que **no** hay vínculo con Google.
4. Borre la cuenta del paso 1 (o espere a la tarea de la medida B) y repita el paso 2: ahora crea una cuenta nueva,
   con roles `BUYER`/`SELLER`, sin contraseña local.
5. Caso legítimo: cuenta local con correo **confirmado** y contraseña conocida → «Continuar con Google» → pide la
   contraseña (y el OTP si el rol lo exige) → queda vinculada.
6. Regresión: ingreso normal con contraseña, registro normal, y que un `BACKOFFICE` que entra por Google recibe el OTP
   (flujo posterior `motoria-red-social-otp-por-rol`).

Solo después de pasar los seis pasos, exporte el flujo nuevo y súmelo a `keycloak/motoria-realm.json` (y al realm de
la demo, que usa el mismo flujo estándar con los proveedores apagados).

Mientras tanto el backend ya no confía en un correo sin verificar (auditoría P2): el perfil solo guarda el correo si
el token trae `email_verified=true`, y la búsqueda de usuarios por correo (invitar a una tienda, a un banco, garantía
incluida) no encuentra cuentas sin verificar.

### 4.3 Casilla de Términos y Política de privacidad en el registro

**Qué hace.** La página «Cree su cuenta» muestra una casilla obligatoria «He leído y acepto los Términos y
condiciones y la Política de privacidad» (los dos enlaces abren el portal en otra pestaña) y, debajo, el texto del
consentimiento de tratamiento de datos (Ley 8968). Sin la casilla el navegador no envía el formulario y, si alguien se
lo salta, **Keycloak rechaza el registro**. Al aceptar:

1. Keycloak guarda en el usuario el atributo `terms_and_conditions` con la fecha (segundos desde 1970). Lo escribe el
   servidor; la persona no puede editarlo.
2. El cliente `motoria-portal-cliente` pone esa fecha en el access token como `terms_accepted_at`.
3. El backend, en la primera consulta del perfil o de `/consents`, registra el consentimiento `DATA_PROCESSING` como
   otorgado **con esa fecha** y con la versión del texto vigente ese día. Por eso «Consentimientos» ya no muestra «No
   otorgado» a quien acaba de registrarse. Se registra una sola vez: si la persona lo revoca después, queda revocado.

Se usa lo que Keycloak ya trae (el paso «Terms and conditions» del flujo de registro y la acción requerida «Terms
and Conditions»), sin extensiones propias. Quien entra **sin pasar por el formulario** (Google, Facebook o una cuenta
creada por un administrador) ve una página «Términos y Política de privacidad» con «Acepto / No acepto» en su primer
ingreso; al aceptar queda la misma fecha. Si no acepta, no entra.

**La versión aceptada.** Keycloak guarda la fecha, no la versión: con Keycloak sin extensiones, un atributo de versión
tendría que ser editable por el propio usuario y se borraría al actualizar el perfil. La versión la resuelve el
backend con la fecha: es `motoria.consent.text-version` y, **cuando el texto cambie**, el historial
`MOTORIA_CONSENT_TEXT_VERSION_HISTORY` (por ejemplo `2026-11@2026-11-01,2027-03@2027-03-15`: versión y fecha desde
la que rige). El registro definitivo (fecha, versión, otorgado o revocado) es la tabla `usr.consent`. Al publicar una
versión nueva de los Términos o de la Política: (1) agregue la entrada al historial y suba
`motoria.consent.text-version`; (2) si el cambio exige que todos vuelvan a aceptar, vea «Cuentas que ya existían».

**El texto.** La etiqueta y el párrafo de la casilla están en
`deploy/demo/keycloak/themes/motoria/login/messages/messages_es.properties` (`motoriaTerms*`). El párrafo repite el
texto del consentimiento `DATA_PROCESSING` del portal (`consents.types.DATA_PROCESSING.text`): si cambia uno, cambie
el otro. Como todo texto legal del proyecto, **debe revisarlo un abogado antes de producción**.

**Realm nuevo.** `keycloak/motoria-realm.json` ya trae el paso del flujo de registro en `REQUIRED` y el mapper del
token. Falta la acción requerida: el archivo no la lleva porque Keycloak, si recibe la lista `requiredActions`, deja
**sin registrar** toda acción que no venga en ella (verificar correo, cambiar contraseña, OTP…), y esa lista cambia
entre versiones. Por eso se aplica con el guion, una vez, en el paso 2.7. Sin ese paso la casilla es obligatoria pero
la fecha no se guarda (y «Consentimientos» seguiría en «No otorgado»).

**Realm ya creado (producción en marcha).** Keycloak no vuelve a importar un realm que existe, así que **no** hay que
reimportar nada:

1. Despliegue esta versión (el tema nuevo viene en el repositorio) y reinicie Keycloak para que lo cargue:
   `docker compose up -d && docker compose restart keycloak`. Hasta el paso 2 el registro se ve igual que antes (la
   plantilla solo dibuja la casilla cuando el realm la pide).
2. Aplique el guion (es idempotente; puede repetirlo):

   ```bash
   # Con usuario y clave de un administrador del realm master SIN segundo factor…
   docker compose exec -T -e KC_ADMIN_USER=<usuario> -e KC_ADMIN_PASSWORD=<clave> keycloak sh -s < scripts/keycloak-registro.sh
   # …o con un cliente de servicio (los administradores nominales tienen 2FA y no pueden usar usuario y clave aquí):
   docker compose exec -T -e KC_ADMIN_CLIENT=<cliente> -e KC_ADMIN_SECRET=<secreto> keycloak sh -s < scripts/keycloak-registro.sh
   ```

   Cliente de servicio temporal: consola → realm **master** → *Clients* → *Create client* → *Client authentication*
   ON, solo *Service accounts roles* → en *Service account roles* asigne `admin` → copie el secreto de *Credentials*.
   **Bórrelo al terminar.**
3. Lo mismo, a mano en la consola (realm **motoria**), si prefiere no usar el guion:
   - *Authentication* → *Required actions* → **Terms and Conditions**: *Enabled* ON y *Set as default action* ON.
   - *Authentication* → *Flows* → **registration** → paso **Terms and conditions** → *Required*.
   - *Clients* → `motoria-portal-cliente` → *Client scopes* → `motoria-portal-cliente-dedicated` → *Add mapper* →
     *By configuration* → **User Attribute**: nombre `aceptacion-terminos`, *User Attribute* `terms_and_conditions`,
     *Token Claim Name* `terms_accepted_at`, *Claim JSON Type* `long`, *Add to access token* ON y el resto OFF.
   - *Realm settings* → *Themes* → *Email theme* `motoria`.
4. Compruebe: en una ventana privada, «Crear cuenta» muestra la casilla; sin marcarla no deja continuar; con ella, la
   cuenta nueva ve «Otorgado» en `https://DOMINIO/consents`. `cd frontend && E2E_PORTAL_URL=https://DOMINIO node
   --test e2e/tests/09-registro-y-contrasena.e2e.js` revisa la casilla sin crear ninguna cuenta.

**Cuentas que ya existían.** No tienen fecha de aceptación y nada cambia para ellas: siguen entrando igual y pueden
otorgar el consentimiento desde «Consentimientos», como hasta ahora. Si el negocio decide que **todas** acepten en su
próximo ingreso, asígneles la acción requerida (hágalo en un horario de poco uso y avise antes):

```bash
docker compose exec -T keycloak sh -c '
  K=/opt/keycloak/bin/kcadm.sh
  $K config credentials --server http://localhost:8080 --realm master --client <cliente> --secret <secreto>
  first=0
  while ids=$($K get users -r motoria --fields id --format csv --noquotes --offset $first --limit 200) && [ -n "$ids" ]; do
    for id in $ids; do $K update users/$id -r motoria -s "requiredActions=[\"TERMS_AND_CONDITIONS\"]"; done
    first=$((first + 200))
  done'
```

Ese comando **reemplaza** las acciones pendientes de cada usuario (por ejemplo «configurar OTP» o «verificar el
correo» de quien aún no las cumplió): con cuentas en ese estado, asígnela una por una desde la consola (*Users* →
usuario → *Required user actions*), que agrega sin reemplazar.

**Qué se probó y qué no.** Todo lo anterior se recorrió de verdad con Keycloak **26.0.8** (la imagen del demo): realm
nuevo importado, realm viejo más el guion (dos veces, con usuario y con cliente de servicio), registro con y sin
casilla, usuario creado por un administrador, acción pendiente aceptada y rechazada, el bucle de «todas las cuentas»
(con varias páginas), token con el claim, y el backend registrando el consentimiento hasta verlo en `/consents` y
respetando una revocación. **No se probó con la 26.7.2 de este compose** (la imagen no estaba disponible), con el realm
de producción (flujo `motoria-browser`, verificación de correo obligatoria) ni con Google o Facebook: pruébelo primero
en un ambiente de ensayo.

### 4.4 Recuperar contraseña y correos de Keycloak

- «¿Olvidó su contraseña?» está habilitado (`resetPasswordAllowed`). La respuesta es la misma exista o no la cuenta
  («Si existe una cuenta con ese correo…»), para no revelar quién está registrado. El enlace sirve una sola vez y
  vence según *Realm settings* → *Tokens* → *User-Initiated Action Lifespan* (5 minutos por defecto).
- Los correos (restablecer contraseña, confirmar el correo, acciones pedidas por un administrador, avisos de
  seguridad) salen del tema `motoria` → carpeta `email/`: textos en `messages/messages_es.properties` y el marco HTML
  en `html/template.ftl`. Un realm ya creado toma el tema con el guion de la sección 4.3 o en *Realm settings* →
  *Themes* → *Email theme*.
- Requiere el SMTP del `.env` (`MOTORIA_SMTP_*`, `MOTORIA_EMAIL_FROM`). Pruébelo con *Realm settings* → *Email* →
  **Test connection** y luego con una cuenta suya: «¿Olvidó su contraseña?» → llega el correo → el enlace abre
  «Nueva contraseña» → entra con la clave nueva → el mismo enlace ya no sirve.
- **Probado** con Keycloak 26.0.8 y un servidor SMTP de prueba local (sin TLS ni autenticación): el recorrido completo
  y los correos de restablecer, verificar y «actualice su cuenta». **No probado**: el envío por el SMTP real de
  producción (STARTTLS y autenticación) ni la 26.7.2.

## 5. Respaldos

### 5.1 Qué se respalda

El servicio `backup` corre `backup.sh` todos los días a las 02:30 (hora de Costa Rica; `BACKUP_CRON`, formato cron
de 5 campos con números, `*`, listas, rangos y pasos). Corre como el usuario **postgres (uid 70), sin root**: el
horario lo evalúa `backup/entrypoint.sh` (el `crond` de busybox no ejecuta tareas sin root; prueba:
`sh backup/test-cron.sh`) y `BACKUP_DIR` debe pertenecer a `70:70` (`sudo install -d -o 70 -g 70 -m 700 DIR`; si
no, el contenedor no arranca y lo dice en `docker compose logs backup`):

- `pg_dump` en formato custom de las bases **motoria** y **keycloak**, más `globals.sql` (roles, sin contraseñas)
  y `SHA256SUMS`.
- Cada respaldo se verifica (`pg_restore --list`) y **siempre** se cifra y autentica antes de guardarse:
  `BACKUP_ENCRYPTION_PASSPHRASE` es obligatoria (sin ella el contenedor no arranca). Ver 6.9.
- Se guardan en `BACKUP_DIR` (por defecto `/var/backups/motoria`) y se borran los de más de 14 días
  (`BACKUP_RETENTION_DAYS`).
- Si `BACKUP_S3_BUCKET` tiene valor, cada respaldo se sube a `s3://BUCKET/BACKUP_S3_PREFIX/AAAA-MM-DD_HHMM/`.
  La retención del bucket se define con una regla de ciclo de vida del proveedor.

**No** cubre: las fotos y documentos (use el versionado del bucket, paso 2.4) ni el `.env` (guárdelo en un gestor de
contraseñas). Sin el `.env` original (llaves de cifrado y frase de respaldo) los respaldos no sirven.

Respaldo manual y registro: `docker compose exec backup backup.sh` · `docker compose logs backup`.

### 5.2 Prueba de restauración (una vez al mes)

```bash
docker compose exec backup ls /backups                                   # elija una carpeta, p. ej. 2026-12-20_0230
docker compose exec backup restore.sh --test 2026-12-20_0230 motoria     # restaura en una base temporal y la borra
docker compose exec backup restore.sh --test 2026-12-20_0230 keycloak
```

Debe terminar con `prueba correcta: N tablas`. No toca las bases de producción. Para probar la copia del bucket:
`restore.sh --fetch <carpeta>` la descarga a `/backups/<carpeta>` y luego `--test` como arriba.

### 5.3 Restauración real

```bash
docker compose stop backend keycloak
docker compose exec backup restore.sh --apply 2026-12-20_0230 motoria
docker compose exec backup restore.sh --apply 2026-12-20_0230 keycloak   # solo si también hay que volver atrás Keycloak
docker compose start keycloak backend
```

`--apply` se niega a correr si hay conexiones abiertas a la base. Para restaurar en un servidor nuevo: siga la
sección 2 con el **mismo `.env`**, arranque solo `docker compose up -d postgres backup`, copie la carpeta del
respaldo a `BACKUP_DIR` (o use `--fetch`), restaure ambas bases y después `docker compose up -d`.

### Sin el contenedor de respaldos

Si prefiere el cron del servidor, quite el servicio `backup` y agregue en `crontab -e`:

```cron
30 2 * * * cd /opt/motoria/deploy/prod && docker compose run --rm --entrypoint backup.sh backup >> /var/log/motoria-backup.log 2>&1
```

## 6. Seguridad

Resumen de las defensas de esta configuración y de lo que el operador debe mantener.

### 6.1 Cabeceras del navegador (CSP y otras)

- El nginx de cada aplicación (portal y backoffice) pone en **todas** sus respuestas: `Content-Security-Policy`,
  `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`,
  `Permissions-Policy` y `Cross-Origin-Opener-Policy: same-origin` (`frontend/nginx/security-headers.inc.template`,
  incluido en cada `location`, porque nginx no hereda `add_header` de niveles superiores).
- La **CSP se genera al arrancar el contenedor** (`frontend/nginx/18-motoria-csp.envsh`) a partir de variables, sin
  reconstruir la imagen: `frame-ancestors 'none'`, `object-src 'none'`, `base-uri 'self'`, sin `unsafe-inline` ni
  `unsafe-eval` en scripts. Orígenes permitidos:
  - Keycloak: el de `VITE_OIDC_AUTHORITY` (fijado al construir).
  - Fotos y subidas: `MOTORIA_CSP_MEDIA_ORIGINS` o, si está vacía, los orígenes de `MOTORIA_MEDIA_PUBLIC_BASE_URL` y
    `MOTORIA_S3_PRESIGN_ENDPOINT` (o `MOTORIA_S3_ENDPOINT`).
  - Pagos (solo portal, `form-action`): `MOTORIA_CSP_PAYMENT_ORIGINS` o, si está vacía, las URLs de Secure
    Acceptance de CyberSource (pruebas y producción). La SPA del portal valida además cada destino de pago antes de
    usarlo (`frontend/packages/api/src/paymentDestinations.ts`), con una lista por finalidad fijada al construir la
    imagen: el formulario de la tarjeta usa esta **misma** variable (`VITE_PAYMENT_FORM_ORIGINS`), las páginas de
    cobro externas `MOTORIA_PAYMENT_CHECKOUT_ORIGINS` y los comprobantes alojados fuera del portal
    `MOTORIA_PAYMENT_DOCUMENT_ORIGINS` (vacías: solo el propio portal). Si cambia alguna, **reconstruya** la imagen
    del portal. Con un proveedor de redirección (p. ej. el enlace de pago y los comprobantes de OmniaBrain con
    `MOTORIA_OMNIABRAIN_ADAPTER=http`) hay que poner sus orígenes https en esas dos variables: sin ellos el portal no
    abre la página de cobro ni enlaza el comprobante.
  - MediaPipe (portal, fotos guiadas): su JavaScript, su WebAssembly y el modelo se sirven **desde el propio origen**
    (`/assets/mediapipe/...`), así que `script-src` es solo `'self' 'wasm-unsafe-eval'` (este último para compilar su
    WebAssembly) y no hay CDN de terceros. Si el build apunta `VITE_MEDIAPIPE_MODEL_URL` a un modelo externo, ponga en
    `MOTORIA_CSP_MEDIAPIPE_ORIGINS` la **ruta exacta** (p. ej. `https://storage.googleapis.com/mediapipe-models/`),
    que solo se agrega a `connect-src`. Vacía por defecto.
  - `MOTORIA_CSP_EXTRA_CONNECT`: orígenes extra para `connect-src` (por ejemplo un colector de errores).
- **Errores de la interfaz**: el portal y el backoffice envían sus errores (pantallas que fallan al pintarse, errores
  globales, promesas rechazadas y código que no se pudo descargar tras un despliegue) a `MOTORIA_ERROR_REPORT_URL`,
  por defecto `POST /api/client-errors` del backend. La petición va **sin token**; el navegador redacta antes de
  enviar tokens, correos, números largos (cédulas, teléfonos) y los parámetros de cualquier URL, y de la página solo
  manda la ruta sin identificadores (`frontend/packages/ui/src/errorReporting.ts`). El backend no guarda nada: escribe
  una línea `frontend.error` en su registro con `release` (`MOTORIA_VERSION`), `correlationId` (igual en todos los
  reportes de una visita) y `reportId`. Límites: cuerpo de 64 KB, tamaño máximo por campo, el límite general de
  peticiones por minuto y `MOTORIA_QUOTA_CLIENT_ERROR_REPORTS` por día y dirección (200). `MOTORIA_ERROR_REPORT_URL=off`
  lo apaga; sin la variable de build (`VITE_ERROR_REPORT_URL` vacía, como en desarrollo y en el demo) también queda
  apagado y los errores solo van a la consola. No hay alertas configuradas sobre esas líneas: quedan para el sistema
  de registros que use el despliegue.
  Los valores se validan (solo letras, dígitos y `: / . _ * @ -`): si alguno trae otra cosa (comillas, `;`, `,`),
  nginx no arranca.
- `Permissions-Policy`: portal `camera=(self), geolocation=(self)`, sin micrófono ni pagos; backoffice solo
  `microphone=(self)` (grabación de voz de los videos).
- Caddy agrega HSTS y quita `Server`/`X-Powered-By`; CSP, `X-Frame-Options`, etc. las pone **solo si la respuesta no
  las trae** (`?` en el Caddyfile), para no duplicar ni pisar las de nginx, el backend o Keycloak.
- Si cambia de proveedor S3, CDN o pasarela, actualice esas variables y `docker compose up -d portal backoffice`.
  Una violación de CSP se ve en la consola del navegador (`Refused to …`).

### 6.2 Proxy, IP del cliente y trazas

- Caddy es el único servicio con puertos publicados. nginx confía en `X-Forwarded-For` solo si viene de
  `MOTORIA_NGINX_TRUSTED_PROXIES` (redes internas de Docker); en el demo, sin proxy, usa la IP de la conexión
  (el cliente no puede falsear su IP con esa cabecera). El backend hace lo mismo con `MOTORIA_TRUSTED_PROXIES`.
- Caddy y nginx **eliminan `traceparent`, `tracestate` y `baggage`** de las peticiones (GHSA-ccrj-gw8r-854m): el
  backend no acepta contexto de trazas del cliente.
- `/api/q/*` responde 404 en Caddy y en nginx. Las métricas están en la **interfaz de administración** del backend
  (puerto 9000, `quarkus.management`), que no se publica ni se enruta; el healthcheck usa `127.0.0.1:9000/q/metrics`.
  En producción OpenAPI y Swagger UI están apagados. (Recomendado: agregar `quarkus-smallrye-health` para tener
  `/q/health/ready` en ese puerto.)
- Backoffice (`admin.DOMINIO`) y consola/realm `master` de Keycloak solo desde `BACKOFFICE_ALLOWED_CIDRS` y
  `KEYCLOAK_ADMIN_ALLOWED_CIDRS` (obligatorias; `check-env.sh` rechaza `0.0.0.0/0` y `::/0`).
- **API de backoffice y administración también en el dominio público:** en `https://DOMINIO` Caddy responde 403 a
  `/api/backoffice/*`, `/api/admin/*`, `/api/listings/*/publish` y `/api/listings/*/return-to-seller` (las únicas
  rutas de la API exclusivas de `BACKOFFICE`/`ADMIN` fuera de esos prefijos) salvo desde `BACKOFFICE_ALLOWED_CIDRS`.
  El backend exige además el rol y el OTP. Si agrega una ruta de API exclusiva del backoffice fuera de `/backoffice`
  o `/admin`, súmela al snippet `backoffice_api_only_from_office` del Caddyfile.
- **IP del cliente y balanceador (`TRUSTED_PROXIES`):** todas las restricciones por IP usan `client_ip`. Sin
  balanceador, deje `TRUSTED_PROXIES` vacía (por defecto): la IP es la de la conexión y un `X-Forwarded-For`
  inventado no sirve de nada. Si pone un balanceador o CDN delante de Caddy, liste **solo sus rangos** (separados por
  espacio, p. ej. `TRUSTED_PROXIES=10.0.5.0/24`): Caddy tomará la IP del cliente de `X-Forwarded-For` únicamente cuando
  la conexión venga de ellos (`trusted_proxies_strict`: se lee de derecha a izquierda). Sin esto, detrás de un
  balanceador todas las peticiones tendrían la IP del balanceador (o todas pasarían, si su rango estuviera permitido).
  `check-env.sh` rechaza `0.0.0.0/0`, `::/0` y `private_ranges`. Tras cambiarla: `docker compose up -d caddy`.
- Prueba rápida desde fuera de la oficina: `curl -s -o /dev/null -w '%{http_code}' https://DOMINIO/api/backoffice/listings`
  debe dar `403`, y `https://DOMINIO/api/catalog/makes`, `200`.

### 6.3 Identidad (Keycloak)

- Versión **26.7.2** o posterior (corrige CVE-2026-18963 en el restablecimiento de contraseña). El demo sigue en 26.0
  (sin datos reales); actualícelo cuando pueda descargar la imagen.
- **Segundo factor obligatorio** para `ADMIN`, `BACKOFFICE`, `BANK`, `NOTARY`, `STORE` (tiendas aliadas: pedidos,
  liquidaciones y datos de compradores) y `PARTNER` (talleres aliados: inspecciones y certificaciones): el flujo
  `motoria-browser` pide OTP (TOTP, 6 dígitos, 30 s) a quien tenga el rol `MFA_REQUIRED`, que esos seis roles
  heredan. Al asignar uno de esos roles, el usuario debe configurar su OTP en el siguiente ingreso. El demo no exige
  MFA. En un realm **ya importado** (cambios del JSON no se aplican solos) repita a mano en la consola: rol
  `MFA_REQUIRED` como compuesto de los seis roles (si ya lo tenía para los cuatro primeros, basta con *Realm roles* →
  `STORE` y `PARTNER` → *Associated roles* → agregar `MFA_REQUIRED`); copia del flujo *browser* con un subflujo
  condicional (*Condition - User Role* = `MFA_REQUIRED` + *OTP Form*) y *Bind flow* como flujo de navegador.
  Avise antes a las tiendas y talleres aliados: en su siguiente ingreso deberán configurar una app de OTP.
- Tokens con audiencia `motoria-backend` (mapper en ambos clientes) y el backend la exige
  (`quarkus.oidc.token.audience`). En un realm ya importado agregue el mapper *Audience* a los dos clientes
  **antes** de desplegar este backend, o todos los inicios de sesión fallarán con 401.
- Refresh tokens rotativos de un solo uso; URIs de retorno exactas.
- **Rol `SELLER` por defecto (decisión conservadora):** se pidió quitarlo de los roles por defecto y asignarlo al
  publicar el primer anuncio, pero el backend no tiene integración con la API de administración de Keycloak y 60
  permisos dependen de `SELLER`; quitarlo dejaría a los usuarios sin poder publicar. Se mantiene por defecto hasta
  implementar esa asignación. Los usuarios demo de vendedor y agencia ya tienen `SELLER`/`DEALER` explícitos.
- **Captcha en el registro (opcional):** Keycloak trae reCAPTCHA. Obtenga las llaves del sitio en Google (no hay
  llaves en el repositorio), y en la consola → *Authentication* → flujo *registration* → *reCAPTCHA* = Required →
  configure *Site key* y *Secret*. Agregue `https://www.google.com` y `https://www.gstatic.com` a la CSP de Keycloak
  si la personaliza.

### 6.4 Sesión en el navegador

- Los tokens OIDC se guardan en `sessionStorage` (se borran al cerrar la pestaña; no se comparten entre pestañas).
  La CSP sin scripts en línea reduce el riesgo de que un XSS los lea.
- Al cerrar sesión se **revocan** en Keycloak el access token y el refresh token (`revokeTokensOnSignout`).
- `returnTo` tras el inicio de sesión solo acepta rutas internas (rechaza `//`, `\` y caracteres de control).

### 6.5 Dependencias del frontend

- Versiones fijas (sin `^`) con las correcciones de seguridad: `react-router-dom` 7.18.8, `i18next` 26.7.2,
  `zod` 4.6.7 (`@hookform/resolvers` 5.9.2, `react-hook-form` 7.94.0). zod corre en modo `jitless` (sin `eval`,
  compatible con la CSP).
- MediaPipe (fotos guiadas): paquete npm `@mediapipe/tasks-vision` con versión fija (0.10.14, en el
  `package-lock.json` con su hash de integridad). El build del portal copia `vision_bundle.mjs` y `wasm/` a
  `/assets/mediapipe/tasks-vision-0.10.14/` (plugin en `apps/portal-cliente/vite.config.ts`). El modelo
  `efficientdet_lite0` (float16, v1, Apache-2.0) está en `apps/portal-cliente/public/assets/mediapipe/models/` y el
  build comprueba su SHA-256. Para actualizar MediaPipe: cambie la versión en `package.json` y la ruta por defecto en
  `src/config.ts` (el build falla si no coinciden).

### 6.6 Límites de peticiones y de tamaño

- Límite por minuto atómico en Redis (`SET NX EX` + `INCR`) y **cuotas diarias por usuario** en las acciones caras
  (respuesta 429 `DAILY_QUOTA_EXCEEDED`; 0 desactiva una cuota). Propiedades `motoria.rate-limit.daily.*` en
  `application.properties`:

  | Acción | Propiedad (`motoria.rate-limit.daily.…`) | Variable de entorno | Por día |
  | --- | --- | --- | --- |
  | Recomendación de precio (IA) | `pricing-recommendations` | `MOTORIA_QUOTA_PRICING_RECOMMENDATIONS` | 20 |
  | Consulta de personas al registro (backoffice) | `person-registry-lookups` | `MOTORIA_QUOTA_PERSON_REGISTRY_LOOKUPS` | 100 |
  | Consulta de vehículos al registro | `vehicle-registry-lookups` | `MOTORIA_QUOTA_VEHICLE_REGISTRY_LOOKUPS` | 30 |
  | Verificación de identidad | `identity-verifications` | `MOTORIA_QUOTA_IDENTITY_VERIFICATIONS` | 5 |
  | Preguntas en anuncios | `listing-questions` | `MOTORIA_QUOTA_LISTING_QUESTIONS` | 20 |
  | Solicitudes de crédito | `credit-applications` | `MOTORIA_QUOTA_CREDIT_APPLICATIONS` | 10 |
  | Sugerencias de texto del anuncio (IA) | `listing-copy-suggestions` | `MOTORIA_QUOTA_LISTING_COPY_SUGGESTIONS` | 20 |
  | Vista previa de la tarjeta TIVE (lectura IA) | `tive-previews` | `MOTORIA_QUOTA_TIVE_PREVIEWS` | 10 |
  | Vista previa del informe OBD (taller) | `obd-previews` | `MOTORIA_QUOTA_OBD_PREVIEWS` | 30 |

- El WhatsApp de vendedores que un comprador abre por día tiene su propio límite
  (`motoria.listing.whatsapp.daily-limit-per-user`, 30; 429 `LISTING_WHATSAPP_LIMIT`). Si Redis no responde, el
  enlace no se entrega (503 `LISTING_WHATSAPP_LIMIT_UNAVAILABLE`).
- Cuerpo máximo: 2 MB por defecto; webhooks 64 KB (se rechazan por `Content-Length` antes de leerlos); subidas con
  límites propios (videos 20 MB, grabaciones 11 MB, tarjeta TIVE 12 MB, OBD 8 MB, logos y fotos de tienda 9 MB,
  importación del catálogo 3 MB). Respuesta 413 `MEDIA_TOO_LARGE`.
- **Límite por IP en el borde:** la imagen oficial de Caddy no incluye `rate_limit`. Configúrelo en el balanceador o
  firewall del proveedor (p. ej. Cloudflare *Rate limiting rules*, o `limit_req` si pone un nginx delante): sugerido
  300 peticiones/minuto por IP a `/api/*` y 20/minuto a `id.DOMINIO/realms/motoria/login-actions/*`.

### 6.7 Auditoría

- Toda acción sensible (pagos y reembolsos, backoffice, comisiones, notarios, banca, crédito y administración) deja una
  fila en `audit.audit_log`: fecha, usuario (id de Keycloak), roles, acción, ids de los recursos, IP, resultado y
  código de error. No guarda otros datos de la petición.
- El resultado es el real: dentro de una transacción la fila se escribe al terminar (`OK` solo si confirmó; si se
  revirtió, `FAIL` con el código del error o `ROLLBACK`). Fuera de una transacción se escribe de inmediato.
- La tabla es **solo de agregar**: un disparador rechaza `UPDATE`, `DELETE` y `TRUNCATE`. El backoffice la muestra en
  *Configuración → Auditoría* (solo `ADMIN`, `GET /admin/audit-log`).
- Retención: la tabla crece; para archivar, exporte por fechas (`COPY … TO`) con el superusuario y, si de verdad hay
  que recortar, desactive el disparador en una ventana controlada y deje constancia.

### 6.8 Almacenamiento S3

- Cifrado en reposo SSE-S3 (`MOTORIA_S3_SSE=AES256`, activo por defecto en producción) en las subidas del backend y en
  las URL firmadas para el navegador (que envía la cabecera `x-amz-server-side-encryption`; las reglas CORS de
  `s3/cors.template.json` ya permiten cualquier cabecera). Déjelo vacío solo si el proveedor no soporta SSE-S3
  (el demo con SeaweedFS lo deja vacío: acepta la cabecera pero no cifra).

### 6.9 Respaldos

- Cifrar y luego autenticar (`backup/crypto.sh`): AES-256-CBC con PBKDF2 (200 000 iteraciones) y HMAC-SHA256 del
  archivo cifrado con otra llave derivada de la misma frase. Cada `*.enc` va con su `*.enc.mac`.
- `restore.sh` comprueba la HMAC **antes** de descifrar: un respaldo alterado o la frase equivocada se rechazan.
  Respaldos anteriores a este cambio (sin `.mac` o sin cifrar) solo con `BACKUP_ALLOW_LEGACY=1`.
- Prueba sin base de datos: `sh backup/test-crypto.sh`.

### 6.10 Imágenes

- Todas las imágenes de terceros tienen versión exacta: `postgres:16.16-alpine`, `redis:7.4.12-alpine`,
  `rabbitmq:3.13.7-alpine`, `keycloak/keycloak:26.7.2`, `caddy:2.11.9-alpine@sha256:003a9780…` (fijada por digest; 2.11.5 o posterior: las anteriores
  tienen vulnerabilidades conocidas), `nginxinc/nginx-unprivileged:1.27.5-alpine` y `eclipse-temurin` en los
  Dockerfile.
- **Sin root en los contenedores propios:** el portal y el backoffice usan `nginxinc/nginx-unprivileged` (usuario
  nginx, uid 101, puerto interno 8080); el backend ya corre sin root; el de respaldos, como postgres (uid 70).
  Postgres, Redis, RabbitMQ y Keycloak bajan de privilegios por su cuenta; Caddy corre como root dentro de su
  contenedor para abrir 80/443 (con `no-new-privileges`).
- Para fijarlas además por **digest** (inmutable): `docker pull caddy:2.11.9-alpine` y
  `docker inspect --format '{{index .RepoDigests 0}}' caddy:2.11.9-alpine`, y use `caddy:2.11.9-alpine@sha256:…`
  en el compose. Repita al actualizar.
- **RabbitMQ:** se queda en 3.13.7 (última 3.13, sin soporte comunitario). Para pasar a 4.x (LTS) sobre el volumen
  existente: `docker compose exec rabbitmq rabbitmqctl enable_feature_flag all`, respaldo del volumen, cambio de
  imagen a la 4.x vigente y prueba de las colas del backend. No requiere cambios de configuración de Motoria.

### 6.11 Firma digital y simuladores

- El adaptador falso de firma digital de notarios solo arranca en desarrollo, pruebas o con el perfil `demo`; en
  producción el backend no arranca si está configurado.

### 6.12 Backend

- CORS solo para `https://DOMINIO` y `https://admin.DOMINIO`, sin credenciales (los tokens van en `Authorization`).
- **Rutas con `;` (parámetros de matriz):** se rechazan con 400 en Caddy, en el nginx de cada SPA y en el backend
  (`MatrixParameterFilter`). Sin eso, `/api/backoffice;x/...` llegaba al backoffice saltándose la lista de IP de
  `BACKOFFICE_ALLOWED_CIDRS` (el rol y el OTP seguían exigiéndose). Si agrega otro proxy delante, repita la regla.
- **`/api/internal/*`** (worker de video) no se publica: Caddy y nginx responden 404; el worker usa la red interna.
- **Fotos de cotización de servicios sin metadatos:** desde esta versión se guardan recodificadas (sin EXIF ni GPS).
  Las que ya estaban subidas se limpian una vez, con un usuario `ADMIN` desde una IP permitida, repitiendo hasta que
  `remaining` sea 0: `curl -X POST -H "Authorization: Bearer $TOKEN" "https://admin.DOMINIO/api/backoffice/media/service-photos/sanitize?limit=100"`.
  Es idempotente. Si `remaining` no baja de un número, son fotos que no se pudieron leer (`failed`): revise el log
  del backend (`could not be re-encoded`).
- **Correo del perfil:** solo se guarda el del token si viene verificado (`email_verified=true`). No hay índice único
  sobre el correo de `usr.user_profile` (ver el informe de auditoría, P2): la búsqueda por correo ignora las
  direcciones repetidas.
- `quarkus-smallrye-jwt` quedó solo para pruebas; la validación de tokens es la de OIDC.

### 6.13 Lista de verificación

- [ ] Cortafuegos con solo 22, 80 y 443 abiertos (`ufw status`). Ningún servicio salvo Caddy con `ports:`.
- [ ] SSH solo con llave, sin contraseña ni root; `fail2ban` activo; `unattended-upgrades` activo.
- [ ] `.env` con permisos 600, fuera de git (`.gitignore`), copia en un gestor de contraseñas. Ningún `CHANGE_ME`.
- [ ] Llaves distintas a las del demo y a las de cualquier otro ambiente.
- [ ] Usuario temporal de Keycloak borrado; administradores con OTP; consola restringida por IP
      (`KEYCLOAK_ADMIN_ALLOWED_CIDRS`).
- [ ] Personal con `BACKOFFICE`/`ADMIN`/`BANK`/`NOTARY`/`STORE`/`PARTNER` con OTP configurado. Backoffice
      restringido por IP (`BACKOFFICE_ALLOWED_CIDRS`, obligatoria), también su API en el dominio público (6.2).
- [ ] Cabeceras: `curl -sI https://DOMINIO | grep -iE 'content-security|x-frame|permissions'` muestra la CSP con
      `frame-ancestors 'none'`, `X-Frame-Options: DENY` y `Permissions-Policy`.
- [ ] Límite por IP en el balanceador o firewall (6.6) y alertas sobre 429 del backend.
- [ ] `MOTORIA_PAYMENT_PROVIDER` distinto de `sandbox`; `MOTORIA_MAILER_MOCK=false`.
- [ ] `MOTORIA_OMNIABRAIN_ADAPTER` distinto de `simulator`; con `http`, claves de firma propias de este ambiente.
- [ ] Bucket privado sin acceso público; llaves S3 limitadas a sus buckets; versionado activo.
- [ ] Respaldos cifrados y copiados fuera del servidor; prueba de restauración mensual anotada.
- [ ] Rutas internas de Quarkus cerradas (`/api/q/*` responde 404; el puerto 9000 no se publica).
- [ ] Monitoreo externo de disponibilidad (por ejemplo UptimeRobot o Better Stack) sobre `https://DOMINIO` y
      `https://DOMINIO/api/catalog/makes`, con aviso por correo o WhatsApp.
- [ ] Actualizaciones mensuales de imágenes base y del sistema operativo.
- [ ] Registro: la casilla de Términos y Política de privacidad aparece y es obligatoria; una cuenta nueva ve
  «Otorgado» en `/consents` (sección 4.3). «¿Olvidó su contraseña?» entrega el correo y el enlace funciona (4.4).

### Datos personales (Ley 8968 y PRODHAB)

Motoria trata datos personales (cédulas, documentos de identidad, teléfonos, correos y, en el bucket privado, imágenes
de documentos). Antes de abrir al público, con su asesor legal:

- Defina **dónde quedan los datos**: país del VPS, del bucket S3 y de los respaldos. Si están fuera de Costa Rica,
  indíquelo en la política de privacidad y en el consentimiento informado, y firme acuerdos de tratamiento de datos
  (DPA) con cada proveedor (VPS, S3, SMTP, IA, Credid).
- Verifique si la base debe **inscribirse ante la PRODHAB** y cumpla los derechos de acceso, rectificación y
  supresión (el backend ya registra la versión del consentimiento).
- Mantenga el cifrado de cédulas (`MOTORIA_USER_CRYPTO_KEY`) y el cifrado de respaldos; limite quién tiene acceso al
  servidor y a la consola de Keycloak, y conserve los registros de acceso.

Esta nota es orientativa y no sustituye asesoría legal.

## 7. Costo mensual estimado

> **Estimación** en dólares, con precios públicos de proveedores a finales de 2026. Varía según proveedor, región,
> tipo de cambio y volumen. Confírmela con cotizaciones antes de presupuestar.

| Concepto | Rango estimado (US$/mes) |
| --- | --- |
| VPS 4 vCPU / 8 GB / 80 GB (Hetzner en el extremo bajo; DigitalOcean, Vultr, Linode, Lightsail en el alto) | 15 – 50 |
| Instantáneas o respaldo del proveedor del VPS (opcional, ~20 % del VPS) | 3 – 10 |
| Almacenamiento S3 de fotos y documentos (hasta ~100 GB) | 1 – 10 |
| Bucket de respaldos | 1 – 3 |
| SMTP transaccional (hasta ~50 000 correos) | 0 – 20 |
| Dominio `.cr` prorrateado | 2 – 4 |
| **Total de infraestructura** | **≈ 22 – 97** |

No incluye costos variables por uso: consultas a Credid, tokens del proveedor de IA, comisiones de la pasarela de
pago, mensajes de WhatsApp Business ni publicidad. Un proveedor de VPS en Costa Rica (útil si se decide mantener los
datos en el país) suele costar más que los internacionales.

## 8. Problemas comunes

| Síntoma | Causa probable |
| --- | --- |
| Caddy no obtiene certificados | Los registros DNS aún no apuntan al servidor o el puerto 80 está cerrado. `docker compose logs caddy` |
| El backend reinicia en bucle con "sandbox payment provider is not allowed" | `MOTORIA_PAYMENT_PROVIDER=sandbox`: use `none` |
| El portal dice que no puede iniciar sesión / "Invalid redirect uri" | Las imágenes del portal se construyeron con otro dominio: `docker compose build portal backoffice` |
| 401 en todas las llamadas a la API | El emisor del token no coincide: revise `MOTORIA_DOMAIN` y que Keycloak responda en `https://id.DOMINIO` |
| Las fotos no suben (error CORS en el navegador) | Falta la regla CORS del bucket (paso 2.4) |
| Keycloak no envía el correo de verificación | SMTP mal configurado: *Realm settings → Email → Test connection* |
| Cambié una contraseña de base de datos en `.env` y el servicio no conecta | `postgres/init` solo corre la primera vez: `docker compose exec postgres psql -U postgres -c "ALTER ROLE motoria PASSWORD '...'"` |

## 9. Supuestos de esta configuración

- Un solo servidor, sin alta disponibilidad: si el VPS cae, Motoria cae. Los respaldos externos permiten
  reconstruirlo en otro servidor en menos de una hora.
- El almacenamiento de objetos es externo; no hay MinIO ni SeaweedFS en producción.
- Keycloak corre con `start` (se autoconfigura al arrancar, unos segundos más). Una imagen optimizada
  (`kc.sh build` + `start --optimized`) es una mejora posible.
- Sin trazas OpenTelemetry ni métricas expuestas. Se pueden activar con un colector propio.
- El clasificador de fotos (`ml/photo-classifier`) y el servicio de visión de inspecciones se configuran como
  servicios HTTP externos cuando existan (`*_PROVIDER=http`).
