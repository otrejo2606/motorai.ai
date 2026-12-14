// Imágenes de apoyo para grabar el recorrido, generadas con el mismo Chromium de Playwright (sin otras dependencias).
const fs = require('fs');
const path = require('path');

// Las 14 tomas del protocolo de fotos. Se derivan de las fotos del seed (espejadas, recortadas y a 1280x960) para que
// no sean idénticas a las de los anuncios publicados: si lo fueran, el detector de fotos reutilizadas las marcaría.
const SLOT_SOURCES = ['3d9059ccf0a54a03', '4341e5c65a4a5c43', '45b01babe03a377f', '5f62458459465987', '6273f045ecc140d5',
  '6ae39db58b4aad39', '8c4f5640751fe90a', '919aafdb9a1b9e10', '9dd3ca69ea887428', 'd1c497164defa648', 'd9b9f00bf020629a',
  'e1b75e4451d0c225', 'e7eabe0322159e40', 'ea3c9255869a6caf'];

async function makeSlotPhotos(browser, seedPhotosDir, outDir) {
  fs.mkdirSync(outDir, { recursive: true });
  const page = await browser.newPage({ viewport: { width: 1280, height: 960 } });
  const files = [];
  for (const [i, name] of SLOT_SOURCES.entries()) {
    const data = fs.readFileSync(path.join(seedPhotosDir, name + '.jpg')).toString('base64');
    await page.setContent(`<body style="margin:0;overflow:hidden;background:#000">
      <img src="data:image/jpeg;base64,${data}" style="width:1280px;height:960px;object-fit:cover;transform:scaleX(-1) scale(1.12);filter:saturate(1.15)"></body>`);
    await page.waitForFunction(() => document.images[0].complete);
    const file = path.join(outDir, `slot${String(i).padStart(2, '0')}.jpg`);
    await page.screenshot({ path: file, type: 'jpeg', quality: 88 });
    files.push(file);
  }
  await page.close();
  return files;
}

// Documento y selfie de la verificación de identidad: ilustraciones ficticias, marcadas como DEMO y como no oficiales.
async function makeIdImages(browser, dir, code) {
  fs.mkdirSync(dir, { recursive: true });
  const pg = await browser.newPage({ viewport: { width: 1280, height: 960 } });
  const base = 'margin:0;width:1280px;height:960px;display:grid;place-items:center;font-family:system-ui,sans-serif;';
  const cardCss = 'width:860px;height:540px;border-radius:36px;padding:48px;box-sizing:border-box;box-shadow:0 30px 60px rgba(0,0,0,.35);position:relative;overflow:hidden;';
  const stamp = '<div style="position:absolute;right:-60px;top:40px;transform:rotate(18deg);background:#dc2626;color:#fff;font-weight:800;font-size:30px;padding:10px 90px">DEMO</div>';
  const shots = {
    front: `<body style="${base}background:#cbd5e1"><div style="${cardCss}background:linear-gradient(135deg,#e0e7ff,#f5f3ff)">${stamp}
      <div style="font-size:30px;font-weight:800;color:#3730a3">MOTORIA · DOCUMENTO DE PRUEBA</div>
      <div style="font-size:20px;color:#6b7280;margin-top:6px">No es un documento oficial</div>
      <div style="display:flex;gap:40px;margin-top:50px"><div style="width:220px;height:260px;border-radius:20px;background:#94a3b8;display:grid;place-items:center;font-size:120px">👤</div>
      <div style="font-size:28px;line-height:1.8;color:#111827"><b>Ana Comprador</b><br>N.º 2-0555-0555<br>Nacimiento: 01/01/1990<br>Vence: 01/01/2031</div></div></div></body>`,
    back: `<body style="${base}background:#cbd5e1"><div style="${cardCss}background:linear-gradient(135deg,#f5f3ff,#e0e7ff)">${stamp}
      <div style="font-size:26px;font-weight:700;color:#3730a3">REVERSO · DOCUMENTO DE PRUEBA</div>
      <div style="margin-top:60px;height:120px;background:repeating-linear-gradient(90deg,#111 0 6px,#fff 6px 12px)"></div>
      <div style="font-family:monospace;font-size:26px;margin-top:40px;color:#374151">DEMO&lt;&lt;ANA&lt;COMPRADOR&lt;&lt;&lt;&lt;&lt;&lt;&lt;<br>205550555&lt;&lt;MOTORIA&lt;DEMO&lt;&lt;&lt;&lt;</div></div></body>`,
    selfie: `<body style="${base}background:linear-gradient(#fde68a,#fca5a5)"><div style="text-align:center">
      <div style="font-size:300px;line-height:1">🙂</div>
      <div style="display:flex;gap:40px;justify-content:center;margin-top:10px">
        <div style="width:340px;height:210px;border-radius:18px;background:#e0e7ff;display:grid;place-items:center;font-weight:800;color:#3730a3;font-size:26px">DOCUMENTO<br>DE PRUEBA</div>
        <div style="width:340px;height:210px;background:#fff;display:grid;place-items:center;font:800 64px monospace;color:#111;transform:rotate(-3deg);box-shadow:0 10px 20px rgba(0,0,0,.2)">${code}</div></div>
      <div style="margin-top:24px;font-size:22px;color:#7f1d1d;font-weight:700">Imagen ilustrativa del demo</div></div></body>`,
  };
  const out = {};
  for (const [k, html] of Object.entries(shots)) {
    await pg.setContent(html);
    const f = path.join(dir, `id-${k}.png`);
    await pg.screenshot({ path: f });
    out[k] = f;
  }
  await pg.close();
  return out;
}

module.exports = { makeSlotPhotos, makeIdImages };
