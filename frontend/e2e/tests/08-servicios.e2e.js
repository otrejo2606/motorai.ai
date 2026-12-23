'use strict';
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { config, withSession, closeBrowser, demoIsUp, signIn } = require('../lib/harness');

let up = false;
before(async () => {
  up = await demoIsUp();
});
after(closeBrowser);

const colones = (text) => {
  const match = /₡\s*([\d\s\u00a0\u202f.,]*\d)/.exec(text || '');
  return match ? Number(match[1].replace(/\D/g, '')) : null;
};

/** Cancela en «Mis servicios» la reserva `code` (la interfaz pide confirmar con un diálogo del navegador). */
async function cancelBooking(page, code) {
  await page.goto(config.portal + '/mis-servicios');
  const item = page.getByRole('listitem').filter({ hasText: code });
  await item.waitFor();
  page.once('dialog', (dialog) => dialog.accept());
  await item.getByRole('button', { name: 'Cancelar', exact: true }).click();
  await item.getByText('Cancelada').waitFor();
  assert.equal(await item.getByRole('button', { name: 'Cancelar', exact: true }).count(), 0, 'Una reserva cancelada se puede volver a cancelar');
}

test(
  'servicios: reservar una hora, pagar (simulado), verla confirmada en «Mis servicios» y cancelarla',
  { timeout: 120_000 },
  withSession(async ({ page }, t) => {
    if (!up) return t.skip('La demo no responde en ' + config.portal);
    await signIn(page, config.portal, config.users.buyer, '/servicios');
    await page.getByRole('heading', { level: 1 }).waitFor();
    // Un servicio de precio fijo con agenda: el primero del catálogo que tenga «Reservar una cita».
    const first = page.getByRole('main').locator('a[href^="/servicios/servicio/"]').first();
    await first.waitFor();
    await page.goto(config.portal + (process.env.E2E_SERVICE_PATH || (await first.getAttribute('href'))));
    const service = (await page.getByRole('heading', { level: 1 }).innerText()).trim();
    const booking = page.getByRole('region', { name: 'Reservar una cita' });
    await booking.waitFor();
    const reserve = booking.getByRole('button', { name: 'Reservar y pagar' });
    assert.ok(await reserve.isDisabled(), 'Se puede reservar sin elegir una hora');

    // El día más lejano con horas libres (hay 24 horas para cancelar con devolución).
    const days = booking.getByRole('group', { name: 'Día' }).getByRole('button');
    const hours = booking.getByRole('group', { name: 'Horas disponibles' }).getByRole('button');
    let chosen = null;
    for (let index = (await days.count()) - 1; index >= 2 && !chosen; index -= 1) {
      await days.nth(index).click();
      await page.waitForLoadState('networkidle');
      if ((await hours.count()) > 0) chosen = { day: (await days.nth(index).innerText()).trim(), hour: (await hours.last().innerText()).trim() };
    }
    if (!chosen) return t.skip('«' + service + '» no tiene horas libres en los próximos días');
    await hours.last().click();
    const total = colones(await booking.locator('dt', { hasText: 'Total' }).locator('xpath=following-sibling::dd[1]').innerText());
    assert.ok(total > 0, 'La reserva no muestra el total a pagar');
    await reserve.click();

    // ---------- Pago ----------
    await page.waitForURL(/\/payments\/[0-9a-f-]{36}/);
    await page.getByRole('heading', { level: 1, name: 'Pago' }).waitFor();
    const main = page.getByRole('main');
    const concept = await main.locator('dt', { hasText: 'Concepto' }).locator('xpath=following-sibling::dd[1]').innerText();
    const code = (/SV-[A-Z0-9]+/.exec(concept) || [])[0];
    assert.ok(code, 'El concepto del pago no trae el código de la reserva: ' + concept);
    assert.ok(concept.includes(service), 'El concepto del pago no nombra el servicio reservado');
    assert.equal(colones(await main.locator('dt', { hasText: 'Monto' }).locator('xpath=following-sibling::dd[1]').innerText()), total, 'El monto a pagar no es el total de la reserva');
    await main.getByText('Pendiente de pago').waitFor();
    const simulated = main.getByRole('button', { name: 'Pagar (simulado)' });
    if ((await simulated.count()) === 0) {
      // Nunca se paga de verdad: sin pasarela simulada la reserva queda sin pagar y se libera sola.
      return t.skip('Este ambiente no usa la pasarela simulada: no se completa el pago');
    }
    await main.getByRole('heading', { name: 'Entorno de prueba: no se cobra dinero real.' }).waitFor();
    await simulated.click();
    await main.getByText('Pago recibido. Su reserva quedó confirmada', { exact: false }).waitFor();
    await main.locator('dd', { hasText: 'Pagado' }).waitFor();
    assert.equal(await main.getByRole('button', { name: 'Pagar (simulado)' }).count(), 0, 'Un pago ya recibido se puede volver a pagar');

    // ---------- Mis servicios ----------
    await main.getByRole('link', { name: 'Ir a mis servicios' }).click();
    await page.waitForURL(/\/mis-servicios/);
    const item = page.getByRole('listitem').filter({ hasText: code });
    await item.waitFor();
    const text = await item.innerText();
    assert.ok(text.includes(service) && /Confirmada/.test(text), 'La reserva pagada no aparece confirmada: ' + text);
    assert.equal(colones(text), total, 'La reserva muestra otro monto');
    assert.ok(text.toLowerCase().includes(chosen.hour.toLowerCase()), 'La reserva no quedó a la hora elegida (' + chosen.hour + '): ' + text);

    // ---------- Limpieza: se cancela y la hora vuelve a quedar libre ----------
    await cancelBooking(page, code);
  }),
);
