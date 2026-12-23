#!/usr/bin/env node
/*
 * Generador de videos para redes de Motoria (add-videos-redes).
 *
 * Toma del backend los videos en cola (POST /internal/social-videos/claim), descarga lo que cada uno necesita (la foto
 * del anuncio y la voz grabada de cada escena), dibuja el video con render.cjs y sube el MP4 y la portada. Se
 * autentica con un secreto compartido; no tiene acceso a nada más del backend.
 *
 *   MOTORIA_API_URL=http://backend:8080 MOTORIA_VIDEO_WORKER_SECRET=... MOTORIA_VOCES=/voces node worker.cjs
 *
 * Variables:
 *   MOTORIA_API_URL              raíz del backend, sin /api (por defecto http://localhost:8080)
 *   MOTORIA_VIDEO_WORKER_SECRET  el mismo secreto que tiene el backend (32 caracteres o más)
 *   MOTORIA_VOCES                carpeta con el modelo de voz (Kokoro), para los videos con voz generada
 *   MOTORIA_KOKORO_VOICE         voz generada: em_alex (por defecto), em_santa o ef_dora
 *   MOTORIA_WORKER_POLL_SECONDS  cada cuánto pregunta si hay trabajo (por defecto 5)
 *   MOTORIA_TTS_PROVIDER         google para la voz natural con acento neutro (ver tts.cjs); por defecto kokoro (local)
 */
const fs = require('fs');
const os = require('os');
const path = require('path');
const { render, VOICES } = require('./render.cjs');
const { provider } = require('./tts.cjs');

const API = (process.env.MOTORIA_API_URL || 'http://localhost:8080').replace(/\/$/, '');
const SECRET = process.env.MOTORIA_VIDEO_WORKER_SECRET || '';
const VOICES_DIR = process.env.MOTORIA_VOCES || '';
const POLL_MS = Math.max(1, Number(process.env.MOTORIA_WORKER_POLL_SECONDS || 5)) * 1000;
const AVATARS = { FOUNDER: 'fundador', FOUNDER_PETROL: 'fundador-petroleo', FOUNDER_BEIGE: 'fundador-beige', MORA: 'mora' };
const AUDIO_EXTENSIONS = { 'audio/webm': 'webm', 'audio/ogg': 'ogg', 'audio/mp4': 'm4a', 'audio/mpeg': 'mp3',
  'audio/wav': 'wav', 'audio/x-wav': 'wav', 'audio/aac': 'aac' };

function log(...parts) {
  console.log(new Date().toISOString(), ...parts);
}

async function call(method, route, { body, type, binary } = {}) {
  const response = await fetch(API + route, {
    method,
    headers: { 'X-Motoria-Worker-Token': SECRET, ...(type ? { 'Content-Type': type } : {}) },
    body,
  });
  if (!response.ok && response.status !== 204) {
    const text = await response.text().catch(() => '');
    throw new Error(`${method} ${route} respondió ${response.status} ${text.slice(0, 200)}`);
  }
  if (response.status === 204) return null;
  return binary ? { bytes: Buffer.from(await response.arrayBuffer()), type: response.headers.get('content-type') }
    : response.json();
}

/** Convierte el guion del backend en lo que dibuja la plantilla, con la foto ya descargada. */
async function prepare(job, work) {
  const video = { tag: job.spec.tag, scenes: [] };
  for (const [index, scene] of job.spec.scenes.entries()) {
    const copy = { ...scene };
    if (scene.photoMediaId) {
      const photo = await call('GET', `/internal/social-videos/${job.id}/scenes/${index}/photo`, { binary: true });
      const file = path.join(work, `foto-${index}.jpg`);
      fs.writeFileSync(file, photo.bytes);
      copy.photo = 'file://' + file;
    }
    delete copy.photoMediaId;
    video.scenes.push(copy);
  }
  return video;
}

async function voiceFor(job, work) {
  if (job.overdub) {
    const audio = await call('GET', `/internal/social-videos/${job.id}/overdub`, { binary: true });
    const file = path.join(work, 'voz-encima.audio');
    fs.writeFileSync(file, audio.bytes);
    return { overdub: file, timeline: job.timeline };
  }
  if (job.voice === 'RECORDED') {
    const files = [];
    for (let index = 0; index < job.spec.scenes.length; index++) {
      const audio = await call('GET', `/internal/social-videos/${job.id}/scenes/${index}/recording`, { binary: true });
      const extension = AUDIO_EXTENSIONS[(audio.type || '').split(';')[0]] || 'webm';
      const file = path.join(work, `voz-${index}.${extension}`);
      fs.writeFileSync(file, audio.bytes);
      files.push(file);
    }
    return { recordings: files };
  }
  // Voz natural de Google (acento latino neutro) si está configurada; si no, la voz Kokoro local.
  if (provider() === 'google') return { google: true };
  if (!VOICES_DIR) throw new Error('MOTORIA_VOCES no está configurado: no hay voz generada');
  const model = path.join(VOICES_DIR, VOICES[AVATARS[job.avatar]] || VOICES.mora);
  if (!fs.existsSync(model)) throw new Error('No encuentro el modelo de voz ' + path.basename(model));
  return { model };
}

async function process_(job) {
  const work = fs.mkdtempSync(path.join(os.tmpdir(), 'motoria-video-'));
  const started = Date.now();
  try {
    const avatar = AVATARS[job.avatar];
    if (!avatar) throw new Error('Avatar desconocido: ' + job.avatar);
    const video = await prepare(job, work);
    const voice = await voiceFor(job, work);
    const out = path.join(work, 'video.mp4');
    const total = await render(video, out, avatar, voice);
    await call('PUT', `/internal/social-videos/${job.id}/video`, { body: fs.readFileSync(out), type: 'video/mp4' });
    await call('PUT', `/internal/social-videos/${job.id}/cover`,
      { body: fs.readFileSync(path.join(work, 'video-portada.jpg')), type: 'image/jpeg' });
    await call('POST', `/internal/social-videos/${job.id}/rendered`,
      { body: JSON.stringify({ durationMs: Math.round(total * 1000),
        sceneSeconds: video.scenes.map((scene) => Math.round(scene.duration * 1000) / 1000) }),
      type: 'application/json' });
    log('Video', job.id, 'listo en', Math.round((Date.now() - started) / 1000), 's');
  } catch (error) {
    log('Video', job.id, 'falló:', error.message);
    await call('POST', `/internal/social-videos/${job.id}/failed`,
      { body: JSON.stringify({ error: String(error.message || error).slice(0, 480) }), type: 'application/json' })
      .catch((reportError) => log('No pude informar el fallo:', reportError.message));
  } finally {
    fs.rmSync(work, { recursive: true, force: true });
  }
}

async function loop() {
  if (SECRET.length < 32) {
    console.error('MOTORIA_VIDEO_WORKER_SECRET falta o tiene menos de 32 caracteres');
    process.exit(2);
  }
  log('Generador de videos esperando trabajos en', API);
  let stopping = false;
  process.on('SIGTERM', () => { stopping = true; });
  process.on('SIGINT', () => { stopping = true; });
  while (!stopping) {
    let job = null;
    try {
      job = await call('POST', '/internal/social-videos/claim');
    } catch (error) {
      log('No pude pedir trabajo:', error.message);
    }
    if (job) {
      log('Generando video', job.id, `(${job.avatar}, voz ${job.voice})`);
      await process_(job);
    } else {
      await new Promise((resolve) => setTimeout(resolve, POLL_MS));
    }
  }
}

loop();
