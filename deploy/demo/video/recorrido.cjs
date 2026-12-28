// Recorrido completo de Motoria por capítulos. Cada capítulo es un contexto de navegador con su propio video.
// Requiere el demo recién reiniciado: docker compose down -v && docker compose up -d
// Uso: node video/recorrido.cjs [carpeta-salida] [capitulo-desde]
// Deja un .webm por capítulo en <salida>/raw/NN/ y, si hay ffmpeg, el MP4 unido en <salida>/motoria-recorrido.mp4.
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');
const { makeSlotPhotos, makeIdImages } = require('./assets.cjs');

const OUT = path.resolve(process.argv[2] || path.join(__dirname, 'video-out'));
const SLOTS = path.join(OUT, 'slots');
const FROM = Number(process.argv[3] || 1);
const SIZE = { width: 1440, height: 900 };
const PORTAL = 'http://localhost:5173';
const BO = 'http://localhost:5174';
const PASSWORD = 'Demo2026!';
const STATE_FILE = path.join(OUT, 'state.json');
const state = fs.existsSync(STATE_FILE) ? JSON.parse(fs.readFileSync(STATE_FILE, 'utf8')) : {};
const saveState = () => fs.writeFileSync(STATE_FILE, JSON.stringify(state, null, 2));
const problems = [];
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

// ---------- utilidades visuales ----------
async function caption(p, text, sub = '') {
  await p.evaluate(([t, s]) => {
    let el = document.getElementById('__cap');
    if (!el) {
      el = document.createElement('div');
      el.id = '__cap';
      el.style.cssText = 'position:fixed;left:50%;bottom:26px;transform:translateX(-50%);z-index:2147483647;max-width:82%;padding:14px 26px;border-radius:16px;background:rgba(15,23,42,.9);color:#fff;font:600 22px/1.35 system-ui,sans-serif;text-align:center;box-shadow:0 10px 30px rgba(0,0,0,.35);pointer-events:none';
      document.body.appendChild(el);
    }
    el.innerHTML = t + (s ? '<div style="font-weight:400;font-size:17px;opacity:.88;margin-top:4px">' + s + '</div>' : '');
  }, [text, sub]).catch(() => {});
}
async function card(p, kicker, title, sub, ms = 3200) {
  await p.setContent(`<html><body style="margin:0;height:100vh;display:grid;place-items:center;background:linear-gradient(135deg,#1e3a8a,#4f46e5 60%,#7c3aed);font-family:system-ui,sans-serif;color:#fff">
    <div style="text-align:center;max-width:1100px;padding:0 40px">
      <div style="font-size:22px;letter-spacing:.18em;text-transform:uppercase;opacity:.8">${kicker}</div>
      <div style="font-size:60px;font-weight:800;letter-spacing:-.03em;margin-top:10px">${title}</div>
      <div style="font-size:25px;opacity:.92;margin-top:16px;line-height:1.45">${sub}</div></div></body></html>`);
  await wait(ms);
}
async function scrollSlow(p, to, steps = 22) {
  const from = await p.evaluate(() => scrollY);
  for (let i = 1; i <= steps; i++) {
    await p.evaluate((y) => scrollTo(0, y), from + ((to - from) * i) / steps);
    await wait(55);
  }
}
async function scrollToEl(p, loc, offset = 140) {
  const y = await loc.first().evaluate((e, o) => e.getBoundingClientRect().top + scrollY - o, offset);
  await scrollSlow(p, Math.max(0, y));
}
async function highlight(loc) {
  await loc.first().evaluate((e) => {
    e.style.outline = '4px solid #f97316';
    e.style.outlineOffset = '4px';
    e.style.borderRadius = e.style.borderRadius || '10px';
    setTimeout(() => { e.style.outline = ''; }, 2600);
  }).catch(() => {});
}
const settle = async (p, ms = 800) => { await p.waitForLoadState('networkidle').catch(() => {}); await wait(ms); };
async function nav(p, url) {
  await p.evaluate((u) => { history.pushState({}, '', u); dispatchEvent(new PopStateEvent('popstate')); }, url);
  await settle(p, 900);
  await scrollSlow(p, 0, 2);
}
async function navLink(p, name) {
  const link = p.getByRole('link', { name, exact: true }).first();
  await link.click();
  await settle(p, 900);
}

// ---------- capítulos ----------
async function chapter(b, n, file, fn) {
  if (n < FROM) return;
  const ctx = await b.newContext({ viewport: SIZE, locale: 'es-CR', recordVideo: { dir: path.join(OUT, 'raw', String(n).padStart(2, '0')), size: SIZE } });
  ctx.setDefaultTimeout(12000);
  const p = await ctx.newPage();
  p.on('pageerror', (e) => problems.push(`[cap ${n}] pageerror ${e.message}`));
  p.on('response', (r) => { if (r.status() >= 500) problems.push(`[cap ${n}] ${r.status()} ${r.url()}`); });
  const step = async (name, f) => {
    try { await f(); } catch (e) {
      problems.push(`[cap ${n}] ${name}: ${e.message.split('\n')[0]}`);
      await p.screenshot({ path: path.join(OUT, `fail-${n}-${name.replace(/\W+/g, '_')}.png`) }).catch(() => {});
    }
  };
  try { await fn(p, step); } catch (e) { problems.push(`[cap ${n}] ABORT ${e.message.split('\n')[0]}`); }
  await ctx.close();
  saveState();
  console.log(`capítulo ${n} listo (${file})`);
}
async function login(p, base, user, label) {
  await p.goto(base + '/');
  await settle(p, 600);
  await caption(p, 'Inicio de sesión', label);
  await p.getByRole('button', { name: /iniciar sesión/i }).first().click();
  await p.waitForSelector('#username');
  await p.type('#username', user, { delay: 30 });
  await p.type('#password', PASSWORD, { delay: 30 });
  await wait(300);
  await p.click('#kc-login');
  await p.waitForURL(new RegExp('^' + base.replace(/[/.:]/g, '\\$&')));
  await settle(p, 1200);
}

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const b = await chromium.launch({ slowMo: 50 });
  // Fotos de cada toma derivadas de seed/photos (espejadas y recortadas) para que el detector de fotos reutilizadas no las marque.
  if (!fs.existsSync(SLOTS) || fs.readdirSync(SLOTS).length < 14) await makeSlotPhotos(b, path.join(__dirname, '..', 'seed', 'photos'), SLOTS);
  const slotFiles = fs.readdirSync(SLOTS).filter((f) => /\.(jpe?g|png)$/i.test(f)).sort().map((f) => path.join(SLOTS, f));

  // 1. Portada y búsqueda, sin cuenta
  await chapter(b, 1, 'comprador-anonimo', async (p, step) => {
    await card(p, 'Motoria · demo local', 'Recorrido completo', 'Comprador · Vendedor · Certificación · Citas · Destacados y redes · Backoffice<br>Todo corre en Docker con datos de ejemplo', 4200);
    await card(p, 'Capítulo 1', 'Buscar sin cuenta', 'Portada, filtros, comparador, ficha del anuncio e idiomas');
    await step('portada', async () => {
      await p.goto(PORTAL + '/'); await settle(p, 1200);
      await caption(p, 'Portada', 'Anuncios cruzados con el Registro Nacional, con fotos guiadas e inspección');
      await wait(2800); await scrollSlow(p, 620); await wait(1600); await scrollSlow(p, 1450); await wait(1600); await scrollSlow(p, 0); await wait(400);
    });
    await step('busqueda', async () => {
      await caption(p, 'Búsqueda', 'Búsquedas rápidas o filtros por marca y precio');
      const quick = p.getByRole('link', { name: 'SUV', exact: true }).or(p.getByRole('button', { name: 'SUV', exact: true })).first();
      await highlight(quick); await wait(900); await quick.click(); await settle(p, 1200);
      await caption(p, 'Filtros con conteos en vivo', 'Carrocería, tracción, combustible, transmisión, certificación…');
      await wait(2000);
      const diesel = p.locator('main button', { hasText: /^Diésel/ }).first();
      await scrollToEl(p, diesel, 300); await highlight(diesel); await wait(600); await diesel.click(); await settle(p, 1200);
      await scrollSlow(p, 0); await wait(1500);
      const sort = p.getByLabel(/Ordenar por/).first();
      await sort.selectOption({ label: 'Precio: menor a mayor' }).catch(() => {}); await settle(p, 1200);
      await caption(p, 'Resultados ordenados por precio', 'Cada tarjeta muestra el nivel de confianza del anuncio');
      await wait(2500);
    });
    await step('comparar', async () => {
      const add = p.locator('main button.m-compare-toggle');
      await caption(p, 'Comparador', 'Agregamos hasta 4 anuncios para verlos lado a lado');
      for (let i = 0; i < 3 && i < await add.count(); i++) { await add.nth(i).scrollIntoViewIfNeeded(); await highlight(add.nth(i)); await add.nth(i).click(); await wait(900); }
      await caption(p, 'La bandeja de comparación', 'Lleva directo al comparador con los anuncios elegidos');
      await wait(1800);
      await p.locator('a.m-compare-tray__go').click(); await settle(p, 1200);
      await caption(p, 'Comparar anuncios', 'Las filas con valores distintos se resaltan');
      await wait(3000); await scrollSlow(p, 600); await wait(2000); await scrollSlow(p, 1300); await wait(2000); await scrollSlow(p, 0);
    });
    await step('ficha', async () => {
      await nav(p, '/listings/2e1f106a-6a8e-5a3c-9b8a-06e1b51f60dd');
      await caption(p, 'Ficha del anuncio', 'Galería, datos del registro y sellos de confianza');
      await wait(3000);
      const fair = p.getByText(/precio justo estimado/i).first();
      await scrollToEl(p, fair); await caption(p, 'Precio justo', 'Rango calculado con anuncios comparables y precios de referencia'); await wait(3500);
      const conf = p.getByText(/nivel de confianza/i).first();
      await scrollToEl(p, conf); await caption(p, 'Nivel de confianza', 'Datos registrales verificados + inspección certificada vigente'); await wait(3500);
      await scrollSlow(p, (await p.evaluate(() => document.body.scrollHeight)) - 1700); await caption(p, 'Equipamiento y ficha técnica', 'Lo declarado por el vendedor se marca como tal'); await wait(3000);
      await scrollSlow(p, 0);
    });
    await step('idioma', async () => {
      const lang = p.locator('header select').first();
      await highlight(lang); await caption(p, 'Español e inglés', 'Toda la interfaz está traducida (i18n)');
      await wait(900); await lang.selectOption({ label: 'English' }); await settle(p, 1200); await wait(2600);
      await lang.selectOption({ label: 'Español' }); await settle(p, 800); await wait(800);
    });
  });

  // 2. Vendedor: cuenta, perfil, consentimientos
  await chapter(b, 2, 'vendedor-cuenta', async (p, step) => {
    await card(p, 'Capítulo 2', 'La cuenta del vendedor', 'Inicio de sesión con Keycloak, perfil, identidad y consentimientos (Ley 8968)');
    await step('login', () => login(p, PORTAL, 'vendedor@motoria.demo', 'Keycloak · OIDC con PKCE · vendedor@motoria.demo'));
    await step('perfil', async () => {
      await nav(p, '/profile');
      await caption(p, 'Mi perfil', 'Nivel de identidad 2: documento y prueba de vida');
      await wait(2200);
      await p.getByLabel(/Tipo de identificación/).selectOption({ label: 'Cédula física' });
      await p.getByLabel(/Número de identificación/).type('100000001', { delay: 90 });
      const ph = p.getByLabel(/^Teléfono/); if (!(await ph.inputValue())) await ph.type('+506 8888 7777', { delay: 50 });
      await caption(p, 'La cédula se guarda cifrada', 'Sirve para comprobar que el vendedor es el dueño registral');
      await wait(1200); await p.getByRole('button', { name: 'Guardar' }).click(); await settle(p, 1200); await wait(2200);
    });
    await step('identidad', async () => {
      await nav(p, '/identity');
      await caption(p, 'Verificación de identidad', 'Documento por ambos lados + selfie con un código; la revisa un analista');
      await wait(3500);
    });
    await step('consentimientos', async () => {
      await nav(p, '/consents');
      await caption(p, 'Consentimientos', 'El usuario decide qué datos comparte y puede revocarlos');
      await wait(1800);
      const grant = p.getByRole('button', { name: 'Otorgar' }).first();
      await highlight(grant); await wait(700); await grant.click(); await settle(p, 1000); await wait(2200);
      await scrollSlow(p, 500); await wait(1500); await scrollSlow(p, 0);
    });
    await step('mis anuncios', async () => {
      await nav(p, '/my-listings');
      await caption(p, 'Mis anuncios', 'Estado, nivel de confianza y acciones de cada anuncio');
      await wait(3500);
    });
  });

  // 3. Publicar un anuncio: el asistente de 10 pasos
  await chapter(b, 3, 'vendedor-publica', async (p, step) => {
    await card(p, 'Capítulo 3', 'Publicar un vehículo', 'Un asistente de 10 pasos: placa, datos, equipamiento, citas, fotos guiadas y Registro Nacional');
    await step('login', () => login(p, PORTAL, 'vendedor@motoria.demo', 'Sesión del vendedor'));
    state.plate = state.plate || 'MTR' + Math.floor(100 + Math.random() * 899);
    await step('placa', async () => {
      await p.getByRole('link', { name: /vender mi carro/i }).first().click(); await settle(p, 1000);
      await caption(p, 'Paso 1 · Placa', 'Con la placa, Motoria consulta el Registro Nacional');
      await wait(1500); await p.locator('input[name=plate]').type(state.plate, { delay: 120 }); await wait(600);
      await p.getByRole('button', { name: 'Continuar' }).click(); await settle(p, 1200);
      const u = new URL(p.url()); state.vehicleId = u.searchParams.get('vehicleId');
    });
    await step('datos', async () => {
      await caption(p, 'Paso 2 · Datos del anuncio', 'Lo que el registro no dice: precio, kilometraje, provincia…');
      await p.locator('input[name=price]').type('11450000', { delay: 60 });
      const m = p.getByLabel(/^Moneda/); const v = await m.locator('option').evaluateAll((os) => (os.find((o) => /CRC|Colones/i.test(o.textContent)) || {}).value); if (v) await m.selectOption(v);
      await p.locator('input[name=mileage]').type('48000', { delay: 60 });
      await p.getByLabel(/^Provincia/).selectOption({ label: 'Heredia' });
      await p.getByLabel(/^Transmisión/).selectOption({ label: 'Automática' });
      await p.getByLabel(/El precio es negociable/).check().catch(() => {});
      await p.getByLabel(/^Estado general/).selectOption({ label: 'Muy bueno' }).catch(() => {});
      await wait(600);
      await p.getByRole('button', { name: 'Guardar borrador' }).click(); await settle(p, 1400);
      state.listingId = new URL(p.url()).searchParams.get('listingId');
      const sug = p.getByRole('button', { name: /sugerir título/i });
      await scrollToEl(p, sug, 260);
      await caption(p, 'Asistente de IA', 'Propone título y descripción solo con los datos de la ficha');
      await highlight(sug); await sug.click(); await settle(p, 2500); await wait(2200);
      const title = p.getByLabel(/^Título/);
      await title.fill(''); await title.type('Toyota Corolla 2019 automático, único dueño', { delay: 35 });
      const desc = p.getByLabel(/^Descripción/);
      await desc.fill(''); await desc.type('Mantenimiento en agencia, llantas nuevas y marchamo al día. Se puede ver en un punto seguro de Motoria.', { delay: 12 });
      await caption(p, 'El vendedor revisa y ajusta el texto', 'Nada se publica sin su confirmación');
      await wait(1200);
      await p.getByRole('button', { name: 'Guardar y continuar' }).click(); await settle(p, 1400);
    });
    await step('equipamiento', async () => {
      await caption(p, 'Paso 3 · Equipamiento y ficha técnica', 'Más de 100 características agrupadas por categoría');
      await wait(1500);
      const pick = async (name) => { const b2 = p.locator('main button', { hasText: new RegExp('^' + name + '$') }).first(); if (await b2.count()) { await b2.scrollIntoViewIfNeeded(); await b2.click(); await wait(350); } };
      const allDia = p.locator('main button', { hasText: /^Al día$/ });
      for (let i = 0; i < Math.min(2, await allDia.count()); i++) { await allDia.nth(i).click(); await wait(400); }
      for (const n of ['Sedán', 'Delantera \\(4x2\\)', 'Gris']) await pick(n);
      await caption(p, 'Paso 3 · Equipamiento', 'Marchamo y RTV al día, carrocería, color y extras');
      for (const n of ['Aire acondicionado', 'Vidrios eléctricos', 'Cierre central', 'Control crucero', 'Volante multifunción']) await pick(n);
      await wait(1200);
      await scrollSlow(p, 0); await wait(900);
      await p.locator('main .m-stepper__btn', { hasText: 'Venta y citas' }).click(); await settle(p, 1200);
    });
    await step('venta y citas', async () => {
      await caption(p, 'Paso 4 · Venta y citas', 'Traspaso con notario aliado y horario para mostrar el vehículo');
      await p.getByLabel(/Incluir el traspaso/).check(); await wait(600);
      await p.getByLabel('Se dividen en partes iguales').check().catch(() => {});
      for (const d of ['lunes', 'martes', 'miércoles', 'jueves', 'viernes', 'sábado']) { const c = p.getByLabel('Disponible el ' + d); await c.scrollIntoViewIfNeeded(); await c.check(); await wait(250); }
      await wait(1500);
      await p.getByRole('button', { name: 'Guardar y continuar' }).click(); await settle(p, 1400);
    });
    await step('fotos', async () => {
      await caption(p, 'Paso 5 · Fotos guiadas', '14 tomas obligatorias; en el celular la cámara muestra la silueta de cada una');
      await wait(2500);
      const inputs = p.locator('main input[type=file]');
      const n = await inputs.count();
      for (let i = 0; i < n; i++) {
        await inputs.nth(i).scrollIntoViewIfNeeded();
        await inputs.nth(i).setInputFiles(slotFiles[i % slotFiles.length]);
        await wait(900);
        if (i === 1) await caption(p, 'Cada foto se valida al subirla', 'Resolución mínima, ángulo correcto (IA) y fotos repetidas');
      }
      await settle(p, 2000);
      const ok = p.getByText(/foto correcta/i).first(); await scrollToEl(p, ok, 200); await wait(2500);
      await p.getByRole('button', { name: 'Continuar' }).last().click(); await settle(p, 1800);
    });
    await step('registro', async () => {
      await caption(p, 'Paso 6 · Registro Nacional', 'La ficha registral se obtiene en línea a partir de la placa');
      await wait(3200);
      await p.getByRole('button', { name: 'Continuar' }).last().click(); await settle(p, 1400);
      await caption(p, 'Ficha registral verificada', 'Marca, modelo, año, gravámenes… y la titularidad');
      await wait(2500);
      const own = p.getByText(/propietario registral/i).first(); await scrollToEl(p, own, 300); await highlight(own);
      await caption(p, '«Usted es el propietario registral»', 'La cédula del perfil coincide con el dueño en el registro');
      await wait(3500);
      await p.getByRole('button', { name: /confirmo que es mi vehículo/i }).click(); await settle(p, 1400);
    });
    await step('enviar', async () => {
      await caption(p, 'Paso 10 · Enviar a revisión', 'Un analista revisa el anuncio antes de publicarlo');
      await wait(2500);
      await p.getByRole('button', { name: 'Enviar a revisión' }).click(); await settle(p, 1500); await wait(2800);
    });
  });

  // 4. Backoffice: publicar, punto seguro y precios
  await chapter(b, 4, 'backoffice-publica', async (p, step) => {
    await card(p, 'Capítulo 4', 'Backoffice: revisión y operación', 'El equipo de Motoria publica el anuncio y prepara puntos seguros y precios de referencia');
    await step('login', () => login(p, BO, 'admin@motoria.demo', 'Backoffice · admin@motoria.demo (ADMIN)'));
    await step('menu', async () => {
      await caption(p, 'Panel del backoffice', 'Menú lateral agrupado por tarea: revisión, operación, aliados, consultas y configuración');
      await wait(3000); await scrollSlow(p, 600); await wait(1200);
      await p.evaluate(() => window.scrollTo({ top: 0, behavior: 'smooth' })); await wait(800);
      const burger = p.getByRole('button', { name: 'Menú' });
      await highlight(burger); await burger.click(); await wait(900);
      await caption(p, 'Menú plegable', 'El botón de hamburguesa deja solo los iconos y da más espacio a las tablas'); await wait(2600);
      await burger.click(); await wait(900);
      await caption(p, 'Cada acción queda en la bitácora de auditoría', 'Y cada sección exige su rol: operación o administración'); await wait(2400);
    });
    await step('publicar', async () => {
      await navLink(p, 'Anuncios');
      await p.getByLabel(/Estado/).selectOption({ label: 'En revisión' }); await settle(p, 1000);
      await caption(p, 'Anuncios en revisión', 'El analista ve la confianza del anuncio y lo publica');
      await wait(2500);
      const pub = p.getByRole('button', { name: 'Publicar' }).first(); await highlight(pub); await wait(800); await pub.click(); await settle(p, 1200);
      await p.getByLabel(/Estado/).selectOption({ label: 'Publicado' }); await settle(p, 1000);
      await caption(p, 'Publicado', 'Ya aparece en la búsqueda del portal'); await wait(2500);
    });
    await step('punto seguro', async () => {
      await navLink(p, 'Puntos seguros');
      await caption(p, 'Puntos seguros', 'Lugares de Motoria donde comprador y vendedor se reúnen');
      await p.getByRole('button', { name: 'Agregar punto seguro' }).click(); await wait(800);
      await p.getByLabel(/^Nombre/).type('Punto Seguro Motoria Escazú', { delay: 30 });
      await p.getByLabel(/^Provincia/).selectOption({ label: 'San José' });
      await p.getByLabel(/^Cantón/).type('Escazú', { delay: 30 });
      await p.getByLabel(/^Dirección/).type('Centro comercial, parqueo nivel 1', { delay: 20 });
      for (const d of ['lunes', 'martes', 'miércoles', 'jueves', 'viernes', 'sábado']) { await p.getByLabel('Abierto el ' + d).check(); await wait(200); }
      await wait(1000); await p.getByRole('button', { name: 'Guardar' }).click(); await settle(p, 1200); await wait(2500);
    });
    await step('precio referencia', async () => {
      await navLink(p, 'Precios de referencia');
      await caption(p, 'Precios de referencia', 'Arranque en frío del precio justo; nunca se editan, se retiran');
      await wait(2000);
      await p.getByRole('button', { name: 'Cargar precio de referencia' }).click(); await wait(900);
      const fillSel = async (re, val) => { const f = p.getByLabel(re).first(); const tag = await f.evaluate((e) => e.tagName); if (tag === 'SELECT') { const o = await f.locator('option').evaluateAll((os, v) => (os.find((x) => x.textContent.trim().toLowerCase() === v.toLowerCase()) || {}).value, val); await f.selectOption(o); } else { await f.fill(val); } await wait(500); };
      await fillSel(/^Marca/, 'Toyota'); await fillSel(/^Modelo/, 'Corolla');
      await fillSel(/^Año/, '2019');
      const set = async (re, v) => { const f = p.getByLabel(re).first(); if (await f.count()) await f.fill(v); };
      await set(/^Kilometraje desde/, '20000'); await set(/^Kilometraje hasta/, '90000');
      await set(/^Precio/, '11800000');
      await set(/^Fuente declarada/, 'Promedio de agencias (demo)');
      const today = new Date(); const iso = (d) => d.toISOString().slice(0, 10);
      const next = new Date(today); next.setFullYear(today.getFullYear() + 1);
      await set(/^Fecha de la fuente/, iso(today)); await set(/^Vigente desde/, iso(today)); await set(/^Vigente hasta/, iso(next));
      await wait(1200); await p.getByRole('button', { name: 'Guardar' }).first().click(); await settle(p, 1200); await wait(2500);
    });
    await step('consumo', async () => {
      await navLink(p, 'Consumo y mantenimiento');
      await caption(p, 'Consumo y mantenimiento', 'El comparador los muestra por marca, modelo y año');
      await p.getByRole('button', { name: 'Cargar dato' }).click(); await wait(800);
      const fillSel = async (re, val) => { const f = p.getByLabel(re).first(); const tag = await f.evaluate((e) => e.tagName); if (tag === 'SELECT') { const o = await f.locator('option').evaluateAll((os, v) => (os.find((x) => x.textContent.trim().toLowerCase() === v.toLowerCase()) || {}).value, val); await f.selectOption(o); } else { await f.fill(val); } await wait(500); };
      await fillSel(/^Marca/, 'Toyota'); await fillSel(/^Modelo/, 'Corolla');
      await p.getByLabel(/^Año desde/).fill('2015'); await p.getByLabel(/^Año hasta/).fill('2022');
      await p.getByLabel(/Consumo/).fill('15'); await p.getByLabel(/Mantenimiento por año/).fill('350000');
      await p.getByLabel(/^Fuente declarada/).fill('Manual del fabricante (demo)');
      await p.getByLabel(/^Fecha de la fuente/).fill('2026-11-01');
      await wait(1000); await p.getByRole('button', { name: 'Guardar' }).first().click(); await settle(p, 1200); await wait(2500);
    });
  });

  // 5. Certificación pagada
  await chapter(b, 5, 'vendedor-certifica', async (p, step) => {
    await card(p, 'Capítulo 5', 'Certificar el anuncio', 'Inspección con IA sobre las fotos del vendedor, revisada por un analista · cobro en línea');
    await step('login', () => login(p, PORTAL, 'vendedor@motoria.demo', 'Sesión del vendedor'));
    await step('certificar', async () => {
      await nav(p, '/my-listings');
      await caption(p, 'Mis anuncios', 'El Toyota ya está publicado'); await wait(2200);
      const row = p.getByRole('row', { name: /Toyota Corolla 2019/ }).first();
      await highlight(row); await wait(900);
      await row.getByRole('link', { name: 'Certificar' }).click(); await settle(p, 1200);
      await caption(p, 'Dos modalidades', 'Con sus fotos (₡25 000, nivel Inspección IA) o en un taller aliado (₡45 000, Certificado Motoria)');
      await wait(4000);
      await p.getByRole('checkbox').first().check(); await wait(800);
      await p.getByRole('button', { name: 'Pedir esta certificación' }).first().click(); await settle(p, 1500);
    });
    await step('pagar', async () => {
      await caption(p, 'Cobro de la tarifa', 'Pasarela en modo de prueba: no se cobra dinero real');
      await wait(3200);
      await p.getByRole('button', { name: 'Pagar (simulado)' }).click();
      await caption(p, 'Pago confirmado por webhook firmado', 'La inspección arranca sola: la IA analiza las 14 fotos');
      await p.getByText(/pago recibido/i).first().waitFor({ timeout: 20000 });
      await settle(p, 800); await wait(3200);
    });
  });

  // 6. Backoffice: inspección con IA
  await chapter(b, 6, 'backoffice-inspeccion', async (p, step) => {
    await card(p, 'Capítulo 6', 'Inspección con IA', 'El modelo de visión propone daños y nivel; el analista decide');
    await step('login', () => login(p, BO, 'admin@motoria.demo', 'Backoffice · analista'));
    await step('bandeja', async () => {
      await navLink(p, 'Inspecciones');
      await caption(p, 'Bandeja de inspecciones', 'Modalidad, nivel propuesto, confianza y motivo de revisión'); await wait(3000);
      await p.locator('main a[href^="/inspections/"]').first().click(); await settle(p, 1500);
    });
    await step('detalle', async () => {
      await caption(p, 'Resultado del modelo de visión', 'Placa, VIN, odómetro y daños por panel, con su severidad'); await wait(3500);
      await scrollSlow(p, 700); await caption(p, 'Las 14 fotos, con su verificación', 'Ángulo, calidad y detección de fotos reutilizadas'); await wait(3500);
      const lv = p.getByLabel('Nivel a otorgar'); await scrollToEl(p, lv, 320);
      await lv.selectOption({ index: 1 }); await wait(500);
      await p.getByLabel('Notas de la decisión').type('Fotos completas y nítidas; sin daños relevantes.', { delay: 25 });
      await caption(p, 'Decisión del analista', 'Aprobar, pedir un nuevo análisis o rechazar con motivo'); await wait(1500);
      const ap = p.getByRole('button', { name: 'Aprobar' }); await highlight(ap); await wait(700); await ap.click(); await settle(p, 1500);
      await scrollSlow(p, 0); await caption(p, 'Inspección completada', 'El anuncio luce el sello «Inspección IA» por 90 días'); await wait(3000);
    });
  });

  // 7. Comprador con cuenta: asistente, ficha certificada y cita
  await chapter(b, 7, 'comprador-cita', async (p, step) => {
    await card(p, 'Capítulo 7', 'El comprador', 'Asistente de compra, ficha certificada con precio justo y cita en un punto seguro');
    await step('login', () => login(p, PORTAL, 'comprador@motoria.demo', 'comprador@motoria.demo'));
    await step('asistente', async () => {
      await navLink(p, 'Asistente de compra').catch(() => nav(p, '/assistant'));
      await caption(p, 'Asistente de compra', 'Presupuesto, uso y prioridades; ningún anuncio sube por ser patrocinado');
      await p.getByLabel(/Presupuesto máximo/).type('13000000', { delay: 60 });
      await p.getByLabel(/Uso principal/).selectOption({ label: 'Ciudad' }).catch(() => {});
      for (const n of ['Certificado', 'Bajo consumo']) await p.getByLabel(n, { exact: true }).check().catch(() => {});
      await wait(800); await p.getByRole('button', { name: 'Ver recomendaciones' }).click(); await settle(p, 1800);
      const rec = p.getByText(/^Recomendaciones$/).first(); await scrollToEl(p, rec, 120);
      await caption(p, 'Recomendaciones explicadas', 'Cada puesto dice por qué: precio justo, kilometraje, certificación…'); await wait(4000);
      await scrollSlow(p, (await p.evaluate(() => scrollY)) + 600); await wait(2500);
    });
    await step('ficha', async () => {
      await nav(p, '/listings/' + state.listingId);
      await caption(p, 'El Toyota del vendedor', 'Publicado, con fotos guiadas y sello de inspección'); await wait(3200);
      const fair = p.getByText(/precio justo estimado/i).first(); await scrollToEl(p, fair);
      await caption(p, 'Precio justo', 'Ahora tiene datos: el precio de referencia que cargó el backoffice'); await wait(3500);
      const ins = p.getByText(/inspección certificada/i).first(); await scrollToEl(p, ins);
      await caption(p, 'Inspección IA vigente', 'Con enlace al informe de inspección'); await wait(3000);
      const rep = p.getByRole('link', { name: /informe de inspección/i }).first();
      if (await rep.count()) { await rep.click(); await settle(p, 1500); await caption(p, 'Informe de inspección', 'Lo que revisó la IA y lo que decidió el analista'); await wait(3500); await scrollSlow(p, 700); await wait(2000); await p.goBack(); await settle(p, 1200); }
    });
    await step('cita', async () => {
      await scrollSlow(p, 0);
      const ag = p.getByRole('button', { name: /Agendar cita/ }); await highlight(ag); await wait(600); await ag.click(); await settle(p, 1000);
      await caption(p, 'Agendar una cita', 'En un punto seguro; no se comparten teléfonos hasta que Motoria confirma');
      await wait(2000);
      const sp = p.getByLabel(/Punto Seguro Motoria Escazú/).first(); if (await sp.count()) { await sp.check().catch(() => sp.click()); await settle(p, 1200); }
      const day = p.locator('main').getByRole('radio').nth(1); if (await day.count()) { await day.check().catch(() => {}); await wait(600); }
      const slot = p.locator('main button', { hasText: /^\d{1,2}:\d{2}/ }).first(); if (await slot.count()) { await slot.click(); await wait(600); }
      await wait(1500);
      await p.getByRole('button', { name: 'Solicitar la cita' }).click(); await settle(p, 1500);
      await caption(p, 'Cita solicitada', 'Queda pendiente de confirmación por Motoria'); await wait(3000);
    });
    await step('mis citas', async () => {
      await nav(p, '/my-appointments');
      await caption(p, 'Mis citas', 'Como comprador y como vendedor, en hora de Costa Rica'); await wait(3500);
    });
  });

  // 8. Backoffice: confirmar la cita
  await chapter(b, 8, 'backoffice-citas', async (p, step) => {
    await card(p, 'Capítulo 8', 'Coordinación de citas', 'El equipo confirma, propone otra hora o cancela con motivo');
    await step('login', () => login(p, BO, 'backoffice@motoria.demo', 'backoffice@motoria.demo (BACKOFFICE)'));
    await step('confirmar', async () => {
      await navLink(p, 'Citas');
      await caption(p, 'Citas vigentes', 'Comprador, vendedor, vehículo, punto seguro y hora'); await wait(3000);
      const c = p.getByRole('button', { name: /^Confirmar/ }).first(); await highlight(c); await wait(800); await c.click(); await settle(p, 1200);
      const again = p.getByRole('button', { name: /^Confirmar/ }).first(); if (await again.count() && await again.isVisible()) { await again.click().catch(() => {}); await settle(p, 1000); }
      await caption(p, 'Cita confirmada', 'Ahora sí se comparten los datos de contacto entre las partes'); await wait(3200);
    });
  });

  // 9. Vendedor: ve la cita confirmada
  await chapter(b, 9, 'vendedor-cita', async (p, step) => {
    await card(p, 'Capítulo 9', 'El vendedor recibe la cita', 'Y si la venta se concreta, el traspaso lo hace un notario aliado');
    await step('login', () => login(p, PORTAL, 'vendedor@motoria.demo', 'Sesión del vendedor'));
    await step('citas', async () => {
      await nav(p, '/my-appointments');
      const vend = p.getByRole('button', { name: 'Como vendedor' }); if (await vend.count()) { await vend.click(); await settle(p, 1000); }
      await caption(p, 'Mis citas · como vendedor', 'Confirmada, con punto seguro, hora y contacto del comprador'); await wait(4000);
    });
    await step('traspasos', async () => {
      await nav(p, '/my-transfers');
      await caption(p, 'Mis traspasos', 'Un notario aliado e independiente hace la escritura y la inscripción'); await wait(3200);
    });
  });

  // 10. Aliados y notarios
  await chapter(b, 10, 'aliados', async (p, step) => {
    await card(p, 'Capítulo 10', 'Red de aliados y notarios', 'Talleres, autolavados y notarías se afilian desde el portal');
    await step('login', () => login(p, PORTAL, 'comprador@motoria.demo', 'comprador@motoria.demo'));
    await step('identidad comprador', async () => {
      await nav(p, '/profile');
      await caption(p, 'Para vender, la compradora verifica su identidad', 'Primero registra su cédula en el perfil');
      await p.getByLabel(/Tipo de identificación/).selectOption({ label: 'Cédula física' });
      await p.getByLabel(/Número de identificación/).type('205550555', { delay: 70 });
      await p.getByRole('button', { name: 'Guardar' }).click(); await settle(p, 1000); await wait(1200);
      await nav(p, '/identity');
      await p.getByRole('button', { name: 'Obtener mi código' }).click(); await settle(p, 1200);
      const txt = await p.locator('main').innerText();
      const code = (txt.match(/código de verificación[\s\S]*?\b([A-Z0-9]{6})\b/) || [])[1] || 'DEMO00';
      await caption(p, 'Código de un solo uso: ' + code, 'Se escribe en un papel y aparece en la selfie junto al documento');
      await wait(3000);
      const imgs = await makeIdImages(b, path.join(OUT, 'id'), code);
      const ins = p.locator('main input[type=file]');
      for (const [i, k] of ['front', 'back', 'selfie'].entries()) { await ins.nth(i).scrollIntoViewIfNeeded(); await ins.nth(i).setInputFiles(imgs[k]); await wait(1500); }
      await caption(p, 'Documento por ambos lados y selfie', 'Imágenes ficticias del demo, marcadas como tales');
      await wait(2000);
      await p.getByRole('button', { name: 'Enviar para revisión' }).click(); await settle(p, 1200);
      await scrollSlow(p, 0); await caption(p, 'Verificación en revisión', 'La decide un analista en el backoffice'); await wait(2800);
    });
    await step('aliado', async () => {
      await nav(p, '/partners/apply');
      await caption(p, 'Afiliación de aliados', 'Toman fotos certificadas y hacen la revisión mecánica');
      const f = async (re, v) => { const el = p.getByLabel(re).first(); await el.type(v, { delay: 18 }); };
      await f(/^Nombre legal/, 'Taller La Sabana S.A.'); await f(/^Cédula jurídica/, '3101123456');
      await p.getByLabel(/^Tipo/).first().selectOption({ label: 'Taller' }).catch(() => {});
      await f(/^Dirección/, '200 m norte del Parque La Sabana');
      await f(/^Latitud/, '9.9370'); await f(/^Longitud/, '-84.1000');
      await f(/^Teléfono/, '+50622223333'); await f(/^Correo/, 'taller@example.com');
      for (const n of ['Sesión de fotos certificada', 'Revisión mecánica con escáner']) await p.getByLabel(n).check().catch(() => {});
      await scrollSlow(p, 900); await wait(1500);
      await p.getByRole('button', { name: 'Enviar solicitud' }).click(); await settle(p, 1500);
      await caption(p, 'Solicitud enviada', 'Un administrador revisa documentos y capacitación antes de activarlo'); await wait(3000);
    });
    await step('notario', async () => {
      await nav(p, '/notary');
      await caption(p, 'Notarios', 'Solicitud en 7 pasos: Colegio de Abogados, firma digital, póliza y documentos'); await wait(3800);
    });
  });

  // 11. Vendedor: destacar el anuncio y compartirlo
  await chapter(b, 11, 'vendedor-destaca', async (p, step) => {
    await card(p, 'Capítulo 11', 'Destacar y compartir', 'Plan pagado de 7 o 15 días · franja de destacados · vista previa al compartir');
    await step('login', () => login(p, PORTAL, 'vendedor@motoria.demo', 'Sesión del vendedor'));
    await step('destacar', async () => {
      await nav(p, '/my-listings');
      await caption(p, 'Mis anuncios', 'Cada anuncio publicado se puede destacar'); await wait(2200);
      const row = p.getByRole('row', { name: /Toyota Corolla 2019/ }).first();
      await highlight(row); await wait(900);
      await row.getByRole('link', { name: 'Destacar' }).click(); await settle(p, 1200);
      await caption(p, 'Qué incluye', 'Lugar en la franja «Destacados», rótulo en la tarjeta y una publicación en las redes de Motoria'); await wait(4200);
      const plan = p.getByText('Destacado 7 días').first(); await highlight(plan); await plan.click(); await wait(900);
      await caption(p, 'Destacado 7 días · ₡9 900', 'El orden de los resultados no cambia: el destacado va en su propia franja'); await wait(2600);
      await p.getByRole('checkbox').first().check(); await wait(700);
      await p.getByRole('button', { name: 'Destacar y pagar' }).click(); await settle(p, 1500);
    });
    await step('pagar', async () => {
      await caption(p, 'Cobro de la tarifa', 'Pasarela en modo de prueba: no se cobra dinero real'); await wait(2800);
      await p.getByRole('button', { name: 'Pagar (simulado)' }).click();
      await p.getByText(/pago recibido/i).first().waitFor({ timeout: 20000 }); await settle(p, 800);
      await caption(p, 'Pago confirmado', 'El anuncio queda destacado 7 días y se preparan las piezas para redes'); await wait(3000);
    });
    await step('vigente', async () => {
      await nav(p, '/my-listings');
      const row = p.getByRole('row', { name: /Toyota Corolla 2019/ }).first();
      await row.getByRole('link', { name: 'Destacar' }).click(); await settle(p, 1200);
      await caption(p, 'Destacado vigente', 'Un plan nuevo empezaría cuando termine el actual'); await wait(3200);
    });
    await step('portada', async () => {
      await p.goto(PORTAL + '/'); await settle(p, 1200);
      const strip = p.getByText('Destacados', { exact: true }).first(); await strip.waitFor({ timeout: 15000 }); await scrollToEl(p, strip, 120);
      await caption(p, 'Franja «Destacados» en la portada', 'También aparece arriba de los resultados de búsqueda'); await wait(3500);
      await p.locator('a[href^="/listings/"]').filter({ hasText: 'Toyota Corolla 2019' }).first().click(); await settle(p, 1400);
      await caption(p, 'Rótulo «Destacado» en la ficha', 'Y botones para compartir por WhatsApp, Facebook, X o copiando el enlace'); await wait(2500);
      const share = p.getByText(/compartir/i).first(); if (await share.count()) { await scrollToEl(p, share, 300); await highlight(share); }
      await wait(3200);
    });
    await step('vista previa', async () => {
      await card(p, 'Al compartir el enlace', 'Vista previa con foto y datos', 'WhatsApp, Facebook, Telegram o X leen la etiqueta Open Graph del anuncio:<br>título, precio, año, kilometraje, provincia y la foto de frente', 4200);
    });
  });

  // 12. Backoffice: piezas para Instagram, Facebook y TikTok
  await chapter(b, 12, 'backoffice-redes', async (p, step) => {
    await card(p, 'Capítulo 12', 'Redes sociales', 'Cada destacado pagado genera piezas para Instagram, Facebook y TikTok<br>Nada se publica sin la aprobación de una persona');
    await step('login', () => login(p, BO, 'backoffice@motoria.demo', 'backoffice@motoria.demo (BACKOFFICE)'));
    await step('bandeja', async () => {
      await navLink(p, 'Redes sociales');
      await caption(p, 'Piezas para redes', 'Una por red: Instagram y Facebook en 4:5, TikTok en 9:16'); await wait(3500);
      const row = p.getByRole('row', { name: /Instagram/ }).first(); await highlight(row); await wait(900);
      await row.getByRole('link', { name: 'Abrir' }).click();
      await settle(p, 1500);
    });
    await step('detalle', async () => {
      const regen = p.getByRole('button', { name: 'Regenerar imágenes' });
      if (await p.getByText('Sin imágenes todavía').count()) { await regen.click(); await settle(p, 4000); }
      await caption(p, 'Carrusel generado por Motoria', 'Portada con precio y datos, fotos de venta y tarjeta de cierre con el enlace'); await wait(2500);
      const next = p.getByRole('button', { name: /siguiente|next/i }).first();
      for (let i = 0; i < 8; i++) { if (await next.count()) { await next.click().catch(() => {}); await wait(700); } }
      await caption(p, 'Nunca salen el VIN, el odómetro, el motor ni las llantas', 'Solo los ángulos que venden el carro'); await wait(3000);
      const text = p.getByLabel('Texto de la publicación'); await highlight(text);
      await caption(p, 'Texto con precio, datos, enlace y hashtags', 'El equipo lo puede corregir antes de aprobar'); await wait(3500);
      const ap = p.getByRole('button', { name: /^Aprobar/ }).first(); await highlight(ap); await wait(800); await ap.click(); await settle(p, 1500);
      await caption(p, 'Pieza aprobada', 'Con las cuentas conectadas se publica por la API de Meta o TikTok; si no, a mano'); await wait(3200);
      const url = p.locator('input[type="url"], input[name*="url" i]').first();
      if (await url.count()) {
        await scrollToEl(p, url, 300);
        await url.type('https://www.instagram.com/p/MOTORIA-DEMO/', { delay: 20 });
        await p.getByRole('button', { name: 'Marcar como publicada' }).click(); await settle(p, 1500);
        await scrollSlow(p, 0);
        await caption(p, 'Publicada', 'Queda el enlace, quién la aprobó y quién la publicó'); await wait(3200);
      }
    });
  });

  // 13. Comprador: guardar favoritos y crear alertas
  await chapter(b, 13, 'comprador-guarda', async (p, step) => {
    await card(p, 'Capítulo 13', 'Guardar y recibir avisos', 'Favoritos con aviso de «Bajó de precio» y alertas de búsqueda');
    await step('login', () => login(p, PORTAL, 'comprador@motoria.demo', 'Sesión del comprador'));
    await step('alerta', async () => {
      await nav(p, '/search?brand=Toyota');
      await caption(p, 'Una búsqueda que vale la pena repetir', 'Toyota, con los filtros que el comprador eligió'); await wait(2600);
      const create = p.getByRole('button', { name: 'Crear alerta' }).first(); await highlight(create); await wait(800); await create.click(); await wait(900);
      const name = p.getByLabel('Nombre de la alerta'); await name.fill(''); await name.type('Toyota para la familia', { delay: 40 });
      await caption(p, 'Crear alerta', 'Cada 15 minutos revisamos si se publicó algo nuevo que calce'); await wait(2200);
      await p.getByRole('button', { name: 'Guardar alerta' }).click(); await settle(p, 1200); await wait(1800);
    });
    await step('favorito', async () => {
      await nav(p, '/listings/19214cf5-e06b-531a-9557-9c023cfad35b');
      await caption(p, 'Guardar en favoritos', 'Con el corazón de la ficha o de la tarjeta'); await wait(2000);
      const heart = p.getByRole('button', { name: /Guardar en favoritos/ }).first(); await highlight(heart); await wait(800); await heart.click(); await settle(p, 900);
      await caption(p, 'Guardado', 'Si el vendedor baja el precio, le avisamos'); await wait(2500);
    });
    await step('listas', async () => {
      await nav(p, '/favorites'); await caption(p, 'Favoritos', 'Los carros que guardó, siempre a mano'); await wait(3000);
      await nav(p, '/alerts'); await caption(p, 'Alertas de búsqueda', 'Pausar, renombrar o eliminar · máximo 10'); await wait(3200);
    });
  });

  // 14. Vendedor: vigente hasta la venta, precio, estadísticas, referidos e importar
  await chapter(b, 14, 'vendedor-vigencia', async (p, step) => {
    await card(p, 'Capítulo 14', 'Su anuncio, vigente hasta que lo venda', 'Sin vencimientos: cada 30 días un «¿sigue disponible?» de un clic<br>Estadísticas, cambio de precio, referidos e importar desde otro sitio');
    await step('login', () => login(p, PORTAL, 'vendedor@motoria.demo', 'Sesión del vendedor'));
    await step('avisos', async () => {
      await nav(p, '/notifications');
      await caption(p, 'Notificaciones', 'En la campana, y por correo si lo tiene activado'); await wait(2600);
      const item = p.getByText(/sigue disponible\?/).first(); if (await item.count()) { await highlight(item); }
      await caption(p, '«¿Sigue disponible?»', 'El correo trae dos botones: «Sí, sigue disponible» y «Ya lo vendí»'); await wait(3600);
    });
    await step('reactivar', async () => {
      await nav(p, '/my-listings');
      const row = p.getByRole('row', { name: /Ford Escape 2017/ }).first(); await scrollToEl(p, row, 300); await highlight(row);
      await caption(p, 'Si no responde, se pausa: no se borra', 'Deja de salir en la búsqueda hasta que lo reactive'); await wait(3400);
      const re = row.getByRole('button', { name: 'Reactivar' }); await highlight(re); await wait(700); await re.click(); await settle(p, 1200);
      await caption(p, 'Reactivado con un clic', 'Vuelve a la búsqueda con todo lo que tenía'); await wait(2600);
    });
    await step('precio', async () => {
      const row = p.getByRole('row', { name: /Honda Civic 2013/ }).first(); await scrollToEl(p, row, 300); await highlight(row);
      await row.getByRole('button', { name: 'Cambiar precio' }).click(); await wait(900);
      await caption(p, 'Cambiar el precio', 'Si baja, avisamos a quienes lo guardaron y la tarjeta dice «Bajó de precio» 14 días'); await wait(2800);
      const input = p.getByLabel(/Precio nuevo/); await input.fill(''); await input.type('8200000', { delay: 60 }); await wait(800);
      await p.getByRole('button', { name: 'Guardar precio' }).click(); await settle(p, 1200);
      await caption(p, 'Precio actualizado', 'Queda el precio anterior a la vista: «Antes ₡8 700 000»'); await wait(3000);
    });
    await step('estadisticas', async () => {
      const row = p.getByRole('row', { name: /Honda Civic 2013/ }).first();
      await row.getByRole('link', { name: 'Estadísticas' }).click(); await settle(p, 1400);
      await caption(p, 'Estadísticas del anuncio', 'Vistas por día, personas que lo guardaron y comparación con carros similares'); await wait(3200);
      await scrollSlow(p, 600); await caption(p, 'Sugerencia de precio', 'Dónde está su precio frente al rango recomendado'); await wait(3200);
    });
    await step('referidos', async () => {
      await nav(p, '/referrals');
      await caption(p, 'Referidos', 'Cuando alguien que usted invitó publica, gana 7 días de destacado gratis'); await wait(3600);
    });
    await step('importar', async () => {
      await nav(p, '/sell');
      const sum = p.getByText('¿Ya lo tiene publicado en otro lado? Pegue el texto').first(); await sum.click(); await wait(800);
      await caption(p, '¿Ya lo tiene publicado en otro lado?', 'Pegue el texto: Motoria no visita enlaces ni copia de otros sitios'); await wait(2200);
      const ta = p.getByLabel('Texto del anuncio');
      await ta.fill('Vendo Toyota RAV4 2019 automática, gasolina, 62.000 km. Precio ₡15.900.000 conversable. Estoy en Cartago. Más fotos en https://otro-sitio.example/123');
      await wait(900);
      await p.getByRole('button', { name: 'Analizar texto' }).click(); await settle(p, 1200);
      const found = p.getByText('Esto encontramos').first(); if (await found.count()) { await scrollToEl(p, found, 200); await highlight(found); }
      await caption(p, 'Esto encontramos', 'Precio, kilometraje, provincia y más quedan pre-llenados para revisar'); await wait(3800);
    });
  });

  // 15. Comprador: el aviso de «Bajó de precio»
  await chapter(b, 15, 'comprador-avisos', async (p, step) => {
    await card(p, 'Capítulo 15', 'Bajó de precio', 'El comprador recibe el aviso del carro que guardó');
    await step('login', () => login(p, PORTAL, 'comprador@motoria.demo', 'Sesión del comprador'));
    await step('aviso', async () => {
      const bell = p.getByRole('link', { name: /Notificaciones/ }).first(); await highlight(bell); await wait(1200);
      await nav(p, '/notifications');
      const item = p.getByText(/Bajó de precio/).first(); await highlight(item);
      await caption(p, 'Bajó de precio: Honda Civic 2013', 'De ₡8 700 000 a ₡8 200 000'); await wait(3200);
      await item.click().catch(() => {}); await settle(p, 1400);
      await caption(p, 'La ficha muestra el precio anterior', 'Rótulo «Bajó de precio» durante 14 días'); await wait(3200);
      await nav(p, '/favorites'); await caption(p, 'También en Favoritos', 'Y en las tarjetas de búsqueda'); await wait(3000);
    });
  });

  // 16. Backoffice: resumen semanal para redes
  await chapter(b, 16, 'backoffice-resumen', async (p, step) => {
    await card(p, 'Capítulo 16', 'Resúmenes para redes', 'Contenido orgánico semanal: certificados, bajo presupuesto o nuevos de la semana<br>También se preparan solos cada lunes, y una persona los aprueba');
    await step('login', () => login(p, BO, 'backoffice@motoria.demo', 'backoffice@motoria.demo (BACKOFFICE)'));
    await step('crear', async () => {
      await navLink(p, 'Redes sociales');
      const box = p.locator('form').filter({ has: p.getByRole('button', { name: 'Crear resumen' }) }).first();
      await scrollToEl(p, box, 300); await highlight(box);
      await box.getByLabel('Tema').selectOption({ label: 'Certificados de la semana' }); await wait(700);
      await caption(p, 'Crear resumen', 'Hasta 5 anuncios reales del tema elegido'); await wait(2200);
      await box.getByRole('button', { name: 'Crear resumen' }).click(); await settle(p, 1500);
    });
    await step('carrusel', async () => {
      const regen = p.getByRole('button', { name: 'Regenerar imágenes' });
      if (await p.getByText('Sin imágenes todavía').count()) { await regen.click(); await settle(p, 5000); }
      await caption(p, 'Carrusel del resumen', 'Portada con la lista, una foto por carro y cierre con el enlace'); await wait(2500);
      const next = p.getByRole('button', { name: /siguiente|next/i }).first();
      for (let i = 0; i < 7; i++) { if (await next.count()) { await next.click().catch(() => {}); await wait(800); } }
      await caption(p, 'Nada se publica sin aprobación', 'Igual que las piezas de los destacados'); await wait(3000);
    });
  });

  // 17. Backoffice: el resto de herramientas
  await chapter(b, 17, 'backoffice-herramientas', async (p, step) => {
    await card(p, 'Capítulo 17', 'Más herramientas del backoffice', 'Aliados, cobros, consulta de personas, catálogo, protocolo de fotos y trazabilidad');
    await step('login', () => login(p, BO, 'admin@motoria.demo', 'Backoffice · admin'));
    const visit = async (link, title, sub, ms = 3200, extra) => { await step(link, async () => { await navLink(p, link); await caption(p, title, sub); await wait(ms); if (extra) await extra(); }); };
    await visit('Identidad', 'Verificación de identidad', 'Código, documento, selfie y consulta al registro de personas', 3000, async () => {
      for (const n of ['Ver Selfie con documento y código', 'Ver Documento: frente']) { const v = p.getByRole('button', { name: n }); if (await v.count()) { await v.click(); await settle(p, 1200); } }
      await caption(p, 'El analista compara rostro, documento y código', 'Cada vista de una imagen queda registrada'); await scrollSlow(p, 500); await wait(3000);
      const ap = p.getByRole('button', { name: 'Aprobar identidad' }); await scrollToEl(p, ap, 400); await highlight(ap); await wait(800); await ap.click(); await settle(p, 1200);
      await caption(p, 'Identidad aprobada', 'La compradora ya puede publicar anuncios'); await wait(2500);
    });
    await visit('Aliados', 'Aliados', 'Aprobar, suspender y administrar la red', 1800, async () => {
      const open = p.locator('main a[href^="/partners/"]').first(); if (await open.count()) { await open.click(); await settle(p, 1200); await caption(p, 'Solicitud del taller', 'Datos, ubicación, capacidad y servicios'); await wait(3000);
        for (const n of [/Documentos verificados/, /Capacitación en el protocolo/]) await p.getByLabel(n).check().catch(() => {});
        const ap = p.getByRole('button', { name: /Aprobar el aliado/ }); await scrollToEl(p, ap, 400); await highlight(ap); await wait(800); await ap.click().catch(() => {}); await settle(p, 1200);
        await caption(p, 'Aliado activo', 'Ya puede recibir sesiones de fotos e inspecciones'); await wait(2500); }
    });
    await visit('Cobros', 'Cobros', 'Tarifas cobradas en línea; solo el ADMIN reembolsa', 3500);
    await visit('Consulta de personas', 'Consulta de personas', 'A quién pertenece un documento, con motivo y bitácora', 2000, async () => {
      await p.getByLabel(/Número de documento/).type('100000001', { delay: 50 });
      await p.getByLabel(/Motivo de la consulta/).type('Revisión de la verificación de un vendedor', { delay: 15 });
      await p.getByRole('button', { name: 'Consultar' }).click(); await settle(p, 1500); await wait(3000);
    });
    await visit('Precios justos y recomendaciones', 'Trazabilidad del precio justo', 'Cada estimación y recomendación queda registrada tal como se entregó', 3200, async () => { await scrollSlow(p, 700); await wait(2000); });
    await visit('Catálogo de vehículos', 'Catálogo de vehículos', 'Marcas, modelos y versiones con los códigos oficiales', 3200);
    await visit('Protocolo de fotos', 'Protocolo de fotos', 'Qué tomas se piden, en qué orden y cuáles son obligatorias', 3000);
    await visit('Lista mecánica', 'Lista de revisión mecánica', 'Los puntos que revisa el taller y cuáles impiden el Certificado', 3000);
    await visit('Traspasos', 'Traspasos', 'Asignación de notarios con habilitación y póliza vigentes', 2800);
    await visit('Informes registrales', 'Informes registrales', 'Si no hay consulta en línea, la IA lee el PDF y el analista confirma', 2800);
  });

  // 18. Comprador: perfil financiero mínimo, simulador por banco, amortización y solicitud de precalificación
  const WRANGLER = '/listings/7fbc59dd-384c-5e23-a650-bfc23c84d53d';
  const bankCard = (p, title) => p.locator('.m-card').filter({ hasText: title }).first();
  await chapter(b, 18, 'comprador-credito', async (p, step) => {
    await card(p, 'Capítulo 18', 'Estudio crediticio', 'Perfil financiero mínimo, cuota y capacidad de endeudamiento en cada banco, tabla de amortización y precalificación');
    await step('login', () => login(p, PORTAL, 'comprador@motoria.demo', 'Sesión de la compradora'));
    await step('simulador-sin-perfil', async () => {
      await nav(p, WRANGLER);
      const link = p.getByRole('link', { name: 'Calcular cuota' }).first(); await scrollToEl(p, link, 300);
      await caption(p, 'Financiamiento en la ficha', 'Cada anuncio calcula la cuota con los bancos aliados'); await highlight(link); await wait(2200);
      await link.click(); await settle(p, 1500);
      await caption(p, 'Simulador de crédito', 'Prima y plazo · una tarjeta por cada línea de crédito, con sus condiciones'); await wait(3000);
      await scrollSlow(p, 700); await wait(2200);
      await caption(p, 'Condiciones de cada banco', 'Prima mínima, plazo, antigüedad del carro, monto: si no se cumplen, lo dice'); await wait(2600);
      await scrollSlow(p, 0);
      const cta = p.getByRole('link', { name: 'Completar mi perfil financiero' }).first(); await highlight(cta); await wait(800);
      await caption(p, '¿Le alcanza la cuota?', 'Para saberlo, pedimos lo mínimo: ingresos, gastos y deudas'); await wait(2400);
    });
    await step('consentimiento', async () => {
      await nav(p, '/consents');
      const grant = p.locator('.m-card').filter({ hasText: 'Envío a entidades financieras' }).getByRole('button', { name: 'Otorgar' });
      await scrollToEl(p, grant, 300); await caption(p, 'Consentimiento', 'Solo se comparte con el banco que ella elija, cuando lo pida'); await highlight(grant); await wait(1800);
      await grant.click(); await settle(p, 1000); await wait(1500);
    });
    await step('perfil', async () => {
      await nav(p, '/credit/profile');
      await caption(p, 'Mi perfil financiero', 'Solo lo necesario para la capacidad de endeudamiento · nada de edad, sexo ni estado civil'); await wait(2800);
      const fill = async (label, v) => { const f = p.getByLabel(new RegExp('^' + label)).first(); await f.fill(''); await f.type(v, { delay: 35 }); };
      await fill('Ingreso neto mensual', '850000');
      await fill('Otros ingresos mensuales', '50000');
      await fill('Gastos mensuales', '420000');
      await fill('Pagos mensuales de deudas actuales', '60000');
      await p.getByLabel(/^Tipo de ingreso/).first().selectOption('SALARIED').catch(() => {});
      await fill('Meses en su trabajo o actividad actual', '30');
      await wait(800);
      const save = p.getByRole('button', { name: 'Guardar perfil' }); await highlight(save); await wait(700); await save.click(); await settle(p, 1200);
      await caption(p, 'Perfil guardado', 'Ingreso total, gastos y deudas, y lo que le queda cada mes'); await scrollSlow(p, 500); await wait(3000); await scrollSlow(p, 0);
    });
    await step('capacidad', async () => {
      await nav(p, WRANGLER + '/financing'); await wait(1500);
      await caption(p, 'Ahora con su capacidad', 'Con 20 % de prima, la cuota supera lo que su presupuesto permite'); await scrollSlow(p, 520); await wait(3600);
      await caption(p, 'La prima que le haría falta', 'El tope de endeudamiento del banco y lo que le queda del presupuesto: gana el menor'); await wait(3000);
      await scrollSlow(p, 0);
      const down = p.getByLabel(/^Prima/).first(); await highlight(down); await down.fill(''); await down.type('12000000', { delay: 40 }); await settle(p, 1800);
      await caption(p, 'Con ₡12 000 000 de prima', 'Ahora la cuota le alcanza en los tres bancos'); await wait(1500);
    });
    await step('comparativa', async () => {
      const table = p.getByRole('table', { name: 'Comparativa de financiamientos' }); await scrollToEl(p, table, 260);
      await caption(p, 'Comparativa de financiamientos', 'Todos los bancos lado a lado, con la misma prima y el mismo plazo'); await highlight(table); await wait(3600);
      await caption(p, 'Menor cuota y menor costo total', 'El crédito en dólares se compara con el tipo de cambio de referencia'); await wait(3200);
      await p.getByLabel('Ordenar por').selectOption('creditCost'); await wait(1200);
      await caption(p, 'Ordenar por costo del crédito', 'Intereses más comisión: lo que realmente cuesta cada opción'); await wait(3200);
      await scrollSlow(p, 1100); await wait(1500);
    });
    await step('amortizacion', async () => {
      const aurora = bankCard(p, 'Banco Aurora (demo) · Prendario en colones'); await scrollToEl(p, aurora, 160);
      const btn = aurora.getByRole('button', { name: 'Ver tabla de amortización' }); await highlight(btn); await wait(800); await btn.click(); await settle(p, 1200);
      await caption(p, 'Tabla de amortización', 'Sistema francés: cuota fija, interés, abono a capital y saldo de cada mes'); await wait(3200);
      await p.locator('.m-dialog__body').evaluate((d) => d.scrollTo({ top: d.scrollHeight, behavior: 'smooth' })).catch(() => {}); await wait(2800);
      await p.locator('.m-dialog__footer').getByRole('button', { name: 'Cerrar' }).click(); await wait(600);
    });
    await step('solicitar', async () => {
      const aurora = bankCard(p, 'Banco Aurora (demo) · Prendario en colones'); await scrollToEl(p, aurora, 160);
      const apply = aurora.getByRole('button', { name: 'Solicitar precalificación' }); await highlight(apply); await wait(800); await apply.click(); await wait(900);
      await caption(p, 'Solicitar precalificación', 'Exige identidad verificada · se envía solo a ese banco'); await wait(3000);
      await p.getByRole('button', { name: 'Enviar solicitud' }).click(); await settle(p, 1500);
      await caption(p, 'Mis solicitudes de crédito', 'Enviada al Banco Aurora · el banco decide'); await wait(3200);
    });
  });

  // 19. Banco: ve la solicitud con el presupuesto, preaprueba con condiciones y administra sus líneas de crédito
  await chapter(b, 19, 'banco-decide', async (p, step) => {
    await card(p, 'Capítulo 19', 'Portal del banco', 'El banco carga sus condiciones, estudia la solicitud y decide');
    await step('login', () => login(p, PORTAL, 'banco@motoria.demo', 'Sesión de la operadora del Banco Aurora'));
    await step('solicitudes', async () => {
      await nav(p, '/bank');
      await caption(p, 'Solicitudes del Banco Aurora', 'Solo las que recibió su banco'); await wait(3000);
      const open = p.getByRole('link', { name: /^Abrir/ }).first(); await highlight(open); await wait(800); await open.click(); await settle(p, 1500);
      await caption(p, 'La solicitud', 'Vehículo, prima, monto, plazo, tasa y cuota calculada'); await wait(3000);
      await scrollSlow(p, 500); await caption(p, 'Presupuesto de la compradora', 'Ingresos, gastos, deudas, ratio de endeudamiento e identidad verificada'); await wait(3600);
      await caption(p, 'Motoria no consulta el CIC ni aprueba', 'El banco hace su análisis y registra la decisión'); await wait(2600);
    });
    await step('decision', async () => {
      const rate = p.getByLabel('Tasa ofrecida (%)'); await scrollToEl(p, rate, 300); await rate.fill(''); await rate.type('9.5', { delay: 60 });
      await p.getByLabel('Plazo ofrecido (meses)').type('60', { delay: 60 });
      await p.getByLabel('Nota para el comprador').type('Preaprobado. Traiga la orden patronal y la constancia salarial a cualquier sucursal.', { delay: 12 });
      const ok = p.getByRole('button', { name: 'Preaprobar' }); await highlight(ok); await wait(800); await ok.click(); await settle(p, 1500);
      await caption(p, 'Preaprobada', 'Le avisamos a la compradora'); await wait(2800);
    });
    await step('condiciones', async () => {
      await nav(p, '/bank');
      const tab = p.getByRole('tab', { name: 'Condiciones' }).or(p.getByRole('button', { name: 'Condiciones' })).first(); await tab.click(); await settle(p, 1000);
      await caption(p, 'Condiciones del banco', 'Prima mínima, tasa, plazos, tope de endeudamiento y comisión · el banco las mantiene al día'); await wait(3600);
    });
  });

  // 20. Comprador: aviso y oferta del banco
  await chapter(b, 20, 'comprador-preaprobado', async (p, step) => {
    await card(p, 'Capítulo 20', 'La respuesta del banco', 'Aviso en la campana y las condiciones ofrecidas');
    await step('login', () => login(p, PORTAL, 'comprador@motoria.demo', 'Sesión de la compradora'));
    await step('aviso', async () => {
      await nav(p, '/notifications'); await caption(p, '¡Precalificado!', 'El aviso llega a la campana y por correo'); await wait(3000);
      await nav(p, '/credit/applications'); await caption(p, 'Oferta del banco', 'Tasa, plazo y la nota del banco para formalizar'); await wait(3800);
    });
  });

  // 21. Backoffice: bancos aliados y seguimiento de solicitudes
  await chapter(b, 21, 'backoffice-credito', async (p, step) => {
    await card(p, 'Capítulo 21', 'Bancos y crédito en el backoffice', 'Registro de bancos, operadores y condiciones; seguimiento sin datos de ingresos');
    await step('login', () => login(p, BO, 'admin@motoria.demo', 'Backoffice · admin'));
    await step('bancos', async () => {
      await navLink(p, 'Bancos y crédito'); await caption(p, 'Bancos aliados', 'Operadores con el rol de banco y sus líneas de crédito'); await wait(3200);
      await scrollSlow(p, 700); await wait(2400); await scrollSlow(p, 0);
    });
    await step('solicitudes', async () => {
      await navLink(p, 'Solicitudes de crédito'); await caption(p, 'Solicitudes de crédito', 'Estado de cada solicitud, sin ingresos ni contacto del comprador'); await wait(3400);
    });
    await card(p, 'Motoria', 'Gracias', 'Demo local: <b>docker compose up --build</b><br>Portal localhost:5173 · Backoffice localhost:5174', 4000);
  });

  await b.close();
  fs.writeFileSync(path.join(OUT, 'problems.txt'), problems.join('\n'));
  console.log('PROBLEMAS:\n' + (problems.join('\n') || '(ninguno)'));

  // Une los capítulos en un MP4 si ffmpeg está instalado.
  const parts = fs.readdirSync(path.join(OUT, 'raw')).sort()
    .map((d) => fs.readdirSync(path.join(OUT, 'raw', d)).filter((f) => f.endsWith('.webm')).map((f) => path.join(OUT, 'raw', d, f))[0])
    .filter(Boolean);
  const args = ['-y', '-loglevel', 'error'];
  parts.forEach((f) => args.push('-i', f));
  const fc = parts.map((_, i) => `[${i}:v]fps=30,scale=1440:900,setsar=1,format=yuv420p[v${i}];`).join('')
    + parts.map((_, i) => `[v${i}]`).join('') + `concat=n=${parts.length}:v=1:a=0[out]`;
  const mp4 = path.join(OUT, 'motoria-recorrido.mp4');
  try {
    execFileSync('ffmpeg', [...args, '-filter_complex', fc, '-map', '[out]', '-c:v', 'libx264', '-preset', 'slow', '-crf', '23', '-movflags', '+faststart', mp4], { stdio: 'inherit' });
    console.log('Video: ' + mp4);
  } catch (e) {
    console.log('No se pudo unir con ffmpeg (' + e.message + '). Los capítulos quedan en ' + path.join(OUT, 'raw'));
  }
})();
