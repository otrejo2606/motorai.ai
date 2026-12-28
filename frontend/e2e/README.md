# Pruebas de punta a punta (Playwright)

Recorren el portal y el backoffice en un navegador real contra una **demo ya levantada** (`deploy/demo`). No levantan ni
detienen nada, y quedan fuera de `vitest` (los archivos terminan en `.e2e.js`, que `vitest` no recoge).

## Cómo correrlas

```bash
# 1. Demo levantada (deploy/demo/README.md): portal en :5173, backoffice en :5174, Keycloak en :8180.
# 2. Una sola vez, dentro de frontend/e2e:
npm install                     # instala la librería playwright
npx playwright install chromium # descarga el navegador
# 3. Desde frontend/:
npm run e2e
# Una sola prueba:
node --test --test-concurrency=1 e2e/tests/04-comprador.e2e.js
```

Usan el corredor de pruebas de Node 22 (`node --test`) y la librería `playwright`; no hace falta `@playwright/test`.
Corren en serie (`--test-concurrency=1`) porque comparten las cuentas del demo. Toda la corrida toma cerca de un minuto.

Las listas con autocompletar (marca, modelo, año, cantón…) no son `<select>`: se eligen con `pickOption(page, 'Marca',
'toyo', 'Toyota')` de `lib/harness.js` (escribe, espera la opción y la pulsa). Los selectores nativos (provincia,
transmisión, combustible, orden) siguen con `selectOption`.

Si una prueba falla deja en `frontend/e2e/artifacts/` (ignorado por git) una captura de pantalla y el árbol de
accesibilidad de cada página abierta.

## Variables de entorno

| Variable | Por defecto | Para qué |
| --- | --- | --- |
| `E2E_PORTAL_URL` | `http://localhost:5173` | URL base del portal |
| `E2E_BACKOFFICE_URL` | `http://localhost:5174` | URL base del backoffice |
| `E2E_PASSWORD` | la clave de las cuentas ficticias del demo | Clave de las tres cuentas |
| `E2E_BUYER`, `E2E_SELLER`, `E2E_BACKOFFICE_USER` | `comprador@`, `vendedor@`, `backoffice@motoria.demo` | Cuentas |
| `E2E_PORTAL_DIST`, `E2E_BACKOFFICE_DIST` | (vacío) | Carpeta `dist` de un build local: ver abajo |
| `E2E_HEADED` | (vacío) | `1` abre el navegador a la vista |
| `E2E_TIMEOUT_MS` | `15000` | Espera máxima de cada paso |
| `E2E_APPOINTMENT_LISTING` | Kia Picanto 2011 del seed | Anuncio cuyo vendedor tiene horario de citas |
| `E2E_MILEAGE_LISTING` | Hyundai Tucson placa DEMO313 del seed | Anuncio con «Kilometraje por verificar» |
| `E2E_SELL_PLATE` | `ETE901` | Placa ficticia del borrador del asistente de venta |
| `E2E_SERVICE_PATH` | el primer servicio del catálogo | Ruta de un servicio con agenda |

**No las apunte a producción**: crean citas, reservas y un borrador de anuncio, y deciden sobre un anuncio en el
backoffice. La prueba de servicios solo paga si la página de pago ofrece «Pagar (simulado)»; si no, se omite.

### Probar un cambio del frontend sin reconstruir los contenedores

```bash
cd frontend/apps/portal-cliente
VITE_API_BASE_URL=/api VITE_OIDC_AUTHORITY=http://localhost:8180/realms/motoria \
  VITE_OIDC_CLIENT_ID=motoria-portal-cliente VITE_SPONSORS_ENABLED=true npx vite build
cd ../.. && E2E_PORTAL_DIST=apps/portal-cliente/dist npm run e2e
```

Con `E2E_PORTAL_DIST` el navegador recibe los archivos estáticos de ese build y `/api` sigue yendo a la demo, con el
mismo origen (`localhost:5173`) que Keycloak ya acepta. Las cabeceras de nginx (CSP) no se aplican a esos archivos, así
que esta modalidad no sirve para probar la CSP.

## Qué cubre cada archivo

| Archivo | Recorrido |
| --- | --- |
| `01-visitante` | Inicio → buscar → ordenar por precio → ficha → «Atrás» conserva orden y posición. Dos anchos: angosto (la tarjeta abre la ficha) y ancho (la tarjeta abre el panel lateral y de ahí la ficha completa). |
| `02-guia-de-precios` | Hyundai Tucson 2019 con cifra propia (mediana dentro del rango, muestra, enlace a los anuncios) y Toyota Corolla 2015 con «Precio de referencia Motoria». |
| `03-informe-motoria` | Informe de un anuncio desde la ficha: las ocho secciones con fuente y estado; y la inconsistencia de kilometraje del Tucson DEMO302. |
| `04-comprador` | Iniciar sesión, guardar y quitar un favorito; agendar una cita en un punto seguro, verla en «Mis citas» y cancelarla. |
| `05-vendedor-publicar` | Asistente de venta en sus 4 etapas: placa y datos (con «Guardar borrador» y retomarlo desde «Mis anuncios»), 14 fotos subidas desde archivos PNG generados en la prueba, equipamiento, venta, Registro Nacional, ficha y vista previa. No envía a revisión. |
| `06-kilometraje-por-verificar` | DEMO313: el vendedor ve el aviso y envía la explicación, el backoffice la acepta, la ficha pública dice «El vendedor explicó la diferencia» (nunca el texto) y el vendedor ve la decisión. |
| `07-backoffice` | Sin sesión o como comprador no se entra; bandeja de anuncios → revisión de un anuncio → Informe Motoria en la vista del equipo. |
| `08-servicios` | Reservar una hora de un servicio, pagar (simulado), verla confirmada en «Mis servicios» y cancelarla. |
| `09-registro-y-contrasena` | Página de registro de Keycloak: la casilla de Términos y Política de privacidad es obligatoria en el navegador y en el servidor (no llega a crear la cuenta). «¿Olvidó su contraseña?» responde igual exista o no la cuenta (no envía ningún correo). |

## Qué dejan en la demo (y por qué se pueden repetir)

Cada prueba limpia por la misma interfaz lo que crea o tolera lo que dejó una corrida anterior:

- **Favorito**: se quita al final; si quedó de una corrida interrumpida, se quita al empezar.
- **Cita**: se cancela al final (queda en «Mis citas» como «Cancelada»); una cita pendiente de una corrida interrumpida
  se cancela al empezar.
- **Reserva de servicio**: se cancela al final (queda «Cancelada» con su reembolso simulado y el cobro en «Mis pagos»).
- **Borrador del asistente de venta**: no existe «eliminar borrador», así que queda un borrador «Toyota Corolla de
  prueba automática» (placa `ETE901`) a nombre del vendedor del demo. Las corridas siguientes lo retoman, le quitan las
  fotos y las vuelven a subir. Nunca se envía a revisión.
- **Kilometraje por verificar (DEMO313)**: al final el analista «no acepta» la explicación para reabrir la
  inconsistencia; el anuncio queda con una explicación «No aceptada» y la nota de la prueba. Si una corrida se
  interrumpe con la inconsistencia cerrada, la siguiente la reabre al empezar.

La prueba del Corolla 2015 se **omite** (no falla) si la demo no tiene cargados los precios de referencia, que salen de
un seed local fuera del repositorio. Las dos de `09-registro-y-contrasena` se omiten si el realm de Keycloak es
anterior a la casilla de términos (una demo levantada antes de ese cambio: `deploy/demo/README.md` dice cómo
recrearlo). Ese archivo no crea ni cambia nada, así que es el único que sí puede correrse contra producción.
