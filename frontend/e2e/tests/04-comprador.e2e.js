'use strict';
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { config, withSession, closeBrowser, demoIsUp, signIn } = require('../lib/harness');

let up = false;
before(async () => {
  up = await demoIsUp();
});
after(closeBrowser);

// Kia Picanto 2011 del seed: su vendedor tiene horario de visitas cargado. Otro ambiente: E2E_APPOINTMENT_LISTING.
const APPOINTMENT_LISTING = process.env.E2E_APPOINTMENT_LISTING || '8575fe71-dc96-56ab-b968-22a467f090a9';

test(
  'comprador: inicia sesión, guarda un favorito, lo ve en «Favoritos» y lo quita',
  withSession(async ({ page }, t) => {
    if (!up) return t.skip('La demo no responde en ' + config.portal);
    await signIn(page, config.portal, config.users.buyer, '/search?sort=PRICE_ASC');
    const card = page.getByRole('region', { name: /\d+ vehículos?/ }).getByRole('article').nth(1);
    const link = card.getByRole('heading').getByRole('link');
    const title = (await link.innerText()).trim();
    const href = await link.getAttribute('href');
    await page.goto(config.portal + href);
    await page.getByRole('heading', { level: 1, name: title }).waitFor();
    const aside = page.getByRole('complementary', { name: 'Precio y contacto' });
    const save = aside.getByRole('button', { name: 'Guardar en favoritos: ' + title });
    const remove = aside.getByRole('button', { name: 'Quitar de favoritos: ' + title });
    // Tolera lo que haya dejado una corrida interrumpida.
    await save.or(remove).waitFor();
    if (await remove.isVisible()) {
      await remove.click();
      await save.waitFor();
    }

    await save.click();
    await remove.waitFor();
    await page.goto(config.portal + '/favorites');
    await page.getByRole('heading', { level: 1, name: 'Favoritos' }).waitFor();
    const saved = page.getByRole('main').getByRole('link', { name: title }).first();
    await saved.waitFor();

    // Limpieza por la misma interfaz: se quita y la lista queda como estaba.
    await page.getByRole('main').getByRole('button', { name: 'Quitar de favoritos: ' + title }).first().click();
    await page.getByRole('main').getByRole('button', { name: 'Quitar de favoritos: ' + title }).waitFor({ state: 'detached' });
    await page.reload();
    await page.getByRole('heading', { level: 1, name: 'Favoritos' }).waitFor();
    await page.waitForLoadState('networkidle');
    assert.equal(await page.getByRole('main').getByRole('button', { name: 'Quitar de favoritos: ' + title }).count(), 0, 'El favorito sigue guardado');
  }),
);

/** Cancela desde «Mis citas» toda cita pendiente del anuncio `title`; devuelve cuántas canceló. */
async function cancelPending(page, title) {
  await page.goto(config.portal + '/my-appointments');
  await page.getByRole('heading', { level: 1, name: 'Mis citas' }).waitFor();
  await page.waitForLoadState('networkidle');
  let cancelled = 0;
  for (;;) {
    const articles = page.getByRole('article', { name: title });
    const pending = articles.filter({ has: page.getByRole('button', { name: 'Cancelar la cita' }) });
    const before = await pending.count();
    if (before === 0) return cancelled;
    await pending.first().getByRole('button', { name: 'Cancelar la cita' }).click();
    // Al abrir el formulario el botón «Cancelar la cita» desaparece: se ubica la tarjeta por el formulario.
    const form = articles.filter({ has: page.getByRole('button', { name: 'Confirmar la cancelación' }) }).first();
    await form.getByLabel('Motivo (opcional)').fill('Prueba automática de punta a punta');
    await form.getByRole('button', { name: 'Confirmar la cancelación' }).click();
    await page.getByRole('button', { name: 'Confirmar la cancelación' }).waitFor({ state: 'detached' });
    // La lista se vuelve a pedir: se espera a que esa cita deje de estar pendiente.
    await assert.doesNotReject(
      page.waitForFunction(
        ([name, count]) =>
          [...document.querySelectorAll('main article')].filter(
            (item) => (item.querySelector('h3')?.textContent || '').trim() === name && /Cancelar la cita/.test(item.textContent || ''),
          ).length < count,
        [title, before],
      ),
      'La cita siguió pendiente después de cancelarla',
    );
    cancelled += 1;
    assert.ok(cancelled < 10, 'Demasiadas citas pendientes del mismo anuncio');
  }
}

test(
  'comprador: agenda una cita en un punto seguro, la ve en «Mis citas» y la cancela',
  withSession(async ({ page }, t) => {
    if (!up) return t.skip('La demo no responde en ' + config.portal);
    await signIn(page, config.portal, config.users.buyer, '/listings/' + APPOINTMENT_LISTING);
    const heading = page.getByRole('heading', { level: 1 });
    await heading.waitFor();
    const title = (await heading.innerText()).trim();
    // Una corrida anterior interrumpida pudo dejar una cita viva: con ella el vendedor tendría esa hora ocupada.
    if ((await cancelPending(page, title)) > 0) t.diagnostic('Se cancelaron citas que dejó una corrida anterior');
    await page.goto(config.portal + '/listings/' + APPOINTMENT_LISTING);

    // add-disponibilidad-publica-precio-tarjeta: el bloque se ve de una vez, sin botón de abrir.
    const panel = page.getByRole('region', { name: 'Agendar una cita para ver el vehículo' });
    const points = panel.getByRole('group', { name: 'Punto seguro' }).getByRole('radio');
    await points.first().waitFor();
    await points.first().check();
    const slots = panel.getByRole('group', { name: 'Hora de la visita (hora de Costa Rica)' });
    await slots.waitFor();
    // Tira de días con horas libres; debajo, solo las horas del día elegido.
    const days = slots.getByRole('radiogroup', { name: 'Día' }).getByRole('radio');
    const none = slots.getByText('El vendedor no tiene horas libres en los próximos días.');
    await days.first().or(none).waitFor();
    if (await none.isVisible()) return t.skip('El vendedor de este anuncio no tiene horas libres: no hay cita que agendar');

    // El último día y su última hora (la más lejana) para estorbar lo menos posible a quien use la demo.
    const lastDay = days.last();
    const day = ((await lastDay.getAttribute('aria-label')) ?? '').trim();
    await lastDay.check();
    const slot = slots.locator('input[name="slot"]').last();
    await slot.waitFor({ state: 'attached' });
    await slot.check();
    await panel.getByRole('button', { name: 'Solicitar la cita' }).click();
    await panel.getByText('Solicitud enviada. Motoria la confirmará y la verá en «Mis citas».').waitFor();
    await panel.getByRole('link', { name: 'Ver mis citas' }).click();
    await page.waitForURL(/\/my-appointments/);

    const mine = page.getByRole('article', { name: title }).filter({ hasText: 'Solicitada' });
    await mine.first().waitFor();
    const text = await mine.first().innerText();
    assert.ok(text.toLowerCase().includes(day.toLowerCase()), 'La cita no quedó para el día elegido («' + day + '»): ' + text.slice(0, 200));
    // Hasta que Motoria confirme no se comparten datos de contacto.
    assert.match(text, /se muestran cuando Motoria confirme la cita/);
    assert.ok(!/\+506\d{8}/.test(text), 'Se muestra un teléfono antes de confirmar la cita');

    assert.equal(await cancelPending(page, title), 1, 'Debía quedar exactamente una cita pendiente por cancelar');
    await page.getByRole('article', { name: title }).filter({ hasText: 'Cancelada' }).first().waitFor();
  }),
);
