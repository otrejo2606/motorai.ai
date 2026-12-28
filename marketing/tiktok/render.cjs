#!/usr/bin/env node
/*
 * Videos de TikTok con avatar animado de Motoria (1080x1920, 30 cuadros por segundo).
 *
 *   node render.cjs carro-semana <listingId> <salida.mp4> [--api http://localhost:5173/api] [--url motoriacr.com]
 *        [--avatar mora|fundador|fundador-petroleo|fundador-beige] [--voces <carpeta con el modelo de voz>] [--voz <modelo>] [--grabacion <audio>] [--tts google]
 *   node render.cjs consejos <salida.mp4> [mismas opciones]
 *
 * Con --grabacion el video usa la voz grabada por la persona (el guion leido de corrido, con una pausa entre escenas).
 * Con --voces (o MOTORIA_VOCES) el video sale con voz generada en el equipo (voz.py) y la boca del avatar se mueve con
 * la voz. Sin voces, sale en silencio y el .txt sirve para el "Texto a voz" de TikTok.
 *
 * Toma los datos publicos del anuncio desde la API de Motoria, arma las escenas, dibuja cada cuadro con Playwright y
 * los une con ffmpeg. Junto al video deja <salida>.txt con el guion para la voz (la voz de texto de TikTok o la de una
 * persona) y el texto sugerido de la publicacion. El video sale sin musica: en TikTok se agrega un sonido en tendencia.
 */
const { googleSpeak, provider } = require('./tts.cjs');
const fs = require('fs');
const os = require('os');
const path = require('path');
const { execFileSync } = require('child_process');
const { chromium } = require('playwright');

const FPS = 30;
const HERE = __dirname;
/** Voz generada de cada avatar: Kokoro v1.0 (Apache 2.0), voz em_alex; MOTORIA_KOKORO_VOICE la cambia (voz.py). */
const KOKORO = 'kokoro-multi-lang-v1_0';
const VOICES = { mora: KOKORO, fundador: KOKORO, 'fundador-petroleo': KOKORO, 'fundador-beige': KOKORO };
/** La voz empieza un poco despues del corte y deja aire al final de cada escena. */
const VOICE_LEAD = 0.3;
const VOICE_TAIL = 0.45;

/** Texto que lee la voz: siglas y dominios dichos como se pronuncian. */
function forVoice(text) {
  return text
    .replace(/\b([a-z0-9-]+)\.cr\b/gi, '$1 punto ce erre')
    .replace(/\bmotoriacr\.com\b/gi, 'motoria ce erre punto com')
    .replace(/\b([a-z0-9-]+)\.com\b/gi, '$1 punto com')
    .replace(/\bIA\b/g, 'inteligencia artificial')
    .replace(/\bRTV\b/g, 'erre te ve')
    .replace(/₡/g, '');
}

/** Genera la voz de cada escena con voz.py y alarga las escenas que lo necesiten. */
function addVoice(video, voice, work) {
  const linesFile = path.join(work, 'frases.json');
  fs.writeFileSync(linesFile, JSON.stringify(video.scenes.map((scene) => forVoice(scene.say))));
  if (voice.overdub) {
    // Voz encima del video ya hecho: se respetan los tiempos de cada escena y solo cambian el audio y la boca.
    const timeFile = path.join(work, 'tiempos.json');
    fs.writeFileSync(timeFile, JSON.stringify(voice.timeline));
    if (voice.timeline.length !== video.scenes.length) throw new Error('Los tiempos no calzan con las escenas');
    const output = execFileSync('python3', [path.join(HERE, 'voz.py'), '--doblaje', voice.overdub, timeFile, work,
      String(FPS)], { encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
    JSON.parse(output).forEach((line, index) => {
      const scene = video.scenes[index];
      scene.voice = { start: 0, mouth: line.mouth };
      scene.voiceFile = line.file;
      scene.duration = voice.timeline[index];
    });
    return;
  }
  let source = [voice.model];
  if (voice.recording) source = ['--grabacion', voice.recording];
  if (voice.recordings) {
    const list = path.join(work, 'grabaciones.json');
    fs.writeFileSync(list, JSON.stringify(voice.recordings));
    source = ['--grabaciones', list];
  }
  const output = execFileSync('python3', [path.join(HERE, 'voz.py'), ...source, linesFile, work, String(FPS)],
    { encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
  const lines = JSON.parse(output);
  video.scenes.forEach((scene, index) => {
    scene.voice = { start: VOICE_LEAD, mouth: lines[index].mouth };
    scene.voiceFile = lines[index].file;
    scene.duration = Math.max(scene.duration, VOICE_LEAD + lines[index].duration + VOICE_TAIL);
  });
}

const PROVINCES = {
  SAN_JOSE: 'San José', ALAJUELA: 'Alajuela', CARTAGO: 'Cartago', HEREDIA: 'Heredia',
  GUANACASTE: 'Guanacaste', PUNTARENAS: 'Puntarenas', LIMON: 'Limón',
};
const TRANSMISSIONS = { MANUAL: 'manual', AUTOMATIC: 'automático', CVT: 'automático CVT', DUAL_CLUTCH: 'doble embrague' };
const CERTIFICATIONS = {
  AI_INSPECTED: 'Inspeccionado con IA',
  PARTNER_INSPECTED: 'Revisado por un taller aliado',
  MOTORIA_CERTIFIED: 'Certificado Motoria',
};

function option(args, name, fallback) {
  const index = args.indexOf(name);
  return index >= 0 && args[index + 1] ? args[index + 1] : fallback;
}

/** «₡23 900 000» o «$18 500», como en el resto de Motoria. */
function price(amount, currency) {
  const number = Math.round(Number(amount)).toLocaleString('en-US').replace(/,/g, ' ');
  return (currency === 'USD' ? '$' : currency === 'CRC' ? '₡' : currency + ' ') + number;
}

function km(value) {
  return value === null || value === undefined ? null : Number(value).toLocaleString('en-US').replace(/,/g, ' ') + ' km';
}

/** Precio en palabras sencillas para la voz: «23,9 millones de colones». */
function spokenPrice(amount, currency) {
  const n = Number(amount);
  const unit = currency === 'USD' ? 'dólares' : 'colones';
  if (n >= 1_000_000) return `${(n / 1_000_000).toLocaleString('es-CR', { maximumFractionDigits: 1 })} millones de ${unit}`;
  return `${n.toLocaleString('es-CR')} ${unit}`;
}

async function carroSemana(listingId, api, url) {
  const response = await fetch(`${api}/listings/${encodeURIComponent(listingId)}`, { headers: { Accept: 'application/json' } });
  if (!response.ok) throw new Error(`La API respondió ${response.status} para el anuncio ${listingId}`);
  const listing = await response.json();
  if (listing.status !== 'PUBLISHED') throw new Error('El anuncio no está publicado');
  const photo = (listing.photos || []).find((p) => p.publicUrl && ['FRONT_LEFT', 'FRONT', 'FRONT_RIGHT'].includes(p.slot))
    || (listing.photos || []).find((p) => p.publicUrl);
  if (!photo) throw new Error('El anuncio no tiene fotos públicas');
  const name = listing.title || [listing.brand, listing.model, listing.modelYear].filter(Boolean).join(' ');
  const province = PROVINCES[listing.province] || null;
  const certificationCode = listing.certification && listing.certification.level;
  const badge = CERTIFICATIONS[certificationCode] || null;
  const meta = [listing.modelYear, km(listing.mileage), TRANSMISSIONS[listing.transmission], province].filter(Boolean).join(' · ');
  const scenes = [
    {
      type: 'hook', duration: 3.5, avatar: 'center', wave: true, tag: 'Carro de la semana',
      title: '¿Busca un carro usado <em>sin sorpresas</em>?',
      caption: 'Le muestro el carro de la semana.',
      say: '¿Busca un carro usado sin sorpresas? Le muestro el carro de la semana.',
    },
    {
      type: 'car', duration: 6, avatar: 'corner', tag: 'Carro de la semana',
      photo: photo.publicUrl, name, price: price(listing.price, listing.currency), meta, badge,
      caption: province ? `${name}, en ${province}.` : `${name}.`,
      say: `${name}${province ? ', en ' + province : ''}, por ${spokenPrice(listing.price, listing.currency)}.`
        + (badge ? ` ${badge}.` : ''),
    },
    {
      type: 'checks', duration: 6.5, avatar: 'corner', tag: 'Compre con evidencia',
      title: 'Conozca el carro <em>antes de comprarlo</em>',
      items: [
        { text: 'Registro Nacional', note: 'Gravámenes y titularidad' },
        { text: 'Carrocería con IA', note: 'Fotos guiadas, revisadas por una persona' },
        { text: 'Mecánica en taller aliado', note: 'Informe con fecha' },
        { text: 'Sello Motoria Trust Verified', note: 'Las tres revisiones vigentes' },
      ],
      caption: 'Así compra sin sorpresas.',
      say: 'En Motoria conoce el carro antes de comprarlo: Registro Nacional, carrocería con inteligencia artificial y mecánica en un taller aliado. Con las tres al día, lleva el sello Motoria Trust Verified.',
    },
    {
      type: 'cta', duration: 4.5, avatar: 'low', wave: true, tag: 'Motoria',
      title: 'Encuéntrelo <em>en</em>', url, note: 'Cotice el seguro y compare el financiamiento.',
      caption: 'Sígame para ver más carros.',
      say: `Encuéntrelo en ${url}. Sígame para ver el carro de la semana.`,
    },
  ];
  const tags = ['#CarrosCostaRica', '#CarrosUsados', '#CostaRica', `#${(listing.brand || 'Carro').replace(/\s+/g, '')}`, '#Motoria'];
  const post = `${name} · ${price(listing.price, listing.currency)}${province ? ' · ' + province : ''}. `
    + `Véalo en ${url}. ${tags.join(' ')}`;
  return { tag: 'Carro de la semana', scenes, post };
}

function consejos(url) {
  const scenes = [
    {
      type: 'hook', duration: 3.5, avatar: 'center', wave: true, tag: 'Consejo Motoria',
      title: '3 cosas antes de <em>comprar un usado</em>',
      caption: 'Guarde este video.',
      say: 'Tres cosas que debe revisar antes de comprar un carro usado. Guarde este video.',
    },
    {
      type: 'tips', duration: 9, avatar: 'corner', tag: 'Consejo Motoria',
      title: 'Antes de <em>pagar</em>',
      items: [
        { text: 'Que la placa no tenga gravámenes', note: 'Consulte el Registro Nacional' },
        { text: 'Marchamo y RTV al día', note: 'Si no, usted paga lo atrasado' },
        { text: 'Una inspección mecánica', note: 'Con fotos e IA, o en un taller' },
      ],
      caption: 'Si algo no cuadra, no pague.',
      say: 'Uno: que la placa no tenga gravámenes; consúltelo en el Registro Nacional. Dos: marchamo y revisión técnica al día. Tres: una inspección mecánica antes de pagar.',
    },
    {
      type: 'cta', duration: 4.5, avatar: 'low', wave: true, tag: 'Motoria',
      title: 'Todo esto <em>en un solo lugar</em>', url, note: 'Conozca el carro antes de comprarlo.',
      caption: 'Sígame para más consejos.',
      say: `En ${url} lo revisa todo en un solo lugar. Sígame para más consejos.`,
    },
  ];
  const post = `3 cosas que debe revisar antes de comprar un carro usado en Costa Rica. ${url} `
    + '#CarrosCostaRica #ConsejosAutos #CarrosUsados #CostaRica #Motoria';
  return { tag: 'Consejo Motoria', scenes, post };
}

async function render(video, out, avatarName, voice) {
  const frames = fs.mkdtempSync(path.join(os.tmpdir(), 'motoria-tiktok-'));
  let browser;
  try {
    if (voice && voice.google) {
      // Voz natural con acento latino neutro (tts.cjs); luego se trata como una grabación por escena.
      voice = { recordings: await googleSpeak(video.scenes.map((scene) => forVoice(scene.say)), avatarName, frames) };
    }
    if (voice) addVoice(video, voice, frames);
    browser = await chromium.launch();
    const page = await browser.newPage({ viewport: { width: 1080, height: 1920 }, deviceScaleFactor: 1 });
    const avatar = fs.readFileSync(path.join(HERE, 'avatar', avatarName + '.svg'), 'utf8');
    await page.addInitScript(([v, a]) => { window.VIDEO = v; window.AVATAR_SVG = a; }, [video, avatar]);
    await page.goto('file://' + path.join(HERE, 'template.html'));
    await page.evaluate(() => document.fonts.ready);
    const total = await page.evaluate(() => window.videoLength());
    await page.evaluate(() => Promise.all([...document.images].map((img) => img.complete ? null
      : new Promise((resolve) => { img.onload = img.onerror = resolve; }))));
    const count = Math.round(total * FPS);
    for (let i = 0; i < count; i++) {
      await page.evaluate((t) => window.renderAt(t), i / FPS);
      await page.screenshot({ path: path.join(frames, String(i).padStart(5, '0') + '.jpg'), type: 'jpeg', quality: 90 });
    }
    execFileSync('ffmpeg', ['-y', '-loglevel', 'error', '-framerate', String(FPS), '-i', path.join(frames, '%05d.jpg'),
      ...audioArgs(video, total),
      '-c:v', 'libx264', '-pix_fmt', 'yuv420p', '-crf', '20', '-preset', 'medium', '-c:a', 'aac', '-b:a', '128k',
      '-movflags', '+faststart', out]);
    await page.evaluate((t) => window.renderAt(t), 1.8);
    await page.screenshot({ path: out.replace(/\.mp4$/, '') + '-portada.jpg', type: 'jpeg', quality: 90 });
    return total;
  } finally {
    if (browser) await browser.close();
    fs.rmSync(frames, { recursive: true, force: true });
  }
}

/** Pista de audio: la voz de cada escena en su momento, o silencio si no hay voz. */
function audioArgs(video, total) {
  const voiced = video.scenes.filter((scene) => scene.voiceFile);
  if (!voiced.length) return ['-f', 'lavfi', '-i', 'anullsrc=r=44100:cl=stereo', '-shortest'];
  const inputs = [];
  const filters = [];
  let start = 0;
  let n = 0;
  for (const scene of video.scenes) {
    if (scene.voiceFile) {
      n += 1;
      inputs.push('-i', scene.voiceFile);
      const delay = Math.round((start + scene.voice.start) * 1000);
      filters.push(`[${n}:a]aresample=44100,adelay=${delay}|${delay}[v${n}]`);
    }
    start += scene.duration;
  }
  const labels = voiced.map((_, i) => `[v${i + 1}]`).join('');
  filters.push(`${labels}amix=inputs=${voiced.length}:normalize=0,pan=stereo|c0=c0|c1=c0,apad,atrim=0:${total.toFixed(3)},loudnorm=I=-14:TP=-1.5[a]`);
  return [...inputs, '-filter_complex', filters.join(';'), '-map', '0:v', '-map', '[a]'];
}

function script(video) {
  let t = 0;
  const lines = ['GUION PARA LA VOZ (TikTok: Texto a voz, o grábelo usted)', ''];
  for (const scene of video.scenes) {
    lines.push(`[${t.toFixed(1)} s] ${scene.say}`);
    t += scene.duration;
  }
  lines.push('', 'TEXTO DE LA PUBLICACIÓN', video.post, '', 'Sugerencia: agregue un sonido en tendencia con volumen bajo.');
  return lines.join('\n') + '\n';
}

async function main() {
  const args = process.argv.slice(2);
  const kind = args[0];
  const url = option(args, '--url', 'motoriacr.com');
  const avatarName = option(args, '--avatar', 'mora');
  if (!/^[a-z0-9-]+$/.test(avatarName) || !fs.existsSync(path.join(HERE, 'avatar', avatarName + '.svg'))) {
    console.error('Avatar no encontrado en avatar/:', avatarName);
    process.exit(2);
  }
  const voicesRoot = option(args, '--voces', process.env.MOTORIA_VOCES || '');
  const voiceDir = voicesRoot ? path.join(voicesRoot, option(args, '--voz', VOICES[avatarName] || VOICES.mora)) : null;
  if (voiceDir && !fs.existsSync(voiceDir)) {
    console.error('No encuentro el modelo de voz:', voiceDir);
    process.exit(2);
  }
  const recordingFile = option(args, '--grabacion', '');
  if (recordingFile && !fs.existsSync(recordingFile)) {
    console.error('No encuentro la grabación:', recordingFile);
    process.exit(2);
  }
  const useGoogle = option(args, '--tts', provider()) === 'google';
  const voice = recordingFile ? { recording: path.resolve(recordingFile) }
    : useGoogle ? { google: true } : voiceDir ? { model: voiceDir } : null;
  let video;
  let out;
  if (kind === 'carro-semana' && args[1] && args[2]) {
    video = await carroSemana(args[1], option(args, '--api', 'http://localhost:5173/api'), url);
    out = args[2];
  } else if (kind === 'consejos' && args[1]) {
    video = consejos(url);
    out = args[1];
  } else {
    console.error('Uso: node render.cjs carro-semana <listingId> <salida.mp4> [--api URL] [--url dominio] [--avatar mora|fundador|fundador-petroleo|fundador-beige] [--voces carpeta] [--voz modelo] [--grabacion audio]\n'
      + '     node render.cjs consejos <salida.mp4> [mismas opciones]');
    process.exit(2);
  }
  // Los titulos son textos fijos (admiten <em>); los datos del anuncio los escapa la plantilla.
  out = path.resolve(out);
  await render(video, out, avatarName, voice);
  fs.writeFileSync(out.replace(/\.mp4$/, '') + '.txt', script(video));
  console.log('Listo:', out);
}

module.exports = { render, forVoice, VOICES, FPS };

if (require.main === module) {
  main().catch((error) => { console.error(error.message || error); process.exit(1); });
}
