# Motoria: cómo descargar y correr el demo

## Qué recibe

| Archivo | Qué es |
| --- | --- |
| `motorai-catalogo-codigo.zip` | Código fuente completo (backend, portal, backoffice, demo, especificaciones) |
| `motoria-demo-imagenes.tar.gz` | Backend, portal y backoffice ya construidos (unos 170 MB, un solo archivo), para no compilar nada |
| `motoria-generador-videos-imagen.tar.gz` | Opcional: el generador de videos para redes ya construido (grande) |
| `catalogo-vehiculos.bundle` | La rama `feat/catalogo-vehiculos` con su historia de git |
| `motoria-demo-completo.mp4` | Recorrido en video de 21 capítulos (17 min; no incluye lo de videos para redes) |
| `motoria-videos-redes.zip` | Avatares, videos de muestra con voz, portadas, textos y capturas del backoffice |
| `Motoria_analisis_de_competencia_y_plan_de_inversion_v3.docx` | Análisis de competencia y plan de inversión |

## Requisitos

- Docker Desktop con unos 6 GB de RAM asignados (Settings → Resources).
- Libres los puertos 5173, 5174, 8080, 8180 y 9000.

## Opción A (recomendada): con las imágenes listas, sin compilar

En PowerShell o en la terminal, desde la carpeta donde descargó los archivos:

```bash
docker load -i motoria-demo-imagenes.tar.gz
```

Descomprima `motorai-catalogo-codigo.zip` en una carpeta, por ejemplo `D:\motor.ai\motorai-catalogo`, y luego:

```bash
cd D:\motor.ai\motorai-catalogo\deploy\demo
docker compose up -d --no-build
```

## Opción B: compilando desde el código (sin descargar imágenes)

Docker compila el backend (Maven) y el portal y el backoffice (npm) desde el código del zip. Desde PowerShell:

```bash
cd D:\motor.ai\motorai-catalogo\deploy\demo
```

Si ya había intentado levantar el demo antes, empiece limpio (borra los datos del demo):

```bash
docker compose down -v
```

Compile las tres imágenes (la primera vez tarda de 5 a 15 minutos; necesita internet):

```bash
docker compose build backend portal backoffice
```

Levante todo en segundo plano:

```bash
docker compose up -d --no-build
```

Revise el estado (en 1 o 2 minutos):

```bash
docker compose ps -a
```

Debe ver `postgres`, `redis`, `rabbitmq`, `s3`, `keycloak` y `backend` como `healthy`; `portal` y `backoffice` como `Up`; y `secrets`, `s3-init` y `seed` como `Exited (0)`. Si algún servicio se reinicia al principio es normal: Docker lo vuelve a arrancar solo hasta que sus dependencias están listas.

## Videos para redes (opcional)

Si también descargó el generador, viene en 4 partes (`.parte0` a `.parte3`). Únalas primero.
En Windows (cmd, no PowerShell):

```
copy /b motoria-generador-videos-imagen.tar.gz.parte0+motoria-generador-videos-imagen.tar.gz.parte1+motoria-generador-videos-imagen.tar.gz.parte2+motoria-generador-videos-imagen.tar.gz.parte3 motoria-generador-videos-imagen.tar.gz
```

En Mac o Linux: `cat motoria-generador-videos-imagen.tar.gz.parte* > motoria-generador-videos-imagen.tar.gz`

Luego:

```bash
docker load -i motoria-generador-videos-imagen.tar.gz
docker compose --profile videos up --no-build
```

Sin descargarlo, puede construirlo (necesita internet, tarda unos minutos):

```bash
docker compose --profile videos up --build video-worker
```

En el backoffice (`backoffice@motoria.demo`) → **Videos para redes**:

1. **Nuevo video**: "Carro de la semana" (pegue el id de un anuncio publicado, se ve en la dirección del anuncio en el
   portal) o "Consejos de compra"; avatar Fundador o Mora; voz "Mi voz" o "Voz generada".
2. **Con su voz, escena por escena**: pulse **Grabar** en cada escena y lea el texto tras el 3-2-1. Sus pausas se
   respetan. Luego **Generar video**.
3. **O con su voz encima**: genere el video una vez y en **Poner su voz encima del video** pulse **Grabar encima**: el
   video corre sin sonido con el texto al lado y usted habla de corrido.
4. **Descargar MP4** y súbalo a TikTok, Reels de Instagram y Facebook o Shorts de YouTube, con el texto sugerido de cada
   red (botón **Copiar**).

El navegador pedirá permiso para el micrófono (en `localhost` lo permite sin HTTPS).

## Cuándo está listo

Cuando `docker compose ps -a` muestre `seed` como `Exited (0)`. Entonces abra:

- Portal: http://localhost:5173
- Backoffice: http://localhost:5174 (en otro navegador o ventana privada)

Usuarios (contraseña `Demo2026!` para todos):

| Usuario | Para qué |
| --- | --- |
| `comprador@motoria.demo` | Buscar, guardar favoritos y alertas, simular crédito |
| `vendedor@motoria.demo` | Publicar y administrar anuncios; tiene identidad verificada, así que también puede pedir precalificación de crédito |
| `banco@motoria.demo` | Portal del banco (Banco Aurora, ficticio) |
| `backoffice@motoria.demo` | Revisión y operación |
| `admin@motoria.demo` | Todo, incluidos bancos y condiciones de crédito |
| `agencia@motoria.demo` | Cuenta de agencia: puede marcar sus anuncios como **Nuevo** o **Usado** (para publicar debe verificar su identidad, como cualquier vendedor) |
| `taller@motoria.demo` | Taller aliado ficticio (rol PARTNER): inspección en taller del Honda Civic 2013 lista para importar el reporte del escáner |
| `llantera@motoria.demo` | Tienda ficticia de llantas y accesorios (rol STORE): catálogo, ofertas y pedidos en el **Panel de la tienda** |
| `accesorios@motoria.demo` | Segunda tienda ficticia de accesorios (rol STORE) |
| `notario@motoria.demo` | Notaría ficticia: expedientes de traspaso, plantillas, borrador, aceptación y firma con OTP |

## Su propio administrador (opcional)

El repositorio no trae cuentas con correos reales. Si quiere entrar al backoffice con su correo, con el demo arriba
cree un usuario con los roles `ADMIN` y `BACKOFFICE`. La clave queda como **temporal**: Keycloak le pedirá cambiarla
la primera vez que inicie sesión. En PowerShell, desde `deploy\demo`:

```powershell
.\crear-admin.ps1 -Correo usted@su-empresa.com                 # le pide la clave sin mostrarla
.\crear-admin.ps1 -Correo usted@su-empresa.com -Clave 'Clave-Temporal-2026'
.\crear-admin.ps1 -Correo usted@su-empresa.com -Borrar         # lo borra
```

Si Windows no deja correr el script, ábralo solo para esta sesión con
`powershell -ExecutionPolicy Bypass -File .\crear-admin.ps1 -Correo usted@su-empresa.com`. En Linux, macOS o Git
Bash: `./crear-admin.sh usted@su-empresa.com` y `./crear-admin.sh --borrar usted@su-empresa.com`.

El usuario vive solo en el Keycloak de su equipo: `docker compose down -v` lo borra junto con los demás datos del
demo (vuelva a crearlo después). Si había importado el realm de una versión anterior que traía un administrador con
correo real, ese usuario sigue en su Keycloak hasta que lo borre con `-Borrar` o haga `docker compose down -v`.

## Para probar el estudio crediticio

1. Sin iniciar sesión, abra un anuncio (por ejemplo el Jeep Wrangler 2016) y pulse **Calcular cuota**: verá la **Comparativa de financiamientos** y una tarjeta por banco con su tabla de amortización.
2. Para ver la capacidad y pedir una precalificación use `vendedor@motoria.demo`, que ya tiene la identidad verificada (también compra). En **Mi cuenta → Consentimientos** otorgue **Envío a entidades financieras** y complete **Perfil financiero**. Vuelva al simulador: cada banco dirá si le alcanza, y podrá pulsar **Solicitar precalificación** (por ejemplo con el Banco Aurora en colones y ₡12 000 000 de prima).
3. Entre como `banco@motoria.demo` (en otra ventana privada) → **Portal del banco**: abra la solicitud, vea el presupuesto y pulse **Preaprobar**. El vendedor-comprador recibe el aviso en la campana.
4. En el backoffice, como `admin@motoria.demo`: **Bancos y crédito** (bancos, operadores y condiciones) y **Solicitudes de crédito**.

## Volver a empezar con datos limpios

```bash
docker compose down -v
```

```bash
docker compose up -d --no-build
```

Si un RabbitMQ viejo dejó volúmenes sueltos, puede borrarlos (ojo: borra todos los volúmenes de Docker sin uso, no solo los del demo):

```bash
docker volume prune -af
```

## Si algo falla

Envíe la salida de `docker compose ps -a` y `docker compose logs <servicio>` (por ejemplo `s3`, `backend` o `seed`).

Es solo para demostración: contraseñas en el archivo, sin TLS, pagos y correos simulados, bancos ficticios.

## Novedad: publicación pagada (prueba rápida)

1. Inicie sesión en el portal como `vendedor@motoria.demo` (contraseña `Demo2026!`) y entre a **Vender mi carro**.
2. Escriba una placa nueva (por ejemplo `PAG100`). El Registro Nacional **no** se consulta todavía.
3. En **Su vehículo** escriba marca, modelo y año; complete el anuncio y suba las fotos.
4. En **Enviar a revisión** aparece la tarifa (₡5 900 en el demo). Pulse **Pagar y enviar a revisión** y luego **Pagar (simulado)**.
5. En un minuto se consulta el registro (simulado). En **Mis anuncios**, el anuncio muestra «Titularidad verificada»
   y en la campana llega el aviso. Si el año declarado no coincide con el del registro, se corrige y se avisa.

La tarifa se cambia en `deploy/demo/docker-compose.yml` (`MOTORIA_PUBLICATION_FEE`). Si la quita, publicar es gratis.

## Novedad: motos, cuadraciclos y atajos (prueba rápida)

1. En el portal, la búsqueda tiene las pestañas **Todo / Carros / Motos / Cuadraciclos**. La clasificación por tipo (SUV, sedán, scooter…) se mantiene.
2. Los atajos **Eléctricos**, **Premium**, **Nuevos de agencia** y **Usados de agencia** están en el inicio y en la búsqueda. No son categorías: se combinan con la sección y el tipo.
3. Los anuncios de agencia llevan el sello **Agencia · Nuevo** o **Agencia · Usado** en la tarjeta y en la ficha (en el demo: un Range Rover Evoque nuevo y un Lexus GX usado).
4. Entre como `agencia@motoria.demo` → **Vender mi carro**: en **Su vehículo** aparece **¿El vehículo es nuevo o usado?**. Un vehículo nuevo puede tener como máximo 1 000 km; con más, el sistema lo rechaza. Solo las cuentas de agencia ven esta opción.

## Novedad: revisión de anuncios en el backoffice (prueba rápida)

1. Entre al backoffice como `backoffice@motoria.demo`. El **Panel** muestra arriba **Para atender**: cuántos pendientes hay en cada bandeja y cuánto espera el más antiguo (en naranja si pasan 3 días).
2. Pulse **Anuncios** y luego **Revisar**: verá la ficha completa (fotos con su ángulo, vehículo, precio con el rango recomendado, estado de la publicación, descripción, mantenimiento y equipamiento).
3. Decida abajo: **Publicar** o **Devolver al vendedor**. Devolver pide el motivo; el anuncio vuelve a borrador, al vendedor le llega el aviso en la campana con el motivo y, al reenviarlo, no paga de nuevo.
4. En el celular, el menú (☰) se maneja con el teclado y se cierra con Escape.
5. En **Precios de referencia**, al escribir un precio se muestra debajo el monto exacto que se guardará (por ejemplo «Se guardará como ₡100,50»); los montos con signos o letras se rechazan.

En el portal: el visor de fotos a pantalla completa en la ficha del anuncio, **Volver a la búsqueda** conserva filtros y posición, y en **Datos del anuncio** los cambios se guardan al salir del paso.

## Novedad: carga masiva de precios de referencia (crautos)

1. Entre al backoffice como `admin@motoria.demo` → **Precios de referencia** → **Importar CSV**.
2. Elija `precios_referencia_motoria.csv` (viene aparte, junto con el análisis de mercado). La vista previa debe decir **Filas válidas: 1368. Filas con errores: 0**.
3. Deje marcada **Reemplazar los precios anteriores de la misma fuente** y pulse **Importar 1368 precios**.
4. Abra un anuncio del portal, por ejemplo el Honda Civic 2013 o el Mitsubishi Outlander 2016: el precio justo ahora se calcula con más referencias del mercado (de 2 a 7 u 8).

Cada mes: vuelva a correr la limpieza con el CSV nuevo de crautos y repita la importación con **Reemplazar** marcado; así los precios del mes anterior se retiran solos.

## Novedad: catálogo de Costa Rica

Al actualizar, el backend aplica la migración V70 solo (no hay que hacer nada). Para comprobarlo:

1. En el portal, **Vender mi carro**: en marca aparecen Geely, Chery, Changan, MG, Haval, JAC, BAIC, SsangYong y las demás marcas chinas; en Toyota aparecen Hilux, Fortuner y Land Cruiser Prado.
2. En el backoffice, **Catálogo → Pendientes**: quedan solo los nombres que necesitan una decisión (por ejemplo «Discovery 4» o «GX 470»); las grafías locales como «Prado», «Dmax» o «C200» ya se reconocen solas.

Si ya tenía el demo levantado de antes, reinicie con `docker compose up -d --no-build --force-recreate`.

## Novedad: sello, verificación, respaldos, WhatsApp y OmniaBrain

Al actualizar, el backend aplica solo las migraciones V71 a V76. Si ya tenía el demo levantado, reinicie con `docker compose up -d --no-build --force-recreate`. Si recrea también `keycloak`, el realm se vuelve a importar con la pantalla de inicio de sesión de la marca y los usuarios demo.

La sesión se mantiene al recargar la página (F5) y se borra al cerrar la pestaña o al cerrar sesión. Una pestaña nueva pide iniciar sesión.

1. **Sello Trust Verified:** en la búsqueda y en la ficha, los anuncios con las tres revisiones vigentes llevan el sello. En el backoffice, dentro de un anuncio, **Recalcular sello**.
2. **Verificar otro carro:** en el portal, **Verificar** → complete placa y nivel (USD 29 o USD 99) → **Pagar (simulado)**. Queda una orden VER-XXXXX en **Mi cuenta → Mis verificaciones** y en el backoffice → **Verificaciones**, donde se avanza el estado y se entrega el informe con enlace.
3. **Seguro y garantía con aliados:** como `comprador@motoria.demo`, abra un anuncio → **Respaldo para este carro** → elija seguro o garantía y acepte el consentimiento. Queda en **Mis respaldos**. En el backoffice, en el menú lateral: **Solicitudes a aliados**, reclamos, **Aliados** (ficticios), garantías incluidas y conciliación.
4. **Garantía incluida:** como vendedor, al pagar la certificación aparece la opción con garantía incluida (USD 173 en total).
5. **WhatsApp:** backoffice → **WhatsApp** → **Simulador**. Escriba como cliente, por ejemplo «Hola», luego una placa como `BCD123`, y siga al asistente. «Hablar con una persona» pasa la conversación a la bandeja. Nada sale a Meta.
6. **OmniaBrain:** backoffice → **Integración OmniaBrain**. En el demo está apagada (`MOTORIA_OMNIABRAIN_ENABLED=false`): Motoria funciona igual. En el portal, **Mi cuenta → Mis pagos** lista los cobros del cliente con su comprobante.

Para producción hay una carpeta aparte, `deploy/prod`, con su propio `README.md` (HTTPS, respaldos, claves y realm sin usuarios demo).

## Novedad: Plan maestro (Mi Garaje, corredora, garantía opcional, venta asistida)

Al actualizar se aplican las migraciones V77 a V80. Si recrea solo el backend, vuelva a correr los datos de ejemplo con `docker compose up --no-build --force-recreate seed`.

1. **Portada:** «Conozca el carro antes de comprarlo.» con tres accesos: «Ver carros», «Verificar otro carro» y «Mi Garaje».
2. **Mi Garaje:** inicie sesión como `comprador@motoria.demo` → **Mi Garaje**. Ahí está el Corolla BKL482, con el seguro por vencer en unos 25 días y el aviso en la campana. Pruebe «Solicitar contacto de Corredora Demo (ficticia)», «Verificar este carro» y «Publicarlo».
3. **Ficha:** cada anuncio muestra su código (MOT-…), «Contactar al vendedor» y «Pedir verificación». Más abajo, en **Respaldo para este carro**: contacto con la corredora y **Ver garantía opcional** (3, 6 y 12 meses, con condiciones).
4. **Agencias:** en el pie de página, **Planes para agencias** (`/agencias`).
5. **Venta asistida:** como vendedor, en **Mis anuncios** → **Venta asistida**, con calculadora. En el backoffice, **Venta asistida** registra compradores y el cierre; el cobro solo sale con un cierre confirmado.
6. **Sello:** en el backoffice, **Sellos suspendidos**. En la revisión de un anuncio se puede reportar un daño nuevo, que suspende el sello, y levantar la suspensión con nota.
7. **Mi Garaje en el backoffice:** **Mi Garaje** muestra conteos y permite marcar una póliza como verificada.

## Novedad: cotizar seguro en línea

Migración V81. Como `comprador@motoria.demo`, en **Mi Garaje** o en la ficha de un carro, pulse **Cotizar seguro en línea**. Complete vehículo, conductor (en el demo puede usar la cédula 109870654) y coberturas, y pulse **Ver opciones**. Aparecen tres aseguradoras ficticias. **Elegir esta opción** deja la cotización lista para que la corredora formalice. En el backoffice: **Cotizaciones de seguro**.

## Novedad: financiamiento (solicitud calificada y liquidación a bancos)

1. Entre al portal (http://localhost:5173) con `banco@motoria.demo` / `Demo2026!` y abra «Portal del banco».
2. En «Solicitudes» verá la columna «Calificación». Abra una solicitud: la tarjeta «Solicitud calificada» muestra el código MOT, los motivos y la formalización (reportar formalizada o cancelada).
3. La pestaña «Liquidaciones» muestra lo causado por mes según el convenio del banco.
4. En el backoffice (http://localhost:5174) con `admin@motoria.demo`: «Liquidaciones de financiamiento» (detalle, CSV, marcar conciliada, generar un mes) y el convenio de cada banco en «Bancos».

Los tres bancos son ficticios: Aurora cobra por desembolso, Cordillera por solicitud y Valle por desembolso con leasing.

## Novedad: lectura OBD con el taller aliado del demo

1. Entre al portal con `taller@motoria.demo` / `Demo2026!` y abra **Portal del aliado**. En **Citas del día** está la inspección del Honda Civic 2013 (placa DEMO006) del vendedor demo, con la llegada ya registrada. Pulse **Abrir la captura** (o abra directamente http://localhost:5173/partner/inspections/eeeeeeee-eeee-4eee-8eee-000000000003).
2. En la revisión mecánica pulse **Importar reporte del escáner** y suba un archivo de `deploy/demo/seed/obd` (por ejemplo `06-multimodulo.txt`, que trae un código crítico). Un código crítico activo suspende el sello; uno alto queda en ámbar. El informe OBD público no muestra placa, VIN ni notas.
3. Cada vez que corre el seed, si la cita sigue abierta se mueve a hoy. Para repetir la prueba desde cero: `docker compose down -v`.

## Novedad: preguntas públicas y consejos de seguridad

1. Abra la ficha del Honda Civic 2013 (búsqueda: «Civic»). En **Preguntas al vendedor** hay una pregunta respondida. Entre con `comprador@motoria.demo` y haga una pregunta: se publica y el vendedor recibe un aviso. Si incluye un teléfono, un correo, un enlace, «WhatsApp» o una frase de estafa («pago por adelantado», «Western Union»…), queda **En revisión**. Hay un máximo de 10 preguntas por persona y día.
2. Con `vendedor@motoria.demo`, en la misma ficha, responda (el comprador recibe un aviso) u oculte una pregunta.
3. Con `backoffice@motoria.demo`, en **Preguntas por revisar**, está la pregunta retenida del demo: **Publicar** o **Eliminar**. Ahí llegan también las reportadas.
4. Junto a «Contactar al vendedor» (ficha y panel de la búsqueda) aparece **Compre con seguridad**, con enlace a http://localhost:5173/consejos-seguridad.

## Videos con la marca nueva

El generador ya usa la marca nueva (paleta, logo, Manrope e Inter, avatares Mora y fundador). Cargue la imagen con `docker load -i motoria-generador-videos-imagen.tar.gz`. Hay dos videos de muestra en la carpeta `videos-marca-nueva`.

## Novedad: portal y backoffice sin root

El portal y el backoffice usan ahora nginx sin privilegios (escucha en el puerto 8080 dentro del contenedor; en su
equipo siguen en http://localhost:5173 y http://localhost:5174). Al actualizar, **vuelva a compilar** esas dos
imágenes si las compila usted; con las anteriores el puerto no coincide y el navegador no abriría las páginas. Las de
`motoria-demo-imagenes.tar.gz` de esta entrega ya vienen actualizadas: basta con `docker load` y `docker compose down -v`
seguido de `up -d --no-build`.

```bash
docker compose build portal backoffice
docker compose up -d --no-build portal backoffice
```

## Novedad: gama alta, accesorios, notarios y ubicación

1. **Gama alta y colección:** en el portal, **Comprar ▾ → Gama alta y colección**. El BMW de la demo tiene «precio a
   consultar»: el precio no aparece en la ficha, ni en el precio justo, ni en los filtros por precio. Con
   `comprador@motoria.demo` puede **Reservar con depósito** o **Hablar con asesor**; solo una reserva pagada aparta el carro.
2. **Accesorios y repuestos:** **Comprar ▾ → Accesorios y repuestos** muestra las tiendas ficticias. Con
   `llantera@motoria.demo` → **Panel de la tienda** administra ofertas y pedidos. Las liquidaciones a tiendas están en el
   backoffice (**Accesorios**). Registrar el pago de una liquidación es solo para `admin@motoria.demo`.
3. **Notarios:** con `notario@motoria.demo` → **Expedientes** y **Plantillas**. El expediente sigue borrador → aceptación
   de comprador y vendedor (ligada a la versión del borrador) → firma con código OTP. La firma GAUDI está como puerto
   desactivado hasta tener el convenio con el BCCR.
   **Trámite externo:** en **Expedientes** → **Nuevo trámite externo** la notaría abre un expediente para un vehículo que
   no se vendió en Motoria (sin sello ni certificación de Motoria) e invita a las partes. El expediente de ejemplo
   TR-2026-0143 (placa ficticia DEMO471) tiene al vendedor ya vinculado y a la compradora invitada; para probar la
   aceptación entre con `comprador@motoria.demo` y abra `/transfers/invite#demo-invitacion-tramite-externo-0143`.
4. **Ubicación:** al publicar, el cantón es obligatorio. En la ficha se ve «Escazú, San José» y, si el comprador
   permite su ubicación, «a ~N km de usted». La importación por CSV de agencias no lo exige por ahora.

## Novedad: seguridad (auditoría OWASP, diciembre 2026)

El informe completo está en `docs/seguridad/INFORME-AUDITORIA-OWASP-2026-12.md`. En la demo se nota así:

- Solo quien consultó una placa (o el dueño verificado, o el vendedor de un anuncio ya enviado) ve los datos del
  Registro. Otro usuario que escriba la misma placa ve una vista mínima.
- WhatsApp del vendedor: requiere sesión y tiene un tope de 30 vendedores distintos por día.
- Hay cuotas diarias por usuario en las funciones con IA y en la consulta al Registro. Si se agotan durante una prueba,
  `docker compose down -v` las reinicia.
- El backoffice tiene un **Registro de auditoría** (solo ADMIN) con las acciones sensibles.

## Novedad: accesorios compatibles

«Accesorios para su carro» muestra solo lo que le calza a un carro, con un kit armado por Motoria. Todo el
contenido del demo es ficticio (marcas «Ruta Brava», «Sendero Llantas» y «Aro Norte», tiendas y placa DEMO4X4) y las
imágenes son ilustraciones.

1. **Desde el anuncio:** abra el **Mitsubishi Montero Sport 2014** publicado. Al final de la ficha aparece
   **«Póngale su toque a este Montero Sport»** con tres sugerencias (el «Kit Aventura 4x4», 4 llantas de su medida y
   aros que calzan) y, si hay créditos en colones publicados, **«Súmelo al crédito del carro: +₡…/mes»** (estimado con la
   tasa más baja publicada a 60 meses; no es una oferta de crédito).
2. **La página:** **Comprar ▾ → Accesorios y repuestos → Accesorios para su carro**, o el enlace «Ver los N accesorios»
   del anuncio. Arriba está la tarjeta oscura del carro con sus chips (4×4 con baja, SUV, llanta 265/65 R17, pernos
   6×139,7) y el kit con el precio tachado y el ahorro. Las pestañas llevan el conteo de lo que calza.
   - Verde «✓ Calza en su Montero Sport 2014»: snorkel, bumper, llanta A/T 265/65 R17 y aro 17x8 6×139,7.
   - Ámbar: barra LED («Uso fuera de carretera»), winche («Requiere bumper con base para winche») y la llanta M/T
     265/70 R17 («Calza con nivelación», con la diferencia del velocímetro).
   - Rojo, solo en aros: el aro 5×114,3 dice «No calza: su carro usa 6×139,7» y su botón **Ver aros 6×139,7** abre la
     pestaña de aros, que solo lista los que calzan.
   - «¿Cómo sabemos que calza?» explica de dónde sale cada dato (ficha del anuncio, catálogo Motoria, la tienda).
3. **Mi Garaje:** con `comprador@motoria.demo` → **Mi Garaje** → en el Montero Sport (placa ficticia DEMO4X4) el botón
   **Accesorios para este carro**. La dirección lleva solo el id del carro, nunca la placa. Si el carro no tiene la
   tracción en la ficha, la página le pregunta «¿Qué tracción tiene su carro?».
4. **Armar mi kit:** el botón pone en el carrito el snorkel, 4 llantas A/T y la barra LED marcados con el kit. Son dos
   tiendas, y el carrito las junta en «Su kit completo»: dos pedidos y **un solo pago** con el «Descuento del kit»
   (10 %). Si quita un producto o baja una cantidad, el kit queda como compra suelta, cada tienda se paga aparte y todo
   va a precio lleno. Si cancela uno de los pedidos antes de pagar, se cancela la compra entera. El descuento lo asume Motoria de su comisión: la tienda recibe lo mismo
   que sin kit.
5. **Tiendas:** en el formulario de un producto, «Para qué carros es» (tracción que exige, carrocerías y nota de
   ajuste). El CSV acepta las columnas `traccion`, `carrocerias` y `nota_ajuste` (la plantilla trae un ejemplo).
6. **Backoffice:** **Accesorios → Compatibilidad y kits** administra los aros por modelo (patrón, centro, offset,
   tracción y llanta de fábrica) y los kits. BACKOFFICE arma los kits; el descuento solo lo fija `admin@motoria.demo`.

## Novedad: ingresar o crear cuenta con Google y Facebook

El demo trae los proveedores **apagados** porque no tiene claves: la página de ingreso se ve igual que antes. Para
probarlos necesita sus propias credenciales de prueba (no hay claves de Motoria en el repositorio):

1. **Google** ([Google Cloud Console](https://console.cloud.google.com/) → *APIs y servicios* → *Credenciales* →
   *ID de cliente de OAuth* → *Aplicación web*). URI de redireccionamiento autorizado, exacto:
   `http://localhost:8180/realms/motoria/broker/google/endpoint` (Google acepta `http` solo para `localhost`). En la
   pantalla de consentimiento en modo *Prueba*, agregue su correo como usuario de prueba.
2. **Facebook** ([Meta for Developers](https://developers.facebook.com/apps/), app tipo *Consumidor* en modo
   desarrollo): producto *Inicio de sesión con Facebook*, URI de redireccionamiento
   `http://localhost:8180/realms/motoria/broker/facebook/endpoint`. En modo desarrollo solo entran las cuentas con
   rol en la app (administrador, desarrollador o probador).
3. Abra `http://localhost:8180/admin` (usuario `admin`, contraseña `admin-demo`) → realm **motoria** →
   *Identity providers* → **google** (o **facebook**): pegue *Client ID* y *Client Secret*, active **Enabled** y guarde.
4. En `http://localhost:5173` → **Iniciar sesión** (o **Crear cuenta**): aparecen «Continuar con Google» y
   «Continuar con Facebook». La primera vez se crea la cuenta con los roles de siempre (comprador y vendedor) y solo
   con nombre, apellidos y correo. Si el correo ya es de una cuenta del demo, Keycloak no la une solo: pide
   «Vincular con mi cuenta existente» y, como el demo no envía correos, elija **Prueba de otra manera → Correo y
   contraseña**.

Los cambios hechos en la consola se pierden si el contenedor de Keycloak se vuelve a crear (el realm se importa de
nuevo). Para dejarlos fijos, cree junto al compose un `docker-compose.override.yml` (no lo suba al repositorio):

```yaml
services:
  keycloak:
    environment:
      MOTORIA_GOOGLE_ENABLED: "true"
      MOTORIA_GOOGLE_CLIENT_ID: su-id.apps.googleusercontent.com
      MOTORIA_GOOGLE_CLIENT_SECRET: su-secreto
```

y recree Keycloak con `docker compose up -d --force-recreate keycloak` (vuelve a importar el realm: se pierden las
cuentas creadas a mano en el demo). La página `http://localhost:5173/eliminar-mis-datos` es la que Meta pide como
«instrucciones de eliminación de datos».

## Novedad: camión y microbús

En el inicio, la tarjeta **«Comerciales y de trabajo»** (camiones, microbuses, furgonetas y pickups) lleva a dos
anuncios ficticios: un **Isuzu NPR 2017** con furgón cerrado de 4 500 kg (placa DEMO201, Cartago) y un **Toyota Hiace
Commuter 2015** de 15 asientos (placa DEMO202, Alajuela). Su ficha muestra el bloque comercial (uso, carrocería de
carga, capacidad, ejes, cabina y asientos). No tienen fotos: se ve la ilustración de la carrocería.

## Novedad: servicios para su carro

Pestaña **Servicios** (junto a «Accesorios y repuestos»): detailing, latonería y pintura, wrap y vinil, polarizado y
PPF con aliados verificados. Los 8 aliados del demo, sus precios, calificaciones y cotizaciones son **ficticios**
(Lustre Norte Detailing, Brillo Tico Car Care, Carrocerías Piedra Azul, Taller El Roble, Pintura Fina Cartago,
Vinilo Tropical Wraps, Sombra Fina Polarizados, Escudo Claro PPF).

1. **Listado:** con `comprador@motoria.demo`, **Servicios**. Arriba, el carro de Mi Garaje con su tamaño («Los precios se
   calculan para este tamaño»); puede cambiar de carro o elegir el tamaño a mano. Cada oferta muestra el precio para
   ese tamaño, la tabla de los demás y la próxima cita. Sin sesión, elija el tamaño.
2. **Reservar:** abra «Detailing completo» (o cualquier servicio con «Reservar»), elija día y hora y **Reservar y pagar**.
   La hora queda retenida mientras paga; si no paga, se libera. Queda en **Mi cuenta → Mis servicios** (cancelable con
   reembolso hasta 24 h antes, y calificable al terminar).
3. **Latonería con fotos:** en **Mis servicios → Cotizaciones** está la solicitud **CT-DEMO01** (golpe en el Montero
   Sport) con tres respuestas: Pintura Fina ₡168 000 en 6 días, Piedra Azul ₡185 000 en 4 días y El Roble ₡212 000 en
   3 días. **Comparar cotizaciones** → elija una → día de entrega → pagar. Para pedir una nueva: **Cotizar con fotos**
   (3 a 6 fotos JPEG/PNG y el cantón). Desde un informe de inspección IA propio, **Cotizar este arreglo** trae el daño
   y sus fotos (el demo no trae daños sembrados en informes).
4. **Wrap:** pestaña **Wrap y vinil** → «Wrap completo» de Vinilo Tropical: colores, acabados (brillante, satinado,
   mate) y **Pedir cotización**, con la nota del Registro (sin asesoría legal).
5. **Polarizado y PPF:** servicios normales por tamaño. Motoria no indica límites de polarizado: el texto informativo
   está vacío y solo un ADMIN puede cargarlo, con su fuente.
6. **Packs:** al final de Servicios, «Pack Carro Nuevo» (alfombras + polarizado + PPF), «Pack Listo para Vender»
   (detailing antes de las fotos + sesión de fotos) y «Pack 4x4 Instalado» (Kit Aventura + instalación en Taller El
   Roble). Se pagan en un solo cobro y solo completos, con la cita de cada servicio; sin hora libre no se cobra.
7. **Venta cruzada:** la ficha de un anuncio publicado muestra **«Póngale su toque»**; Mi Garaje, **Servicios para este
   carro** y el recordatorio del cerámico; en un producto instalable, **«+ Instalación en Taller El Roble»**. Con
   `vendedor@motoria.demo` (anuncio publicado) el detailing antes de las fotos lleva el 10 % de descuento.
8. **Aliado:** con `taller@motoria.demo` → **Mi cuenta → Servicios del aliado**: sus servicios (precio por tamaño,
   duración, qué incluye, garantía, domicilio), sus reservas pagadas y las cotizaciones que le llegaron (sin nombre del
   cliente hasta que pague).
9. **Backoffice:** **Servicios** muestra reservas (con comisión y monto al aliado), cotizaciones y servicios publicados;
   los **Parámetros** (comisión por categoría, plazo de 24 h, radio, descuento de vendedores, texto del polarizado) solo
   los cambia `admin@motoria.demo`. Los aliados nuevos se aprueban en **Aliados**; los packs mixtos se arman en
   **Accesorios → Kits** marcando sus servicios.
