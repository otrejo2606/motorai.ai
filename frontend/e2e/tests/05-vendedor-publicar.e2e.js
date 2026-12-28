'use strict';
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { config, withSession, closeBrowser, demoIsUp, signIn, pngFile, pickOption } = require('../lib/harness');

let up = false;
before(async () => {
  up = await demoIsUp();
});
after(closeBrowser);

// Placa ficticia fija con formato de Costa Rica (tres letras y tres números): la primera corrida crea el borrador y las siguientes lo retoman (no existe «eliminar borrador»).
const PLATE = process.env.E2E_SELL_PLATE || 'ETE901';
const REQUIRED_PHOTOS = 13;
const TITLE = 'Toyota Corolla de prueba automática';

const combo = (page, name) => page.getByRole('combobox', { name, exact: true });
const stage = (page, text) => page.getByText(text, { exact: true });

test(
  'vendedor: asistente de publicar en sus 4 etapas con fotos subidas desde archivos (sin cámara), incluido guardar borrador',
  { timeout: 180_000 },
  withSession(async ({ page }, t) => {
    if (!up) return t.skip('La demo no responde en ' + config.portal);
    await signIn(page, config.portal, config.users.seller, '/sell');

    // ---------- Etapa 1: Su carro (placa y datos del anuncio) ----------
    await stage(page, 'Etapa 1 de 4: Su carro').waitFor();
    await page.getByRole('textbox', { name: 'Placa' }).fill(PLATE);
    await page.getByRole('button', { name: 'Continuar', exact: true }).click();
    await page.waitForURL(/step=data/);
    const resumed = /listingId=/.test(page.url());
    t.diagnostic(resumed ? 'Se retomó el borrador de una corrida anterior' : 'Primera corrida: se crea el borrador');
    await page.getByRole('heading', { level: 2, name: 'Datos del anuncio' }).waitFor();
    // Antes de la consulta al Registro Nacional el vendedor declara marca, modelo, año y combustible; después (un
    // borrador ya consultado en una corrida anterior) esos datos vienen del registro y no se piden.
    const declares = (await page.getByRole('heading', { level: 2, name: 'Su vehículo' }).count()) > 0;
    if (declares) {
      // Marca y modelo son listas con autocompletar (sin tildes ni mayúsculas); el resto, selectores nativos.
      await pickOption(page, 'Marca', 'toyo', 'Toyota');
      await pickOption(page, 'Modelo', 'coroll', 'Corolla');
      await page.getByRole('spinbutton', { name: 'Año' }).fill('2015');
      await combo(page, 'Combustible').selectOption({ label: 'Gasolina' });
    }
    // El precio cambia en cada corrida: así se comprueba que «Guardar borrador» de verdad guarda.
    const price = 6_000_000 + (Math.floor(Date.now() / 1000) % 500) * 1000;
    await page.getByRole('spinbutton', { name: 'Precio' }).fill(String(price));
    await page.getByRole('spinbutton', { name: 'Kilometraje (km)' }).fill('120000');
    await combo(page, 'Provincia').selectOption({ label: 'San José' });
    await pickOption(page, 'Cantón', 'escazu', 'Escazú');
    await combo(page, 'Transmisión').selectOption({ label: 'Manual' });
    await page.getByRole('textbox', { name: 'Título' }).fill(TITLE);
    await page.getByRole('textbox', { name: 'Descripción' }).fill('Borrador creado por las pruebas de punta a punta. No es un anuncio real.');

    await page.getByRole('button', { name: 'Guardar borrador' }).click();
    await page.waitForURL(/listingId=/);
    await page.getByRole('main').getByRole('status').filter({ hasText: /guardad/i }).first().waitFor();
    // Las regiones de aviso vacías (siempre montadas para el lector de pantalla) no son un error.
    const alerts = (await page.getByRole('main').getByRole('alert').allInnerTexts()).filter((text) => text.trim() !== '');
    assert.deepEqual(alerts, [], 'Guardar el borrador mostró un error');

    // El borrador se puede retomar: aparece en «Mis anuncios» con el precio recién guardado.
    const draftUrl = page.url();
    await page.goto(config.portal + '/my-listings');
    const listingId = new URL(draftUrl).searchParams.get('listingId');
    const row = page.getByRole('row', { name: /Borrador/ }).filter({ has: page.locator('a[href*="listingId=' + listingId + '"]') });
    await row.first().waitFor();
    assert.equal(Number((/₡\s*([\d\s\u00a0\u202f.,]+)/.exec(await row.first().innerText()) || ['', ''])[1].replace(/\D/g, '')), price);
    await row.first().getByRole('link', { name: 'Editar datos' }).click();
    await page.waitForURL(/step=data/);
    await assert.doesNotReject(
      page.waitForFunction((expected) => document.querySelector('input[name="price"], #price')?.value === expected || [...document.querySelectorAll('input[type=number]')].some((input) => input.value === expected), String(price)),
      'Al retomar el borrador no se cargó el precio guardado',
    );
    await page.getByRole('button', { name: 'Guardar y continuar' }).click();

    // ---------- Etapa 2: Fotos (archivos generados aquí, sin cámara) ----------
    await page.waitForURL(/step=photos/);
    await stage(page, 'Etapa 2 de 4: Fotos').waitFor();
    const shots = page.getByRole('article');
    await shots.first().waitFor();
    // Fotos de una corrida anterior: se quitan para volver a probar la subida completa.
    for (let guard = 0; guard < 20; guard += 1) {
      const remove = page.getByRole('button', { name: 'Quitar foto' });
      await page.waitForLoadState('networkidle');
      const left = await remove.count();
      if (left === 0) break;
      await remove.first().click();
      await assert.doesNotReject(page.waitForFunction((n) => [...document.querySelectorAll('main article button')].filter((b) => b.textContent.trim() === 'Quitar foto').length < n, left));
    }
    await page.getByText('0 de ' + REQUIRED_PHOTOS + ' fotos obligatorias listas').waitFor();
    assert.ok(await page.getByRole('button', { name: 'Continuar', exact: true }).isDisabled(), 'Se puede continuar sin las fotos obligatorias');

    const total = await shots.count();
    assert.ok(total >= REQUIRED_PHOTOS, 'Se esperaban al menos ' + REQUIRED_PHOTOS + ' tomas; hay ' + total);
    for (let index = 0; index < total; index += 1) {
      const shot = shots.nth(index);
      await shot.locator('input[type=file]').first().setInputFiles(pngFile('toma-' + (index + 1) + '.png', 1280, 960, index + 1));
      await shot.getByRole('button', { name: 'Quitar foto' }).waitFor({ timeout: 30_000 });
    }
    await page.getByText(REQUIRED_PHOTOS + ' de ' + REQUIRED_PHOTOS + ' fotos obligatorias listas').waitFor();
    // Una foto demasiado pequeña se rechaza con un mensaje, sin perder la que ya estaba.
    await shots.first().locator('input[type=file]').first().setInputFiles(pngFile('pequena.png', 320, 240, 3));
    await shots.first().getByText(/1024\s*×\s*768/).first().waitFor();
    await shots.first().getByRole('button', { name: 'Quitar foto' }).waitFor();
    await page.getByRole('button', { name: 'Continuar', exact: true }).click();

    // ---------- Etapa 3: Detalles y precio (equipamiento; venta y citas) ----------
    await page.waitForURL(/step=equipment/);
    await stage(page, 'Etapa 3 de 4: Detalles y precio').waitFor();
    await page.getByRole('radiogroup', { name: 'Marchamo al día' }).getByRole('radio', { name: 'Al día', exact: true }).check();
    const bodyType = page.getByRole('group', { name: 'Carrocería' }).getByRole('button', { name: 'Sedán' });
    if ((await bodyType.getAttribute('aria-pressed')) !== 'true') await bodyType.click();
    const air = page.getByRole('button', { name: 'Aire acondicionado', exact: true });
    if ((await air.getAttribute('aria-pressed')) !== 'true') await air.click();
    await page.getByRole('button', { name: 'Guardar y continuar' }).click();

    await page.waitForURL(/step=sale/);
    await page.getByRole('button', { name: 'Venta y citas' }).waitFor();
    const next = page.getByRole('main').getByRole('button', { name: /^(Guardar y continuar|Continuar)$/ });
    await next.waitFor();
    await next.click();

    // ---------- Etapa 4: Verificar y enviar (Registro Nacional, ficha, vista previa) ----------
    await page.waitForURL(/step=(lookup|registry|status|vehicle)/);
    await stage(page, 'Etapa 4 de 4: Verificar y enviar').waitFor();
    await page.getByRole('heading', { level: 2, name: 'Consulta al Registro Nacional de la placa ' + PLATE }).waitFor();
    await page.getByRole('main').getByRole('button', { name: 'Continuar', exact: true }).click();
    await page.waitForURL(/step=vehicle/);
    await page.getByRole('heading', { level: 2, name: 'Ficha registral de la placa ' + PLATE }).waitFor();
    await page.getByRole('heading', { level: 2, name: 'Titularidad' }).waitFor();
    await page.getByRole('button', { name: 'Confirmo que es mi vehículo' }).click();
    await page.waitForURL(/step=submit/);
    await page.getByRole('heading', { level: 2, name: 'Así verá su anuncio el comprador' }).waitFor();
    await page.getByRole('heading', { level: 3, name: TITLE }).waitFor();
    await page.getByRole('img', { name: 'Portada del anuncio: Frente' }).waitFor();
    const preview = await page.getByRole('main').innerText();
    assert.ok(preview.replace(/[\s\u00a0\u202f]/g, '').includes(String(price)), 'La vista previa no muestra el precio guardado');
    assert.match(preview, /Listo\s+Subió todas las fotos obligatorias\./);
    // Hasta aquí: «Enviar a revisión» saca el anuncio del estado de borrador y la prueba ya no se podría repetir.
    assert.ok(await page.getByRole('button', { name: 'Enviar a revisión' }).isEnabled(), 'El borrador completo no se puede enviar a revisión');
  }),
);
