'use strict';
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { config, withSession, closeBrowser, demoIsUp, signIn } = require('../lib/harness');

let up = false;
before(async () => {
  up = await demoIsUp();
});
after(closeBrowser);

test(
  'backoffice: sin sesión no se ve nada; un comprador tampoco entra',
  withSession(async ({ page }, t) => {
    if (!up) return t.skip('La demo no responde en ' + config.portal);
    await page.goto(config.backoffice + '/listings');
    await page.getByRole('heading', { name: 'Inicie sesión para continuar' }).waitFor();
    assert.equal(await page.getByRole('table').count(), 0);
    await signIn(page, config.backoffice, config.users.buyer, '/listings');
    await page.waitForLoadState('networkidle');
    assert.equal(await page.getByRole('table', { name: 'Anuncios' }).count(), 0, 'Un comprador ve la bandeja de anuncios del backoffice');
    assert.equal(await page.getByRole('navigation').getByRole('link', { name: 'Anuncios' }).count(), 0, 'Un comprador ve el menú del backoffice');
  }),
);

test(
  'backoffice: bandeja de anuncios → revisión de un anuncio → pantalla del Informe Motoria (vista del equipo)',
  withSession(async ({ page }, t) => {
    if (!up) return t.skip('La demo no responde en ' + config.portal);
    await signIn(page, config.backoffice, config.users.backoffice, '/listings');
    await page.getByRole('heading', { level: 1, name: 'Anuncios' }).waitFor();
    const status = page.getByRole('combobox', { name: 'Estado' });
    assert.equal(await status.inputValue(), 'PENDING_REVIEW', 'La bandeja debe abrir en los anuncios por revisar');
    await page.waitForLoadState('networkidle');
    const table = page.getByRole('table', { name: 'Anuncios' });
    const pending = (await table.count()) > 0;
    t.diagnostic(pending ? 'Hay anuncios en revisión: se abre el primero' : 'No hay anuncios en revisión en la demo: se abre uno publicado');
    if (!pending) {
      await page.getByText('No hay casos en esta bandeja.').waitFor();
      await status.selectOption({ label: 'Publicado' });
      await page.waitForURL(/status=PUBLISHED/);
    }
    const row = table.getByRole('row').nth(1);
    await row.waitFor();
    const link = row.getByRole('link').first();
    const title = (await link.innerText()).trim();
    const price = (await row.getByRole('cell').nth(1).innerText()).trim();
    await link.click();

    // ---------- Revisión del anuncio ----------
    await page.waitForURL(/\/listings\/[0-9a-f-]{36}$/);
    await page.getByRole('heading', { level: 1, name: title }).waitFor();
    const main = page.getByRole('main');
    await main.getByText(price, { exact: true }).first().waitFor();
    for (const section of ['Vehículo', 'Precio y condiciones de venta', 'Descripción', 'Sello Motoria Trust Verified']) {
      await page.getByRole('heading', { level: 2, name: section, exact: true }).waitFor();
    }
    await page.getByRole('heading', { level: 2, name: /^Fotos \(\d+\)$/ }).waitFor();
    if (pending) {
      // No se decide nada (cambiaría el estado de un anuncio de la demo): solo que el analista tenga con qué decidir.
      assert.ok((await main.getByRole('button', { name: /Aprobar|Publicar/ }).count()) > 0, 'Un anuncio en revisión no ofrece aprobarlo');
      assert.ok((await main.getByRole('button', { name: /Rechazar|Devolver/ }).count()) > 0, 'Un anuncio en revisión no ofrece rechazarlo');
    } else {
      await main.getByText('Este anuncio no está esperando revisión: solo puede consultarlo.').waitFor();
      assert.equal(await main.getByRole('button', { name: /^(Aprobar|Rechazar)/ }).count(), 0, 'Un anuncio publicado ofrece aprobarlo o rechazarlo');
    }
    // El equipo ve la terminación de la placa en la revisión, no la placa completa.
    await main.getByText(/Placa termina en \w/).first().waitFor();

    // ---------- Informe Motoria, vista del equipo ----------
    await main.getByRole('link', { name: 'Ver el Informe Motoria de este vehículo' }).click();
    await page.waitForURL(/\/listings\/[0-9a-f-]{36}\/report$/);
    await page.getByRole('heading', { level: 1, name: 'Informe Motoria: ' + title }).waitFor();
    await main.getByText('Vista del equipo: incluye el VIN completo y el texto de los gravámenes. No comparta esta pantalla con terceros.').waitFor();
    assert.match(await main.innerText(), /Placa [A-Z0-9]{5,7} · Anuncio MOT-\d+ · Generado el /, 'El encabezado del informe no trae placa, código y fecha');
    for (const section of ['Registro Nacional', 'VIN', 'Retiros de fábrica (recalls)', 'Multas, partes de tránsito y revisión técnica', 'Historial en Motoria', 'Kilometraje saludable', 'Precio justo y costo de tenerlo']) {
      await page.getByRole('heading', { level: 2, name: section, exact: true }).waitFor();
    }
    assert.ok((await main.getByText(/Fuente: /).count()) >= 5, 'Las secciones del informe no dicen su fuente');
    await main.getByRole('link', { name: 'Volver a la revisión del anuncio' }).click();
    await page.getByRole('heading', { level: 1, name: title }).waitFor();
  }),
);
