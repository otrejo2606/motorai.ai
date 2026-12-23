'use strict';
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { config, withSession, closeBrowser, demoIsUp, pickOption } = require('../lib/harness');

let up = false;
before(async () => {
  up = await demoIsUp();
});
after(closeBrowser);

const amounts = (text) => [...String(text).matchAll(/₡\s*([\d\s\u00a0\u202f.,]*\d)/g)].map((m) => Number(m[1].replace(/[^\d]/g, '')));

test(
  'guía de precios: Hyundai Tucson 2019 da una cifra propia con los anuncios de Motoria',
  withSession(async ({ page }, t) => {
    if (!up) return t.skip('La demo no responde en ' + config.portal);
    await page.goto(config.portal + '/guia-de-precios');
    await page.getByRole('heading', { level: 1, name: '¿Cuánto vale su carro?' }).waitFor();
    // Marca, modelo y año son listas con autocompletar; el modelo y el año esperan a que se elija el anterior.
    assert.ok(await page.getByRole('combobox', { name: 'Modelo', exact: true }).isDisabled(), 'El modelo debe esperar a la marca');
    await pickOption(page, 'Marca', 'hyun', 'Hyundai');
    await pickOption(page, 'Modelo', 'tucs', 'Tucson');
    await pickOption(page, 'Año', '2019', /^2019/);
    await page.getByRole('button', { name: 'Consultar precio' }).click();
    await page.waitForURL(/\/guia-de-precios\/hyundai\/tucson\/2019$/);
    await page.getByRole('heading', { level: 1, name: '¿Cuánto vale un Hyundai Tucson 2019 usado?' }).waitFor();

    // Cifra propia: mediana, promedio y rango calculados con los anuncios publicados (seed informe-vehiculo.sql).
    const own = page.locator('section, div').filter({ has: page.getByRole('heading', { level: 2, name: 'Precio de referencia', exact: true }) }).last();
    await own.getByText('Precio mediano').waitFor();
    const text = await own.innerText();
    const sample = /Calculado con (\d+) anuncios?/.exec(text);
    assert.ok(sample, 'No dice con cuántos anuncios se calculó: ' + text.slice(0, 300));
    assert.ok(Number(sample[1]) >= 5, 'Se esperaba una muestra de al menos 5 anuncios');
    const median = amounts(/Precio mediano[\s\S]*?₡[^\n]*/.exec(text)[0])[0];
    const range = amounts(/Rango habitual[\s\S]*?₡[^\n]*/.exec(text)[0]);
    assert.equal(range.length, 2, 'El rango habitual debe traer dos precios');
    assert.ok(range[0] <= median && median <= range[1], 'La mediana ' + median + ' no cae dentro del rango ' + range.join(' – '));
    assert.ok(median > 3_000_000 && median < 40_000_000, 'Mediana fuera de toda lógica para un Tucson 2019: ' + median);
    await assert.doesNotReject(page.getByText('No es un avalúo').first().waitFor());

    // Lo que acompaña a la cifra.
    await page.getByRole('heading', { level: 2, name: 'Kilometraje típico' }).waitFor();
    await page.getByRole('heading', { level: 2, name: 'De dónde salen estos datos' }).waitFor();
    const listings = page.getByRole('link', { name: 'Ver anuncios de Hyundai Tucson 2019' });
    await listings.click();
    await page.waitForURL(/\/search\?.*modelCode=HYUNDAI\.TUCSON/);
    const heading = page.getByRole('heading', { level: 2, name: /^\d+ vehículos?$/ });
    await heading.waitFor();
    assert.equal(Number((await heading.innerText()).replace(/\D/g, '')), Number(sample[1]), 'La búsqueda no trae los mismos anuncios de la muestra');
  }),
);

test(
  'guía de precios: Toyota Corolla 2015 sin anuncios propios muestra el «Precio de referencia Motoria»',
  withSession(async ({ page }, t) => {
    if (!up) return t.skip('La demo no responde en ' + config.portal);
    await page.goto(config.portal + '/guia-de-precios/toyota/corolla/2015');
    await page.getByRole('heading', { level: 1, name: '¿Cuánto vale un Toyota Corolla 2015 usado?' }).waitFor();
    await page.getByRole('heading', { level: 2, name: 'Modelos con precio de referencia' }).waitFor();
    const reference = page.getByRole('heading', { level: 2, name: 'Precio de referencia Motoria' });
    // La cifra llega en una consulta aparte: se espera a que la página termine de pedir datos antes de decidir.
    await page.waitForLoadState('networkidle');
    await reference.waitFor({ timeout: 3000 }).catch(() => {});
    if ((await reference.count()) === 0) {
      // Los precios de referencia salen de un seed local que no está en el repositorio (deploy/demo/seed/local).
      return t.skip('Esta demo no tiene cargados los precios de referencia (seed local)');
    }
    const block = page.locator('section, div').filter({ has: reference }).last();
    const range = amounts(await block.innerText());
    assert.ok(range.length >= 1, 'El precio de referencia no trae ninguna cifra');
    assert.ok(range.every((value) => value > 1_000_000 && value < 40_000_000), 'Cifra fuera de toda lógica: ' + range.join(', '));
    if (range.length > 1) assert.ok(range[0] <= range[1], 'El rango está al revés');
    await block.getByText('Motoria aún no tiene suficientes anuncios publicados de este modelo y año').waitFor();
    await block.getByText(/Es un precio pedido, no de venta\. No es un avalúo\./).waitFor();
    // La fuente importada no se nombra al público.
    const body = await page.locator('main').innerText();
    assert.ok(!/crautos|encuentra24/i.test(body), 'La página nombra la fuente de las referencias de mercado');
    // Sin anuncios propios no debe inventarse una mediana.
    assert.equal(await page.getByText('Precio mediano').count(), 0, 'Hay una mediana sin anuncios propios');
  }),
);
