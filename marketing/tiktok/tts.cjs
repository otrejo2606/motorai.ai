/*
 * Voz generada natural con acento latino neutro: Google Cloud Text-to-Speech, voces es-US (add-videos-redes).
 *
 * Es opcional. Sin MOTORIA_TTS_PROVIDER=google el generador usa las voces Piper locales (gratis, más robóticas).
 *
 *   MOTORIA_TTS_PROVIDER=google
 *   MOTORIA_GOOGLE_TTS_API_KEY   llave de API restringida a Text-to-Speech; viene del gestor de secretos, nunca del repo
 *   MOTORIA_TTS_VOICE_FOUNDER    voz del fundador (por defecto es-US-Chirp3-HD-Charon, masculina)
 *   MOTORIA_TTS_VOICE_MORA       voz de Mora (por defecto es-US-Chirp3-HD-Kore, femenina)
 *   MOTORIA_TTS_RATE             velocidad, 0.8 a 1.2 (por defecto 1.0)
 *
 * Solo se envía el texto del guion (datos públicos del anuncio); nunca la voz ni datos de personas.
 */
const fs = require('fs');
const path = require('path');

const ENDPOINT = 'https://texttospeech.googleapis.com/v1/text:synthesize';
const DEFAULT_VOICES = { fundador: 'es-US-Chirp3-HD-Charon', mora: 'es-US-Chirp3-HD-Kore' };
/** Las variantes del fundador (fundador-petroleo, fundador-beige) usan su misma voz. */

function provider() {
  return (process.env.MOTORIA_TTS_PROVIDER || 'piper').toLowerCase();
}

function voiceName(avatar) {
  const fromEnv = avatar.startsWith('fundador') ? process.env.MOTORIA_TTS_VOICE_FOUNDER : process.env.MOTORIA_TTS_VOICE_MORA;
  const name = fromEnv || DEFAULT_VOICES[avatar.startsWith('fundador') ? 'fundador' : avatar] || DEFAULT_VOICES.mora;
  if (!/^[a-z]{2}-[A-Z]{2}-[A-Za-z0-9-]{1,60}$/.test(name)) throw new Error('Nombre de voz inválido: ' + name);
  return name;
}

/** Sintetiza cada frase a un WAV (LINEAR16, 24 kHz) y devuelve las rutas, en el mismo orden. */
async function googleSpeak(lines, avatar, work) {
  const key = process.env.MOTORIA_GOOGLE_TTS_API_KEY || '';
  if (!key) throw new Error('Falta MOTORIA_GOOGLE_TTS_API_KEY para la voz de Google');
  const name = voiceName(avatar);
  const rate = Math.min(1.2, Math.max(0.8, Number(process.env.MOTORIA_TTS_RATE || 1)));
  const files = [];
  for (const [index, text] of lines.entries()) {
    const response = await fetch(ENDPOINT, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Goog-Api-Key': key },
      body: JSON.stringify({
        input: { text },
        voice: { languageCode: name.slice(0, 5), name },
        audioConfig: { audioEncoding: 'LINEAR16', sampleRateHertz: 24000, speakingRate: rate },
      }),
      signal: AbortSignal.timeout(60_000),
    });
    if (!response.ok) {
      const detail = (await response.text().catch(() => '')).slice(0, 200);
      throw new Error(`La voz de Google respondió ${response.status}: ${detail}`);
    }
    const { audioContent } = await response.json();
    if (!audioContent) throw new Error('La voz de Google no devolvió audio');
    const file = path.join(work, `tts-${index}.wav`);
    fs.writeFileSync(file, Buffer.from(audioContent, 'base64'));
    files.push(file);
  }
  return files;
}

module.exports = { provider, googleSpeak, voiceName, DEFAULT_VOICES };
