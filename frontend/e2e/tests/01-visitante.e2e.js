'use strict';
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { config, withSession, closeBrowser, demoIsUp } = require('../lib/harness');

let up = false;
before(async () => {
  up = await demoIsUp();
});
after(closeBrowser);

/** «₡14 900 000» → 14900000; null si la tarjeta no está en colones. */
function colones(text) {
  const match = /₡\s*([\d\s\u00a0\u202f.,]+)/.exec(text || '');
  return match ? Number(match[1].replace(/[^\d]/g, '')) : null;
}

/** Inicio → buscar → ordenar por precio ascendente; deja la página en la cuadrícula de resultados ordenada. */
async function searchSortedByPrice(page) {
  await page.goto(config.portal + '/');
  await page.getByRole('heading', { level: 1 }).waitFor();
  await page.getByRole('search').getByRole('button', { name: 'Buscar' }).click();
  await page.waitForURL(/\/search/);
  const results = page.getByRole('region', { name: /\d+ vehículos?/ });
  await results.getByRole('article').first().waitFor();
  await page.getByLabel('Ordenar por').selectOption({ label: 'Precio: menor a mayor' });
  await page.waitForURL(/sort=PRICE_ASC/);
  // La lista se vuelve a pedir: se espera a que los precios en colones queden de menor a mayor.
  await page
    .waitForFunction(() => {
      const prices = [...document.querySelectorAll('main article')]
        .map((card) => /₡\s*([\d\s\u00a0\u202f.,]+)/.exec(card.textContent || ''))
        .filter(Boolean)
        .map((m) => Number(m[1].replace(/[^\d]/g, '')));
      return prices.length >= 3 && prices.every((price, i) => i === 0 || prices[i - 1] <= price);
    })
    .catch(() => assert.fail('Los precios en colones no quedaron de menor a mayor'));
  return results;
}

/** Elige una tarjeta que obliga a bajar en la página y devuelve sus datos y dónde quedó la ventana. */
async function pickCardBelowTheFold(page, results) {
  const cards = results.getByRole('article');
  const count = await cards.count();
  assert.ok(count >= 6, 'Se esperaban al menos 6 anuncios en la demo; hay ' + count);
  const card = cards.nth(Math.min(count - 1, 9));
  const link = card.getByRole('heading').getByRole('link');
  await link.scrollIntoViewIfNeeded();
  // La búsqueda guarda la posición en el siguiente cuadro de animación.
  await page.waitForTimeout(250);
  const scrollY = await page.evaluate(() => window.scrollY);
  assert.ok(scrollY > 300, 'La tarjeta elegida debía estar más abajo en la página (scrollY=' + scrollY + ')');
  return { link, title: (await link.innerText()).trim(), price: colones(await card.innerText()), top: await viewportTop(link) };
}

async function viewportTop(locator) {
  const box = await locator.boundingBox();
  assert.ok(box, 'El elemento no está en la página');
  return Math.round(box.y);
}

/**
 * «Conservar la posición» = el mismo elemento queda a la misma altura de la ventana. No se compara window.scrollY: un
 * bloque que carga después arriba de la lista (destacados) cambia ese número sin mover lo que el usuario estaba viendo.
 */
async function expectSamePlace(page, locator, expectedTop, message) {
  const deadline = Date.now() + 5000;
  let actual = null;
  while (Date.now() < deadline) {
    const box = await locator.boundingBox().catch(() => null);
    actual = box ? Math.round(box.y) : null;
    if (actual != null && Math.abs(actual - expectedTop) <= 60) return;
    await page.waitForTimeout(100);
  }
  assert.fail(message + ': estaba a ' + expectedTop + ' px del borde de la ventana y quedó a ' + actual + ' px');
}

async function expectFullDetail(page, picked) {
  await page.waitForURL(/\/listings\/[^/?]+$/);
  await page.getByRole('heading', { level: 1, name: picked.title }).waitFor();
  if (picked.price != null) {
    const shown = colones(await page.getByRole('complementary', { name: 'Precio y contacto' }).innerText());
    assert.equal(shown, picked.price, 'La ficha muestra otro precio que la tarjeta');
  }
}

test(
  'visitante (ventana angosta): inicio → buscar → ordenar por precio → ficha → «Atrás» conserva orden y posición',
  withSession(
    async ({ page }, t) => {
      if (!up) return t.skip('La demo no responde en ' + config.portal);
      const results = await searchSortedByPrice(page);
      const picked = await pickCardBelowTheFold(page, results);
      const searchUrl = page.url();

      await picked.link.click();
      await expectFullDetail(page, picked);

      await page.goBack();
      await page.waitForURL(searchUrl);
      await results.getByRole('article').first().waitFor();
      assert.equal(await page.getByLabel('Ordenar por').inputValue(), 'PRICE_ASC');
      await expectSamePlace(page, picked.link, picked.top, 'Al volver con «Atrás» no se conservó la posición');
    },
    // Por debajo de 1200 px la tarjeta abre la ficha completa (no hay panel lateral).
    { viewport: { width: 1100, height: 900 } },
  ),
);

test(
  'visitante (ventana ancha): la tarjeta abre el panel, de ahí la ficha completa, y «Atrás» dos veces vuelve a la misma posición',
  withSession(
    async ({ page }, t) => {
      if (!up) return t.skip('La demo no responde en ' + config.portal);
      const results = await searchSortedByPrice(page);
      const picked = await pickCardBelowTheFold(page, results);
      const searchUrl = page.url();

      await picked.link.click();
      await page.waitForURL(/[?&]v=/);
      const fullLink = page.getByRole('link', { name: 'Ver la ficha completa de ' + picked.title });
      await fullLink.waitFor();
      const panelTop = await viewportTop(fullLink);
      await fullLink.click();
      await expectFullDetail(page, picked);

      await page.goBack();
      await page.waitForURL(/[?&]v=/);
      await fullLink.waitFor();
      await expectSamePlace(page, fullLink, panelTop, 'Al volver de la ficha completa el panel no quedó donde estaba');

      await page.goBack();
      await page.waitForURL(searchUrl);
      await results.getByRole('article').first().waitFor();
      assert.equal(await page.getByLabel('Ordenar por').inputValue(), 'PRICE_ASC');
      await expectSamePlace(page, picked.link, picked.top, 'Al cerrar el panel con «Atrás» no se conservó la posición de la cuadrícula');
    },
    { viewport: { width: 1280, height: 900 } },
  ),
);
