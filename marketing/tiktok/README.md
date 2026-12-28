# Videos para TikTok con avatar animado

Generador de videos verticales (1080×1920, 30 fps, MP4 H.264) con un avatar original
animado. No usa servicios pagados: HTML + Playwright + ffmpeg.

## Archivos

| Archivo | Qué es |
|---|---|
| `avatar/fundador.svg` | Caricatura del fundador, hecha a partir de su foto (`--avatar fundador`) |
| `avatar/fundador-petroleo.svg` | Variante con colores de Motoria: saco petróleo, camisa blanca, pañuelo lima (`--avatar fundador-petroleo`) |
| `avatar/fundador-beige.svg` | Variante: saco beige, camisa petróleo, pañuelo lima y jade (`--avatar fundador-beige`) |
| `avatar/mora.svg` | "Mora", asesora ficticia (`--avatar mora`, por defecto) |
| `template.html` | Escenas (`hook`, `car`, `checks`, `tips`, `cta`), animación determinista con `renderAt(t)` |
| `render.cjs` | Captura cuadro por cuadro y codifica con ffmpeg |
| `voz.py` | Voz neuronal generada en el equipo (Kokoro con sherpa-onnx); mueve la boca del avatar con la voz |

Todo avatar nuevo es un SVG de 600×760 con estas capas: `#av-head`, `#av-eyes` (ojos centrados en y=300), `#av-brows`, `#av-mouth-closed`, `#av-mouth-open` (oculta al inicio), `#av-hand` (gira en 470,640).

## Uso

Requiere Node 18+, Playwright con Chromium y ffmpeg.

```bash
node render.cjs carro-semana <listingId> salida.mp4 --api http://localhost:5173/api --url motoriacr.com --avatar fundador
```

```bash
node render.cjs consejos salida.mp4 --avatar fundador
```

### Voz

Los videos salen con voz si se indica la carpeta de modelos con `--voces` (o la variable `MOTORIA_VOCES`).
La voz se genera en el equipo, sin servicios pagados y sin enviar el texto a internet.

```bash
pip install "sherpa-onnx<2" soundfile numpy
```

```bash
mkdir -p voces && cd voces && for m in kokoro-multi-lang-v1_0; do curl -sL https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$m.tar.bz2 | tar -xj; done
```

```bash
node render.cjs consejos salida.mp4 --avatar fundador --voces ./voces
```

La voz generada es **Kokoro v1.0, voz `em_alex`** (masculina, en español; licencia Apache 2.0, uso comercial
permitido). La usan todos los avatares. `MOTORIA_KOKORO_VOICE` la cambia por `em_santa` (masculina) o `ef_dora`
(femenina). También se acepta una carpeta con un modelo vits-piper.

Otra voz con `--voz <carpeta del modelo>`. Las escenas se alargan si la frase no cabe. Siglas y dominios se leen
como se pronuncian («motoria ce erre punto com», «inteligencia artificial»).

### Voz natural con acento neutro (opcional)

La voz Kokoro es gratis y local. Como alternativa de pago, el generador puede usar Google Cloud Text-to-Speech (voces `es-US` Chirp 3 HD):

| Variable | Valor |
|---|---|
| `MOTORIA_TTS_PROVIDER` | `google` |
| `MOTORIA_GOOGLE_TTS_API_KEY` | llave de API restringida a Text-to-Speech, desde el gestor de secretos |
| `MOTORIA_TTS_VOICE_FOUNDER` | por defecto `es-US-Chirp3-HD-Charon` (masculina) |
| `MOTORIA_TTS_VOICE_MORA` | por defecto `es-US-Chirp3-HD-Kore` (femenina) |
| `MOTORIA_TTS_RATE` | velocidad 0.8–1.2, por defecto 1.0 |

Solo se envía el texto del guion (datos públicos del anuncio). Un video usa unos 300 caracteres: el costo es de
centavos y Google da una cuota gratis cada mes. Desde la línea de comandos: `--tts google`.
Si se graba con "Mi voz", no se usa ninguna voz generada.

### Con la voz de una persona

Grabe el guion de corrido (el del `.txt`), con una pausa de unos 2 segundos entre escena y escena, y páselo con
`--grabacion`. El audio se limpia (graves, ruido, volumen parejo) y se corta en las pausas más largas, una frase por
escena; la boca del avatar sigue esa voz.

```bash
node render.cjs consejos salida.mp4 --avatar fundador --grabacion mi-voz.m4a
```

Cada video genera además:

- `salida.txt`: guion de voz y texto sugerido para la publicación (con hashtags).
- `salida-portada.jpg`: portada para TikTok.

El carro de la semana se lee de la API pública del portal (solo anuncios publicados).
Las afirmaciones del video son funciones de la plataforma ("En Motoria usted puede…"),
no garantías sobre el carro.

## Desde el backoffice (recomendado)

Backoffice → **Videos para redes**:

1. **Nuevo video**: elija "Carro de la semana" (pegue el id del anuncio publicado) o "Consejos de compra", el avatar
   (Fundador o Mora) y la voz ("Mi voz" o "Voz generada").
2. **Guion**: revise lo que dice la voz y el subtítulo de cada escena; puede corregirlo.
3. **Grabar**: en cada escena pulse *Grabar*, lea el texto del teleprompter después del 3-2-1 y pulse *Detener*.
   Escúchelo y repítalo si quiere. Sus pausas se respetan; solo se recorta el silencio del principio y del final.
4. **Generar video**: en menos de un minuto queda listo. Descargue el MP4 y la portada.
   **Otra forma: voz encima.** Genere el video una vez (por ejemplo con la voz generada) y en *Poner su voz encima del
   video* pulse *Grabar encima*: el video corre sin sonido con el texto de cada escena al lado y usted habla en una sola
   toma. Motoria lo genera de nuevo con los mismos tiempos, su voz y la boca del avatar siguiéndola.
5. Suba el **mismo MP4** a TikTok, Reels de Instagram, Reels de Facebook y Shorts de YouTube, y pegue el texto que
   Motoria sugiere para cada red.

El video lo arma `worker.cjs`, que corre en su propio contenedor (`Dockerfile` de esta carpeta, servicio
`video-worker` del demo). Variables:

| Variable | Para qué |
|---|---|
| `MOTORIA_API_URL` | URL del backend (por defecto `http://localhost:8080`) |
| `MOTORIA_VIDEO_WORKER_SECRET` | secreto compartido con el backend, 32 caracteres o más; viene del gestor de secretos |
| `MOTORIA_VOCES` | carpeta con el modelo de voz Kokoro (en la imagen: `/voces`) |
| `MOTORIA_KOKORO_VOICE` | voz generada: `em_alex` (por defecto), `em_santa` o `ef_dora` |
| `MOTORIA_WORKER_POLL_SECONDS` | cada cuánto pregunta si hay trabajo (por defecto 5) |

Detrás de un proxy con certificado propio, construya la imagen pasando el certificado como secreto:
`docker build --secret id=extra_ca,src=ca.crt -t motoria-video-worker .`

## Cómo publicar

1. Suba el MP4 desde la app de TikTok.
2. Voz: si el video salió sin voz, use "Texto a voz" de TikTok con el guion del `.txt`, o grábela usted.
3. Agregue un sonido en tendencia a volumen bajo (10–20 %) para que no tape la voz.
4. Pegue el texto sugerido y use la portada.

Cadencia sugerida: 3 a 5 videos por semana. Martes y jueves "carro de la semana",
lunes y viernes un consejo. Responda comentarios con video.

## Pendiente de confirmar

- Dominio que aparece en el cierre (por defecto `motoriacr.com`; cámbielo con `--url`).
- Si se publica con el avatar del fundador, con Mora o alternando ambos.
