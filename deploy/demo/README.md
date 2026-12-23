# Motoria: demo local con Docker

Levanta Motoria completo en tu máquina, con datos de ejemplo, en un solo comando.

> **SOLO PARA DEMOSTRACIÓN.** Las contraseñas están en este archivo, Keycloak corre en modo
> desarrollo, no hay TLS y los pagos son simulados. No uses esta configuración en un servidor
> público ni con datos reales.

## Requisitos

- Docker Desktop (o Docker Engine con el plugin Compose v2), con unos **6 GB de RAM** asignados.
- Unos 4 GB de disco libre para las imágenes.
- Los puertos 5173, 5174, 8080, 8180 y 9000 libres. Todos se publican solo en `127.0.0.1`.

## Arranque

```bash
cd deploy/demo
docker compose up --build
```

La primera vez tarda varios minutos: compila el backend con Maven y los dos frontends con npm
dentro de Docker. Las siguientes veces arranca en menos de un minuto.

El demo está listo cuando el servicio `seed` termina con `exited with code 0`. En ese momento
el backend ya está sano y los anuncios de ejemplo están cargados.

| Qué | URL | Credenciales |
| --- | --- | --- |
| Portal del cliente | http://localhost:5173 | usuarios de abajo |
| Backoffice | http://localhost:5174 | usuarios de abajo |
| API (backend) | http://localhost:8080 (o `/api` desde los portales) | — |
| Consola de Keycloak | http://localhost:8180 | `admin` / `admin-demo` |
| Almacenamiento S3 (SeaweedFS) | http://localhost:9000 | `motoria` / `motoria-demo-s3` |

### Usuarios de prueba

Todos usan la contraseña **`Demo2026!`**.

| Usuario | Roles | Para qué |
| --- | --- | --- |
| `vendedor@motoria.demo` | SELLER, BUYER | Publicar, ver "Mis anuncios", pedir y pagar informes |
| `comprador@motoria.demo` | BUYER | Buscar, guardar, contactar |
| `backoffice@motoria.demo` | BACKOFFICE | Revisar solicitudes, anuncios, inspecciones |
| `admin@motoria.demo` | ADMIN, BACKOFFICE | Todo lo anterior más reembolsar cobros |
| `banco@motoria.demo` | BANK | Portal del banco (Banco Aurora, ficticio): condiciones de crédito y solicitudes de precalificación |
| `taller@motoria.demo` | PARTNER | Portal del taller aliado (Taller Demo Motoria, ficticio): una inspección del Honda Civic 2013 ya en captura para **Importar reporte del escáner** |

También puedes crear una cuenta nueva desde "Registrarse" en la pantalla de inicio de sesión.
El botón **Crear cuenta** del portal abre directamente ese formulario de registro (con Keycloak 26.0 usa el
endpoint de registro del realm; desde 26.1 usa el parámetro estándar `prompt=create`).

**Términos y Política de privacidad:** el formulario de registro trae una casilla obligatoria. Al aceptarla, Keycloak
guarda la fecha y el portal muestra «Otorgado» en *Mi cuenta → Consentimientos* (el consentimiento de tratamiento de
datos, con esa fecha). Los usuarios de prueba de la tabla no pasaron por el registro: en ellos sigue «No otorgado»
hasta que lo otorguen ahí mismo. Detalle y pasos para un realm ya creado: `deploy/prod/README.md`, sección 4.3.

**Recuperar contraseña:** «¿Olvidó su contraseña?» está encendido. La demo no envía correos de verdad: el servicio
`mail` (un buzón mínimo, `mail/buzon.sh`) los recibe y los escribe en su log con el enlace listo para copiar:

```bash
docker compose logs mail        # busque la línea que empieza con ENLACE:
```

Abra ese enlace en el mismo navegador (vence en 5 minutos y sirve una sola vez) y escriba la contraseña nueva. En
producción el correo sale por el SMTP configurado por variables de entorno (`deploy/prod`).

**Si la demo ya estaba levantada antes de este cambio**, Keycloak conserva el realm anterior (sin casilla y sin
recuperar contraseña) mientras no se recree su contenedor. Para tomar el realm nuevo:
`docker compose up -d --force-recreate keycloak mail` (Keycloak del demo no guarda nada fuera del contenedor: vuelve
a importar el realm y los usuarios de prueba; las cuentas que usted haya registrado a mano se pierden).

Las cuentas nuevas reciben los roles BUYER y SELLER.


### Sin compilar: con las imágenes listas

Si recibió `motoria-demo-imagenes.tar.gz` (backend, portal y backoffice ya construidos), no hace falta Maven ni npm:

```bash
docker load -i motoria-demo-imagenes.tar.gz
cd deploy/demo
docker compose up --no-build
```

Las demás imágenes (PostgreSQL, Redis, RabbitMQ, Keycloak, SeaweedFS) se descargan de Docker Hub la primera vez.

### Volver a empezar con datos limpios

```bash
docker compose down -v
docker compose up --no-build
```

## Recorrido sugerido (10 minutos)

1. **Portada** (http://localhost:5173). Hay 26 anuncios publicados con fotos reales, con distintos
   niveles de certificación.
2. **Búsqueda.** Filtra por marca, precio o certificación y abre un anuncio. El detalle muestra
   la galería, los datos del registro, la certificación y el **precio justo** (rango de referencia).
3. **Inicia sesión** como `vendedor@motoria.demo`. En **Mis anuncios** aparecen sus 4 anuncios.
4. **Vender.** Registra un vehículo nuevo y elige que *Motoria obtenga el informe registral*
   (₡7 900). La solicitud queda *pendiente de pago*.
5. **Pagar.** En la pantalla del cobro, pulsa **"Pagar (simulado)"**. El cobro pasa a *Pagado*
   y la solicitud sigue su curso.
6. **Backoffice** (http://localhost:5174). Usa otra ventana privada o **otro navegador**, porque
   Keycloak recuerda la sesión del portal. Entra como `admin@motoria.demo`: en **Cobros** aparece
   el pago y puedes **reembolsarlo** indicando un motivo. En **Solicitudes de informe** está la
   solicitud del paso 4.

### Detalles a tener en cuenta

- **La sesión vive en memoria** (no en `localStorage`, por seguridad). Si recargas la página
  (F5) o escribes una URL a mano, tendrás que volver a iniciar sesión. Navega con los enlaces.
- La **certificación remota** exige las 14 fotos del protocolo, y la **inspección con aliado**
  necesita un taller aliado registrado. Para ver un pago de punta a punta, el informe registral
  es el camino más corto.
- El precio justo se guarda en caché 10 minutos por anuncio.

## Videos para redes (opcional)

El generador de videos va aparte porque su imagen pesa unos 4 GB (navegador, ffmpeg y voces). Para usarlo:

```bash
docker compose --profile videos up --no-build
```

En el backoffice, **Videos para redes**: cree un video, grabe cada escena con su voz (o use la voz generada), pulse
**Generar video** y descárguelo para TikTok, Reels o Shorts. También puede generarlo una vez y luego **grabar su voz
encima** del video en una sola toma. El navegador pedirá permiso para el micrófono.

## Qué es real y qué es simulado

| Componente | En el demo |
| --- | --- |
| Backend Quarkus, PostgreSQL, Redis, RabbitMQ, Keycloak (OIDC + PKCE), S3 | **Reales** (contenedores) |
| Migraciones Flyway, catálogo de marcas y modelos | **Reales** |
| Pasarela de pago | **Sandbox**: el botón "Pagar (simulado)" confirma el cobro con un webhook firmado. Solo se activa con el perfil `demo`. |
| Registro Nacional, verificación de identidad, notarios, IA (descripciones, clasificador de fotos) | **Stubs**: respuestas fijas de prueba |
| Correo y notificaciones | No se envían |

## Reiniciar o apagar

```bash
docker compose down        # apaga y conserva los datos
```

```bash
docker compose down -v     # apaga y BORRA todo (base de datos, fotos, secretos)
```

Para recargar los datos de ejemplo sin borrar lo demás (es idempotente):

```bash
docker compose run --rm seed
```

## Cómo está armado

- `docker-compose.yml`: todos los servicios. Al arrancar, `secrets` genera claves aleatorias
  (hash de identidad, cifrado de datos personales, secreto del sandbox de pagos) en un volumen
  que solo lee el backend.
- `keycloak/motoria-realm.json`: el realm `motoria`, con roles, clientes (backend confidencial;
  portales públicos con PKCE S256) y usuarios de prueba.
- `keycloak/themes/motoria`: tema de Keycloak con la marca (páginas de ingreso y registro en `login/`, correos en
  `email/`). `mail/buzon.sh`: el buzón de correo del demo.
- `s3/s3.json`: identidades de SeaweedFS. El bucket `motoria-public` admite lectura anónima y
  `motoria-private` no. Las fotos privadas se sirven con URLs prefirmadas.
- `seed/seed.sql` y `seed/photos/`: perfiles, 26 vehículos con anuncios, fotos y precios de referencia.
- Los portales (nginx) envían `/api/` al backend: mismo origen, sin CORS.
- `frontend/e2e/`: pruebas de punta a punta (Playwright) que recorren este demo ya levantado; cómo correrlas y qué
  dejan en los datos: `frontend/e2e/README.md`.
- El emisor de los tokens es `http://localhost:8180/realms/motoria` tanto para el navegador como
  para el backend. El backend descarga las claves por la red interna (`keycloak:8180`).

Se usa **SeaweedFS** en lugar de MinIO porque las imágenes de MinIO ya no se publican en Docker Hub.
El backend habla con cualquier S3 compatible.

### Problemas frecuentes

- **El backend no arranca y se reinicia**: casi siempre es falta de memoria. Sube la RAM de Docker Desktop.
- **"Puerto ocupado"**: otro servicio usa 5173, 8080, etc. Detenlo o cambia el puerto de la
  izquierda en `ports:`. Si cambias 8180 o 9000, cambia también `KC_HOSTNAME`, `QUARKUS_OIDC_TOKEN_ISSUER`,
  `VITE_OIDC_AUTHORITY`, `MOTORIA_S3_PRESIGN_ENDPOINT`, `MOTORIA_MEDIA_PUBLIC_BASE_URL` y las URLs del seed.
- **Las fotos no cargan**: revisa que `s3-init` haya terminado con código 0 (`docker compose logs s3-init`).
- **Detrás de un proxy corporativo**, la compilación con Maven o npm puede fallar por certificados.
  Compila fuera de Docker (`mvn package`, `npm run build`) o agrega el certificado de tu proxy a la imagen de compilación.

## Créditos de las fotos

Las 26 fotos de `seed/photos/` vienen de [Open Images](https://storage.googleapis.com/openimages/web/index.html)
y tienen licencia **CC BY 2.0**. Los autores y las URLs originales están en `seed/photos/ATTRIBUTION.csv`.
Las placas y las caras visibles se difuminaron.

## Logos de las marcas

Los logos de `seed/logos/` (Toyota, Hyundai, Nissan, Kia, Suzuki, Mitsubishi, Honda, Chevrolet, Mazda, Ford,
Volkswagen, BMW, Mercedes-Benz, Jeep, Land Rover, Subaru, Isuzu, Lexus, Audi y Peugeot) son los archivos SVG
originales de Wikimedia Commons, sin cambios, cuya página indica dominio público (PD-textlogo, o PD-shape en Land
Rover; Jeep además CC0). Siguen siendo marcas registradas de sus dueños: se usan solo para identificar los vehículos,
sin alianza ni respaldo, y el portal lo dice en el pie de página. El detalle (página de Commons, licencia y autor) está
en `seed/logos/ATTRIBUTION.csv`. `s3-init` los sube a `motoria-public/demo/logos/` y el seed los asigna a cada marca
solo si un ADMIN nunca tocó ese logo. Las 20 marcas tienen logo; una marca sin logo se muestra con su nombre.
Desde el backoffice (Catálogo de vehículos, columna «Logo») un ADMIN puede reemplazar, quitar o retirar cualquiera.

## Grabar el video del recorrido

`video/recorrido.cjs` recorre todo el portal y el backoffice con Playwright, con subtítulos, en 11
capítulos (unos 9 minutos):

1. Buscar sin cuenta: portada, filtros, orden, comparador, ficha del anuncio e idiomas.
2. Cuenta del vendedor: perfil con cédula, identidad, consentimientos y "Mis anuncios".
3. Vender: el asistente completo (datos, título con IA, equipamiento, venta, 14 fotos, consulta registral, envío a revisión).
4. Backoffice: publicar el anuncio, crear un punto seguro, cargar un precio de referencia y datos de consumo.
5. El vendedor pide y paga (simulado) la certificación.
6. Backoffice: el analista revisa la inspección y otorga el nivel.
7. Comprador: asistente de compra, precio justo, informe de inspección y solicitud de cita.
8. Backoffice: confirmar la cita.
9. El vendedor ve la cita confirmada y sus traspasos.
10. Comprador: verificación de identidad, solicitud de aliado (taller) y vista de notaría.
11. Backoffice: aprobar identidad y aliado, cobros, consulta de personas y el resto de los módulos.

El guion crea datos (placa, anuncio, cita, aliado), así que necesita el demo **recién reiniciado**:

```bash
docker compose down -v && docker compose up -d
# esperar a que el servicio seed termine (docker compose ps -a)
npm i -D playwright && npx playwright install chromium
node video/recorrido.cjs            # salida en video/video-out/
```

Deja un `.webm` por capítulo en `video-out/raw/NN/` y, si `ffmpeg` está instalado, el MP4 unido en
`video-out/motoria-recorrido.mp4`. Los pasos que fallen quedan en `video-out/problems.txt` con una captura.
Para regrabar desde un capítulo: `node video/recorrido.cjs video/video-out 7` (usa `video-out/state.json`).

Notas:

- Las fotos de las tomas se derivan de `seed/photos/` (espejadas y recortadas). Si se suben las mismas
  fotos de otros anuncios, el detector de fotos reutilizadas las marca, y así debe ser.
- Las imágenes de cédula y la selfie del capítulo 10 son **ficticias** ("DEMO, no es un documento
  oficial"). Las genera `video/assets.cjs`.
- Para que la consulta registral diga "Usted es el propietario registral", el vendedor guarda la cédula
  `100000001` en su perfil, que es la que devuelve el registro simulado (ver `docker-compose.yml`).
