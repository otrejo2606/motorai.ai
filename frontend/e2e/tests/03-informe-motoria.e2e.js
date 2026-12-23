'use strict';
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { config, withSession, closeBrowser, demoIsUp } = require('../lib/harness');

let up = false;
before(async () => {
  up = await demoIsUp();
});
after(closeBrowser);

const SECTIONS = [
  'Registro Nacional',
  'VIN',
  'Retiros de fábrica (recalls)',
  'Historial en Estados Unidos',
  'Multas, partes de tránsito y revisión técnica',
  'Historial en Motoria',
  'Kilometraje saludable',
  'Precio justo y costo de tenerlo',
];

test(
  'Informe Motoria de un anuncio: se llega desde la ficha y cada sección dice su fuente y su estado',
  withSession(async ({ page }, t) => {
    if (!up) return t.skip('La demo no responde en ' + config.portal);
    await page.goto(config.portal + '/search?sort=PRICE_ASC');
    const first = page.getByRole('region', { name: /\d+ vehículos?/ }).getByRole('article').first().getByRole('heading').getByRole('link');
    const href = await first.getAttribute('href');
    const title = (await first.innerText()).trim();
    await page.goto(config.portal + href);
    await page.getByRole('heading', { level: 1, name: title }).waitFor();
    await page.getByRole('link', { name: 'Ver el Informe Motoria' }).click();
    await page.waitForURL(/\/informe-motoria\/anuncio\//);
    await page.getByRole('heading', { level: 1, name: 'Informe Motoria ' + title }).waitFor();

    const summary = page.getByRole('navigation', { name: 'Secciones del informe' });
    for (const name of SECTIONS) {
      const entry = summary.getByRole('link', { name: new RegExp('^' + name.replace(/[()]/g, '\\$&') + ' (Disponible|No consultado|Sin datos|No disponible|Con observaciones|Por verificar)') });
      assert.equal(await entry.count(), 1, 'El resumen no trae «' + name + '» con su estado');
      const region = page.getByRole('region', { name, exact: true });
      await region.waitFor();
      assert.match(await region.innerText(), /Fuente:/, 'La sección «' + name + '» no dice su fuente');
    }
    await page.getByRole('button', { name: 'Imprimir o guardar en PDF' }).waitFor();
    // El informe nunca publica la placa completa.
    assert.match(await page.locator('main').innerText(), /Placa terminada en \w/);
    await page.getByRole('link', { name: '← Volver al anuncio' }).click();
    await page.waitForURL(new RegExp(href.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '$'));
  }),
);

test(
  'Informe Motoria: un kilometraje menor que el de una venta anterior en Motoria sale como «por verificar»',
  withSession(async ({ page }, t) => {
    if (!up) return t.skip('La demo no responde en ' + config.portal);
    // Tucson DEMO302 del seed (informe-vehiculo.sql): se vendió con 148 000 km y hoy declara 96 000 km.
    const response = await page.goto(config.portal + '/informe-motoria/anuncio/b3010000-0000-4000-8000-000000000302');
    assert.ok(response && response.ok());
    const heading = page.getByRole('heading', { level: 1 });
    await heading.waitFor();
    if (!/Hyundai Tucson 2019/.test(await heading.innerText())) return t.skip('Esta demo no tiene el anuncio DEMO302 del seed');
    const history = page.getByRole('region', { name: 'Historial en Motoria', exact: true });
    await history.waitFor();
    const text = await history.innerText();
    assert.match(text, /148[\s\u00a0\u202f]?[03]00 km/, 'No aparece el kilometraje de la venta anterior');
    assert.match(text, /96[\s\u00a0\u202f]?000 km/, 'No aparece el kilometraje declarado hoy');
    await page.getByText('Kilometraje por verificar').first().waitFor();
  }),
);
