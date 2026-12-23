'use strict';
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { config, withSession, closeBrowser, demoIsUp } = require('../lib/harness');

let up = false;
before(async () => {
  up = await demoIsUp();
});
after(closeBrowser);

/** Portal → «Iniciar sesión» → página de ingreso de Keycloak. */
async function openLogin(page) {
  await page.goto(config.portal + '/');
  await page.getByRole('button', { name: 'Iniciar sesión' }).first().click();
  await page.locator('#username').waitFor();
}

test(
  'registro: la casilla de Términos y Política de privacidad es obligatoria (el servidor rechaza el registro sin ella)',
  withSession(async ({ page }, t) => {
    if (!up) return t.skip('La demo no responde en ' + config.portal);
    await openLogin(page);
    await page.getByRole('link', { name: 'Créela aquí' }).click();
    await page.locator('#kc-register-form').waitFor();
    const checkbox = page.locator('#termsAccepted');
    if ((await checkbox.count()) === 0) {
      // Realm creado antes de este cambio: falta aplicar deploy/prod/scripts/keycloak-registro.sh o volver a crearlo.
      return t.skip('El realm de esta demo todavía no tiene la casilla de términos en el registro');
    }
    const label = page.locator('label[for="termsAccepted"]');
    assert.match(await label.innerText(), /He leído y acepto los\s+Términos y condiciones\s+y la\s+Política de privacidad\./);
    for (const [name, path] of [['Términos y condiciones', '/terminos'], ['Política de privacidad', '/privacidad']]) {
      const link = label.getByRole('link', { name });
      assert.equal(await link.getAttribute('href'), config.portal + path, 'El enlace «' + name + '» no lleva al portal');
      assert.equal(await link.getAttribute('target'), '_blank', 'El enlace «' + name + '» haría perder lo escrito');
    }
    await page.getByText('usted autoriza a Motoria a tratar sus datos personales', { exact: false }).waitFor();
    assert.ok(!(await checkbox.isChecked()), 'La casilla viene marcada');

    // Correo que no se llega a registrar: el registro se rechaza antes de crear la cuenta, así la prueba se repite.
    const email = 'prueba-e2e-' + Date.now() + '@motoria.test';
    await page.locator('#email').fill(email);
    await page.locator('#password').fill('Clave-de-prueba-2026!');
    await page.locator('#password-confirm').fill('Clave-de-prueba-2026!');
    await page.locator('#firstName').fill('Prueba');
    await page.locator('#lastName').fill('Automática');

    // 1. El navegador no deja enviar el formulario sin la casilla.
    await page.locator('#kc-register-form [type=submit]').click();
    assert.ok(await checkbox.evaluate((element) => !element.checkValidity()), 'El navegador acepta el formulario sin la casilla');
    await page.locator('#kc-register-form').waitFor();

    // 2. Y si alguien se salta el navegador, el servidor lo rechaza con un mensaje claro.
    await checkbox.evaluate((element) => element.removeAttribute('required'));
    await page.locator('#kc-register-form [type=submit]').click();
    await page.getByText('Para crear su cuenta debe aceptar los Términos y condiciones y la Política de privacidad.').waitFor();
    assert.equal(await checkbox.getAttribute('aria-invalid'), 'true');
    assert.ok(/login-actions\/registration/.test(page.url()), 'El registro sin la casilla no se quedó en el formulario');
    // El formulario conserva lo escrito (menos las contraseñas).
    assert.equal(await page.locator('#email').inputValue(), email);
  }),
);

test(
  'recuperar contraseña: «¿Olvidó su contraseña?» pide el correo y responde igual exista o no la cuenta',
  withSession(async ({ page }, t) => {
    if (!up) return t.skip('La demo no responde en ' + config.portal);
    await openLogin(page);
    const forgot = page.getByRole('link', { name: '¿Olvidó su contraseña?' });
    if ((await forgot.count()) === 0) {
      return t.skip('El realm de esta demo todavía no tiene habilitado «¿Olvidó su contraseña?»');
    }
    await forgot.click();
    await page.getByText('Escriba su correo electrónico y le enviaremos las instrucciones para crear una contraseña nueva.').waitFor();
    // Una cuenta que no existe: no se envía ningún correo y la respuesta no revela si el correo está registrado.
    await page.locator('#username').fill('nadie-' + Date.now() + '@motoria.test');
    await page.locator('[type=submit]').click();
    await page.getByText('Si existe una cuenta con ese correo, en unos minutos recibirá un mensaje con las instrucciones.').waitFor();
    await page.locator('#password').waitFor();
    assert.equal(await page.getByText(/No se pudo enviar el correo/).count(), 0, 'El envío del correo falló');
  }),
);
