'use strict';
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { config, withSession, openSession, closeBrowser, demoIsUp, signIn } = require('../lib/harness');

let up = false;
before(async () => {
  up = await demoIsUp();
});
after(closeBrowser);

// Hyundai Tucson 2019 con placa DEMO313 (seed informe-vehiculo.sql): declara 92 000 km y su tarjeta de revisión
// técnica confirmada registró 127 400 km. Es de vendedor@motoria.demo. Id: md5('informe-demo-listing-4').
const LISTING = process.env.E2E_MILEAGE_LISTING || '90743a6d-6577-cad5-e871-56dadc26fad8';
const EXPLANATION = 'Se cambió el tablero en agencia en 2025; adjunto la factura en la cita. (Prueba automática)';
const PUBLIC_TEXT = 'El vendedor explicó la diferencia y un analista de Motoria revisó la explicación.';

const reviewCard = (page) => page.getByTestId('listing-mileage-review');

async function openBackofficeReview(page) {
  await page.goto(config.backoffice + '/listings/' + LISTING);
  await page.getByRole('heading', { level: 2, name: 'Kilometraje por verificar: decisión del analista' }).waitFor();
  await reviewCard(page).getByText(/La inconsistencia está abierta|Inconsistencia cerrada el/).waitFor();
}

/** Deja la inconsistencia abierta: si una corrida anterior la cerró, el analista «no acepta» esa explicación. */
async function reopenIfClosed(page, t, leftover = true) {
  await openBackofficeReview(page);
  const card = reviewCard(page);
  if ((await card.getByText(/Inconsistencia cerrada el/).count()) === 0) return;
  const reject = card.getByRole('button', { name: 'No aceptar la explicación' });
  assert.equal(await reject.count(), 1, 'La inconsistencia está cerrada sin explicación del vendedor: esta prueba no la puede reabrir');
  await card.getByLabel('Nota del analista').fill('Se reabre para repetir la prueba automática.');
  await reject.click();
  await card.getByText('La inconsistencia está abierta').waitFor();
  if (leftover) t.diagnostic('La inconsistencia venía cerrada de una corrida anterior: se reabrió');
}

test(
  '«Kilometraje por verificar» (DEMO313): el vendedor ve el aviso y explica, el backoffice acepta y la ficha pública lo dice',
  { timeout: 120_000 },
  withSession(async ({ page: seller }, t) => {
    if (!up) return t.skip('La demo no responde en ' + config.portal);
    const office = await openSession(t);
    const visitor = await openSession(t);
    let failure = null;
    try {
      await signIn(office.page, config.backoffice, config.users.backoffice);
      await reopenIfClosed(office.page, t);

      // ---------- Público, antes: el kilometraje sale como dato por verificar ----------
      await visitor.page.goto(config.portal + '/listings/' + LISTING);
      await visitor.page.getByRole('heading', { level: 1, name: 'Hyundai Tucson 2019' }).waitFor();
      const verified = visitor.page.getByRole('region', { name: 'Qué está verificado' });
      await verified.getByText('El kilometraje declarado no coincide con otro dato del vehículo.', { exact: false }).waitFor();
      assert.equal(await visitor.page.getByText(PUBLIC_TEXT).count(), 0, 'El público ya ve la explicación como aceptada');

      // ---------- Vendedor: ve el aviso en «Mis anuncios» y envía la explicación ----------
      await signIn(seller, config.portal, config.users.seller, '/my-listings');
      const notice = seller
        .getByRole('row')
        .filter({ has: seller.locator('a[href="/listings/' + LISTING + '"]') })
        .getByTestId('mileage-notice');
      await notice.waitFor();
      const noticeText = await notice.innerText();
      assert.match(noticeText, /Usted declaró 92[\s\u00a0\u202f]000 km, pero la tarjeta de revisión técnica indica 127[\s\u00a0\u202f]400 km\./);
      await notice.getByRole('button', { name: 'Explicar la diferencia' }).click();
      const send = notice.getByRole('button', { name: 'Enviar explicación' });
      assert.ok(await send.isDisabled(), 'Se puede enviar una explicación vacía');
      await notice.getByLabel('Explicación para el analista de Motoria').fill('corto');
      assert.ok(await send.isDisabled(), 'Se puede enviar una explicación de menos de 10 caracteres');
      await notice.getByLabel('Explicación para el analista de Motoria').fill(EXPLANATION);
      await send.click();
      await notice.getByText(/Explicación enviada el .+\. Un analista de Motoria la revisará\./).waitFor();

      // Mientras el analista no decida, el público no ve nada nuevo (y nunca el texto).
      await visitor.page.reload();
      await verified.waitFor();
      assert.equal(await visitor.page.getByText(PUBLIC_TEXT).count(), 0, 'La explicación se publicó sin que el analista la aceptara');

      // ---------- Backoffice: lee la explicación y la acepta ----------
      await openBackofficeReview(office.page);
      const card = reviewCard(office.page);
      await assert.doesNotReject(card.getByTestId('mileage-explanation').filter({ hasText: EXPLANATION }).waitFor(), 'El analista no ve la explicación del vendedor');
      await card.getByText('Sin revisar').waitFor();
      await card.getByLabel('Nota del analista').fill('Factura de agencia vista. (Prueba automática)');
      await card.getByRole('button', { name: 'Aceptar la explicación y cerrar' }).click();
      await card.getByText(/Inconsistencia cerrada el/).waitFor();
      await card.getByText('Aceptada').waitFor();

      // ---------- Público, después: «El vendedor explicó la diferencia», nunca el texto ----------
      await visitor.page.reload();
      await verified.getByText(PUBLIC_TEXT, { exact: false }).waitFor();
      const publicPage = await visitor.page.getByRole('main').innerText();
      assert.ok(!publicPage.includes('tablero'), 'La ficha pública muestra el texto de la explicación');
      assert.ok(!publicPage.includes('Factura de agencia'), 'La ficha pública muestra la nota del analista');

      // ---------- Vendedor: se entera de la decisión ----------
      await seller.reload();
      await notice.getByText('El analista aceptó su explicación. Los compradores verán «El vendedor explicó la diferencia».').waitFor();

      // ---------- Limpieza: se reabre para que la prueba (y el demo) puedan repetir el recorrido ----------
      await reopenIfClosed(office.page, t, false);
      await visitor.page.reload();
      await verified.waitFor();
      await visitor.page.waitForLoadState('networkidle');
      assert.equal(await visitor.page.getByText(PUBLIC_TEXT).count(), 0, 'Tras reabrir, el público sigue viendo la explicación como aceptada');
    } catch (error) {
      failure = error;
      throw error;
    } finally {
      await office.done(failure);
      await visitor.done(failure);
    }
  }),
);
