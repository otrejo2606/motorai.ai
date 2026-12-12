const { chromium } = require('playwright');
const OUT = process.argv[2];
const SIZE = { width: 1440, height: 900 };
const PORTAL = 'http://localhost:5173', BO = 'http://localhost:5174';
const wait = (ms) => new Promise(r => setTimeout(r, ms));

async function caption(p, text, sub = '') {
  await p.evaluate(([t, s]) => {
    let el = document.getElementById('__cap');
    if (!el) { el = document.createElement('div'); el.id = '__cap';
      el.style.cssText = 'position:fixed;left:50%;bottom:28px;transform:translateX(-50%);z-index:2147483647;max-width:80%;padding:14px 24px;border-radius:16px;background:rgba(15,23,42,.88);color:#fff;font:600 22px/1.35 system-ui,sans-serif;text-align:center;box-shadow:0 10px 30px rgba(0,0,0,.35);pointer-events:none;transition:opacity .3s';
      document.body.appendChild(el); }
    el.innerHTML = t + (s ? '<div style="font-weight:400;font-size:17px;opacity:.85;margin-top:4px">' + s + '</div>' : '');
  }, [text, sub]).catch(() => {});
}
async function card(p, title, sub, ms = 3500) {
  await p.setContent(`<html><body style="margin:0;height:100vh;display:grid;place-items:center;background:linear-gradient(135deg,#1e3a8a,#4f46e5 60%,#7c3aed);font-family:system-ui,sans-serif;color:#fff">
   <div style="text-align:center"><div style="font-size:64px;font-weight:800;letter-spacing:-.03em">${title}</div>
   <div style="font-size:26px;opacity:.9;margin-top:14px">${sub}</div></div></body></html>`);
  await wait(ms);
}
async function scrollSlow(p, to, steps = 25) {
  const from = await p.evaluate(() => scrollY);
  for (let i = 1; i <= steps; i++) { await p.evaluate(y => scrollTo(0, y), from + (to - from) * i / steps); await wait(60); }
}
async function scrollToEl(p, loc) {
  const y = await loc.evaluate(e => e.getBoundingClientRect().top + scrollY - 120);
  await scrollSlow(p, y);
}
async function login(p, user) {
  await p.waitForSelector('#username');
  await p.type('#username', user, { delay: 45 });
  await p.type('#password', 'Demo2026!', { delay: 45 });
  await wait(500); await p.click('#kc-login');
}
const settle = async (p, ms = 800) => { await p.waitForLoadState('networkidle').catch(() => {}); await wait(ms); };

(async () => {
  const b = await chromium.launch({ slowMo: 60 });
  const errors = [];
  // ---------- Parte 1: comprador y vendedor (portal) ----------
  const ctx = await b.newContext({ viewport: SIZE, locale: 'es-CR', recordVideo: { dir: OUT + '/raw1', size: SIZE } });
  const p = await ctx.newPage();
  p.on('pageerror', e => errors.push('pageerror ' + e.message));
  p.on('response', r => { if (r.status() >= 500) errors.push(r.status() + ' ' + r.url()); });
  await card(p, 'Motoria', 'Recorrido de punta a punta · demo local');

  await p.goto(PORTAL + '/'); await settle(p, 1200);
  await caption(p, 'Portada del portal', '26 anuncios de ejemplo, cruzados con el Registro Nacional');
  await wait(2500);
  await scrollSlow(p, 700); await wait(1200); await scrollSlow(p, 1500); await wait(1200); await scrollSlow(p, 0); await wait(600);

  await caption(p, 'Búsqueda', 'Filtramos por marca y abrimos un anuncio');
  await p.locator('main select').first().selectOption({ label: 'Land Rover (3)' }); await wait(800);
  await p.getByRole('button', { name: 'Buscar' }).first().click(); await settle(p, 1000);
  await caption(p, 'Resultados con filtros', 'Marca, precio, año, kilometraje, certificación…');
  await wait(2000); await scrollSlow(p, 400); await wait(1500);

  await p.locator('main a[href^="/listings/"]').first().click(); await settle(p, 1500);
  await caption(p, 'Ficha del anuncio', 'Galería, datos del registro y nivel de certificación');
  await wait(3000);
  await scrollSlow(p, 700); await wait(1500);
  const fair = p.getByText(/precio justo/i).first();
  if (await fair.count()) { await scrollToEl(p, fair); await caption(p, 'Precio justo', 'Rango de referencia del mercado para este modelo'); await wait(3500); }
  await scrollSlow(p, 1800); await wait(1500); await scrollSlow(p, 0); await wait(500);

  await caption(p, 'Inicio de sesión con Keycloak', 'OIDC + PKCE · vendedor@motoria.demo');
  await wait(1500);
  await p.getByRole('button', { name: /iniciar sesión/i }).first().click();
  await login(p, 'vendedor@motoria.demo');
  await p.waitForURL(/localhost:5173/); await settle(p, 1500);

  await p.getByRole('link', { name: 'Mis anuncios' }).first().click(); await settle(p, 1200);
  await caption(p, 'Mis anuncios', 'El vendedor ve sus anuncios y su estado');
  await wait(3000); await scrollSlow(p, 500); await wait(1200); await scrollSlow(p, 0);

  await p.getByRole('link', { name: /vender mi carro/i }).first().click(); await settle(p, 1000);
  await caption(p, 'Vender: paso 1, la placa', 'El anuncio se arma con los datos del registro oficial');
  const plate = 'BTP' + Math.floor(100 + Math.random() * 899);
  await wait(1500); await p.locator('input[name=plate]').type(plate, { delay: 120 }); await wait(600);
  await p.getByRole('button', { name: 'Continuar' }).click(); await settle(p, 1200);

  await caption(p, 'Paso 2: datos del anuncio', 'Precio, kilometraje, provincia…');
  await p.locator('input[name=price]').type('9850000', { delay: 70 });
  { const m = p.getByLabel(/^Moneda/); const v = await m.locator('option').evaluateAll(os => (os.find(o => /CRC|Colones/i.test(o.textContent)) || {}).value); if (v) await m.selectOption(v); }
  await p.locator('input[name=mileage]').type('68000', { delay: 70 });
  await p.getByLabel(/^Provincia/).selectOption({ index: 1 }).catch(() => {});
  await p.getByLabel(/^Transmisión/).selectOption({ index: 2 }).catch(() => {});
  await wait(800);
  await p.getByRole('button', { name: 'Guardar borrador' }).click(); await settle(p, 1500);
  const sug = p.getByRole('button', { name: /sugerir título/i });
  await scrollToEl(p, sug);
  await caption(p, 'Asistente de IA', 'Redacta el título y la descripción con los datos de la ficha');
  await sug.click(); await settle(p, 2500); await wait(2500);
  await p.getByRole('button', { name: 'Guardar y continuar' }).click(); await settle(p, 1500);
  await caption(p, 'Pasos 3 a 6: equipamiento, citas, fotos guiadas', 'Los saltamos en este video para ir al cobro');
  await wait(3000);

  const url = new URL(p.url());
  url.searchParams.set('step', 'registry');
  await p.evaluate(u => { history.pushState({}, '', u); dispatchEvent(new PopStateEvent('popstate')); }, url.pathname + url.search);
  await settle(p, 1500);
  await caption(p, 'Informe registral', 'El vendedor puede subirlo o pedir que Motoria lo obtenga (₡15 000)');
  await wait(2500);
  const chk = p.getByRole('checkbox').last(); await scrollToEl(p, chk); await wait(800);
  await chk.check(); await wait(1000);
  await p.getByRole('button', { name: 'Solicitar el informe' }).click(); await settle(p, 2000);

  await caption(p, 'Cobro de la tarifa de Motoria', 'Entorno de prueba: no se cobra dinero real');
  await wait(3500);
  await p.getByRole('button', { name: 'Pagar (simulado)' }).click();
  await caption(p, 'Confirmación del proveedor', 'Webhook firmado → el cobro pasa a Pagado');
  await p.getByText(/pago recibido/i).first().waitFor({ timeout: 20000 }).catch(() => errors.push('no pago recibido'));
  await settle(p, 1000); await wait(3500);
  await ctx.close();

  // ---------- Parte 2: backoffice (admin) ----------
  const ctx2 = await b.newContext({ viewport: SIZE, locale: 'es-CR', recordVideo: { dir: OUT + '/raw2', size: SIZE } });
  const q = await ctx2.newPage();
  q.on('pageerror', e => errors.push('pageerror2 ' + e.message));
  await card(q, 'Backoffice', 'Operación interna de Motoria · admin@motoria.demo', 3000);
  await q.goto(BO + '/'); await settle(q, 1000);
  await caption(q, 'Backoffice', 'Acceso solo para BACKOFFICE y ADMIN');
  await wait(1500);
  await q.locator('main').getByRole('button').first().click();
  await login(q, 'admin@motoria.demo');
  await q.waitForURL(/localhost:5174/); await settle(q, 1500);
  await caption(q, 'Menú del equipo de operación', 'Informes, identidad, inspecciones, traspasos, catálogo, cobros…');
  await wait(3000);
  await q.getByRole('link', { name: 'Solicitudes de informe' }).first().click(); await settle(q, 1200);
  await caption(q, 'Solicitudes de informe', 'Aquí llega la solicitud pagada por el vendedor');
  await wait(3500);
  await q.getByRole('link', { name: 'Cobros' }).first().click(); await settle(q, 1200);
  await caption(q, 'Cobros', 'Las tarifas cobradas en línea; solo ADMIN puede reembolsar');
  await wait(3000);
  await q.getByRole('button', { name: 'Reembolsar' }).first().click(); await wait(800);
  await q.getByLabel(/motivo/i).type('El cliente desistió de publicar', { delay: 40 }); await wait(600);
  await q.getByRole('button', { name: /confirmar reembolso/i }).click();
  await caption(q, 'Reembolso', 'El cobro queda Reembolsado y se registra en la auditoría');
  await q.getByText('Reembolsado').nth(1).waitFor({ timeout: 15000 }).catch(() => {});
  await settle(q, 800); await wait(3500);
  await card(q, 'Motoria', 'docker compose up --build · localhost:5173', 3500);
  await ctx2.close(); await b.close();
  console.log('ERRORS', JSON.stringify(errors));
})();
