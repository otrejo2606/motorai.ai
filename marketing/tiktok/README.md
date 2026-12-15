# Videos para TikTok con avatar animado

Generador de videos verticales (1080×1920, 30 fps, MP4 H.264) con un avatar original
animado. No usa servicios pagados: HTML + Playwright + ffmpeg.

## Archivos

| Archivo | Qué es |
|---|---|
| `avatar/fundador.svg` | Caricatura del fundador, hecha a partir de su foto (`--avatar fundador`) |
| `avatar/mora.svg` | "Mora", asesora ficticia (`--avatar mora`, por defecto) |
| `template.html` | Escenas (`hook`, `car`, `checks`, `tips`, `cta`), animación determinista con `renderAt(t)` |
| `render.cjs` | Captura cuadro por cuadro y codifica con ffmpeg |

Todo avatar nuevo es un SVG de 600×760 con estas capas: `#av-head`, `#av-eyes` (ojos centrados en y=300), `#av-brows`, `#av-mouth-closed`, `#av-mouth-open` (oculta al inicio), `#av-hand` (gira en 470,640).

## Uso

Requiere Node 18+, Playwright con Chromium y ffmpeg.

```bash
node render.cjs carro-semana <listingId> salida.mp4 --api http://localhost:5173/api --url motoria.cr --avatar fundador
```

```bash
node render.cjs consejos salida.mp4 --avatar fundador
```

Cada video genera además:

- `salida.txt`: guion de voz y texto sugerido para la publicación (con hashtags).
- `salida-portada.jpg`: portada para TikTok.

El carro de la semana se lee de la API pública del portal (solo anuncios publicados).
Las afirmaciones del video son funciones de la plataforma ("En Motoria usted puede…"),
no garantías sobre el carro.

## Cómo publicar

1. Suba el MP4 desde la app de TikTok.
2. Voz: use "Texto a voz" de TikTok con el guion del `.txt` (voz en español), o grábela usted.
3. Agregue un sonido en tendencia a volumen bajo (el video trae audio en silencio).
4. Pegue el texto sugerido y use la portada.

Cadencia sugerida: 3 a 5 videos por semana. Martes y jueves "carro de la semana",
lunes y viernes un consejo. Responda comentarios con video.

## Pendiente de confirmar

- Dominio que aparece en el cierre (por defecto `motoria.cr`; cámbielo con `--url`).
- Si se publica con el avatar del fundador, con Mora o alternando ambos.
