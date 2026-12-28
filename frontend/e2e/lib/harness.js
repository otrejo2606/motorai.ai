'use strict';
/**
 * Utilidades comunes de las pruebas de punta a punta. Corren contra una demo YA levantada (deploy/demo); no levantan
 * ni detienen nada. Las direcciones salen de variables de entorno para poder apuntar a otro ambiente.
 */
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright');

const config = {
  portal: (process.env.E2E_PORTAL_URL || 'http://localhost:5173').replace(/\/$/, ''),
  backoffice: (process.env.E2E_BACKOFFICE_URL || 'http://localhost:5174').replace(/\/$/, ''),
  // Clave de las cuentas ficticias del demo local (deploy/demo/README.md). Para otro ambiente se pasa por variable.
  password: process.env.E2E_PASSWORD || 'Demo2026!',
  users: {
    buyer: process.env.E2E_BUYER || 'comprador@motoria.demo',
    seller: process.env.E2E_SELLER || 'vendedor@motoria.demo',
    backoffice: process.env.E2E_BACKOFFICE_USER || 'backoffice@motoria.demo',
  },
  // Opcional: carpeta `dist` de un build local. Los archivos estáticos de ese origen salen de ahí y /api sigue yendo
  // a la demo: sirve para probar un cambio del frontend sin reconstruir los contenedores.
  portalDist: process.env.E2E_PORTAL_DIST || '',
  backofficeDist: process.env.E2E_BACKOFFICE_DIST || '',
  headed: process.env.E2E_HEADED === '1',
  timeout: Number(process.env.E2E_TIMEOUT_MS || 15000),
};

const ARTIFACTS = path.join(__dirname, '..', 'artifacts');

let browserPromise = null;
function browser() {
  if (!browserPromise) {
    // Con un build local superpuesto, Chromium trata esas respuestas como venidas de fuera y bloquea sus llamadas a
    // localhost (Keycloak, fotos): solo en ese caso se apaga esa comprobación.
    const overlay = Boolean(config.portalDist || config.backofficeDist);
    browserPromise = chromium.launch({
      headless: !config.headed,
      args: overlay ? ['--disable-features=LocalNetworkAccessChecks,BlockInsecurePrivateNetworkRequests'] : [],
    });
  }
  return browserPromise;
}

async function closeBrowser() {
  if (!browserPromise) return;
  const instance = await browserPromise;
  browserPromise = null;
  await instance.close();
}

/**
 * Abre una sesión de navegador aislada (contexto nuevo, en español de Costa Rica). Si la prueba falla deja en
 * e2e/artifacts una captura y el árbol de accesibilidad de cada página abierta; al terminar cierra el contexto.
 */
async function openSession(t, options = {}) {
  const instance = await browser();
  const context = await instance.newContext({
    locale: 'es-CR',
    timezoneId: 'America/Costa_Rica',
    viewport: options.viewport || { width: 1280, height: 900 },
  });
  if (config.portalDist) await overlayDist(context, config.portal, config.portalDist);
  if (config.backofficeDist) await overlayDist(context, config.backoffice, config.backofficeDist);
  context.setDefaultTimeout(config.timeout);
  context.setDefaultNavigationTimeout(config.timeout * 2);
  const page = await context.newPage();
  const errors = [];
  page.on('pageerror', (error) => errors.push(String(error && error.message ? error.message : error)));
  const session = { context, page, errors };
  session.done = async (error) => {
    if (error) await saveArtifacts(t, context).catch(() => {});
    await context.close().catch(() => {});
  };
  return session;
}

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.webp': 'image/webp',
  '.woff2': 'font/woff2',
  '.wasm': 'application/wasm',
  '.txt': 'text/plain; charset=utf-8',
  '.xml': 'application/xml',
};

/** Sirve los estáticos de `origin` desde un build local; lo que no sea GET o vaya a /api pasa a la demo. */
async function overlayDist(context, origin, dist) {
  const root = path.resolve(dist);
  if (!fs.existsSync(path.join(root, 'index.html'))) throw new Error('No hay index.html en ' + root);
  await context.route(origin + '/**', async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    if (request.method() !== 'GET' || url.pathname.startsWith('/api/')) return route.continue();
    const file = path.join(root, decodeURIComponent(url.pathname));
    if (file.startsWith(root + path.sep) && fs.existsSync(file) && fs.statSync(file).isFile()) {
      return route.fulfill({ body: fs.readFileSync(file), contentType: MIME[path.extname(file)] || 'application/octet-stream' });
    }
    // Archivo que el build local no trae (fotos del demo, sitemap): lo sirve la demo. El resto son rutas de la SPA.
    if (path.extname(url.pathname)) return route.continue();
    return route.fulfill({ body: fs.readFileSync(path.join(root, 'index.html')), contentType: MIME['.html'] });
  });
}

async function saveArtifacts(t, context) {
  fs.mkdirSync(ARTIFACTS, { recursive: true });
  const base = String(t && t.name ? t.name : 'prueba')
    .normalize('NFD')
    .replace(/[^\w]+/g, '-')
    .slice(0, 70);
  let index = 0;
  for (const page of context.pages()) {
    index += 1;
    const file = path.join(ARTIFACTS, base + '-' + index);
    await page.screenshot({ path: file + '.png', fullPage: true }).catch(() => {});
    const outline = await page.locator('body').ariaSnapshot().catch(() => '');
    fs.writeFileSync(file + '.txt', page.url() + '\n' + outline);
  }
}

/**
 * Envuelve el cuerpo de una prueba: abre la sesión, guarda evidencias si falla y cierra siempre.
 * Uso: test('nombre', withSession(async ({ page }) => { ... }))
 */
function withSession(body, options) {
  return async (t) => {
    const session = await openSession(t, options);
    let failure = null;
    try {
      await body(session, t);
    } catch (error) {
      failure = error;
      throw error;
    } finally {
      await session.done(failure);
    }
  };
}

/** Inicia sesión por la pantalla de Keycloak desde el portal o el backoffice y vuelve a `returnTo`. */
async function signIn(page, baseUrl, email, returnTo = '/') {
  await page.goto(baseUrl + '/');
  await page.getByRole('button', { name: 'Iniciar sesión' }).first().click();
  await page.locator('#username').fill(email);
  await page.locator('#password').fill(config.password);
  await page.locator('#kc-login, [type=submit]').first().click();
  await page.waitForURL((url) => url.toString().startsWith(baseUrl) && !url.pathname.startsWith('/callback'), {
    timeout: config.timeout * 2,
  });
  // La sesión queda en el sessionStorage de la pestaña cuando termina el intercambio del código.
  await page.waitForFunction(() => Object.keys(window.sessionStorage).some((key) => key.startsWith('motoria.oidc.user:')));
  if (returnTo !== '/') await page.goto(baseUrl + returnTo);
}

/** ¿Responde el portal? Las pruebas se omiten con un mensaje claro si la demo no está levantada. */
async function demoIsUp() {
  try {
    const response = await fetch(config.portal + '/', { signal: AbortSignal.timeout(5000) });
    return response.ok;
  } catch {
    return false;
  }
}

/** PNG válido y pequeño generado en la prueba (sin archivos binarios en el repositorio). */
function pngFile(name, width = 1280, height = 960, seed = 1) {
  const zlib = require('node:zlib');
  const row = Buffer.alloc(1 + width * 3);
  const rows = [];
  for (let y = 0; y < height; y += 1) {
    for (let x = 0; x < width; x += 1) {
      row[1 + x * 3] = (x * 3 + seed * 40) & 0xff;
      row[2 + x * 3] = (y * 2 + seed * 90) & 0xff;
      row[3 + x * 3] = ((x + y) * seed) & 0xff;
    }
    rows.push(Buffer.from(row));
  }
  const chunk = (type, data) => {
    const body = Buffer.concat([Buffer.from(type), data]);
    const length = Buffer.alloc(4);
    length.writeUInt32BE(data.length);
    const crc = Buffer.alloc(4);
    crc.writeUInt32BE(zlib.crc32(body) >>> 0);
    return Buffer.concat([length, body, crc]);
  };
  const header = Buffer.alloc(13);
  header.writeUInt32BE(width, 0);
  header.writeUInt32BE(height, 4);
  header[8] = 8;
  header[9] = 2;
  const buffer = Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', header),
    chunk('IDAT', zlib.deflateSync(Buffer.concat(rows))),
    chunk('IEND', Buffer.alloc(0)),
  ]);
  return { name, mimeType: 'image/png', buffer };
}

/**
 * Elige una opción de una lista con autocompletar (marca, modelo, año, cantón…): escribe en el campo, espera la opción
 * y la pulsa. `option` es el nombre de la opción (texto exacto o expresión regular); por defecto, lo escrito.
 */
async function pickOption(page, name, text, option) {
  const box = page.getByRole('combobox', { name, exact: true });
  await box.click();
  await box.fill(text);
  const wanted = option ?? text;
  // Dentro de la lista abierta: la página tiene además las <option> de los selectores nativos.
  const list = page.getByRole('listbox');
  await list.getByRole('option', typeof wanted === 'string' ? { name: wanted, exact: true } : { name: wanted }).first().click();
  // La lista se cierra y el campo queda con el nombre elegido.
  await page.getByRole('listbox').waitFor({ state: 'detached' });
  return box;
}

module.exports = { config, browser, closeBrowser, openSession, withSession, signIn, demoIsUp, pngFile, pickOption };
