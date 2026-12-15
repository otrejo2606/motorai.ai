# add-videos-redes

## Por qué

TikTok, Reels y Shorts son el canal más fuerte para llegar a compradores de usados en Costa Rica. Hoy los videos con
avatar se generan a mano desde la línea de comandos (`marketing/tiktok`). El fundador quiere hacerlos desde el
backoffice, **con su propia voz**, respetando sus pausas, y sin depender de nadie que corra scripts.

## Qué cambia

1. **Videos para redes en el backoffice**: el equipo crea un video "Carro de la semana" (desde un anuncio publicado) o
   "Consejos de compra". Motoria arma el guion por escenas con los datos reales del anuncio.
2. **Guion editable**: cada escena tiene lo que dice la voz y el subtítulo. Cambiar el texto de una escena grabada borra
   su grabación.
3. **Voz de la persona, grabada en el navegador**: un teleprompter por escena (cuenta 3-2-1, graba, escucha, repite).
   Las pausas se respetan tal cual; solo se recorta el silencio del principio y del final y se limpia el ruido.
   Alternativa: voz generada (Piper, local, sin costo por uso).
4. **Generador aparte (worker)**: un contenedor con Playwright, ffmpeg y las voces toma el trabajo de una cola, arma el
   MP4 vertical 1080×1920 con el avatar (fundador o Mora), la foto del carro, subtítulos y boca sincronizada con la voz,
   y lo sube con su portada. Se autentica con un secreto compartido (`MOTORIA_VIDEO_WORKER_SECRET`).
5. **Un video, cuatro redes**: el mismo MP4 sirve para TikTok, Reels de Instagram, Reels de Facebook y Shorts de YouTube;
   Motoria sugiere el texto de la publicación de cada red con sus hashtags.

## Impacto

- Migración **V64** (`promotion.social_video`). Puerto `MediaPort` suma archivos generados privados (`generated/…`).
- Backend: `/backoffice/social-videos` (staff) y `/internal/social-videos` (worker con token, comparación en tiempo
  constante). Un trabajo trabado más de 15 min vuelve a la cola; tras 3 intentos queda FAILED.
- Backoffice: lista, detalle con guion, grabador, vista previa, descarga y textos por red.
- Demo: servicio `video-worker` en `deploy/demo`.

## Fuera de alcance

- Publicar automáticamente en TikTok, Instagram, Facebook o YouTube (se descarga y se sube desde cada app).
- Clonar la voz (requiere un servicio externo, consentimiento explícito y costo por uso; queda como opción futura).
- Música de fondo con licencia.

## Datos personales

La voz de una persona es un dato personal: las grabaciones se guardan privadas, solo el personal del backoffice las
escucha por URL firmada de pocos minutos, y se borran al volver a grabar o al cambiar el texto de la escena.
