# Spec · videos-redes

### Requirement: Guion desde datos reales
#### Scenario: Carro de la semana
- GIVEN un anuncio publicado con foto frontal pública
- WHEN el personal crea un video LISTING
- THEN el guion usa marca, modelo, año, kilometraje, precio y provincia del anuncio, y la foto frontal
#### Scenario: Anuncio sin foto
- WHEN el anuncio no tiene fotos públicas
- THEN la creación falla con SOCIAL_VIDEO_LISTING_WITHOUT_PHOTO

### Requirement: Voz grabada por escena
#### Scenario: Grabar
- GIVEN un video con voz RECORDED en DRAFT
- WHEN el personal sube un audio (webm, ogg, mp4, mpeg, wav o aac, de 1 KB a 5 MB) para una escena
- THEN la escena queda grabada y la grabación anterior se borra
#### Scenario: Cambiar el texto
- WHEN se edita el texto de una escena grabada
- THEN su grabación se borra y el video vuelve a DRAFT
#### Scenario: Falta grabar
- WHEN se pide generar con escenas sin grabar
- THEN falla con SOCIAL_VIDEO_MISSING_RECORDINGS

### Requirement: Generación fuera del backend
#### Scenario: Cola
- WHEN se pide generar
- THEN el video pasa a QUEUED y el worker lo toma (RENDERING) con el token correcto
#### Scenario: Token
- WHEN alguien llama la API interna sin el token o con otro
- THEN recibe 403; una persona con sesión tampoco puede actuar como worker
#### Scenario: Archivo inválido
- WHEN el worker sube un MP4 sin cabecera `ftyp` o una portada que no es JPEG
- THEN se rechaza con SOCIAL_VIDEO_INVALID_FILE
#### Scenario: Trabajo trabado
- GIVEN un video en RENDERING hace más de 15 minutos
- WHEN el worker pide trabajo
- THEN vuelve a QUEUED, o queda FAILED si ya tuvo 3 intentos

### Requirement: Un video, cuatro redes
#### Scenario: Textos
- WHEN el video está listo
- THEN el backoffice muestra el MP4 vertical, la portada y el texto sugerido para TikTok, Instagram, Facebook y YouTube

### Requirement: Voz encima del video terminado
#### Scenario: Grabar encima
- GIVEN un video ya generado (con sus tiempos por escena)
- WHEN el personal mira el video sin sonido y graba su voz en una sola toma
- THEN el video vuelve a la cola, el generador respeta los tiempos de cada escena, reemplaza el audio y mueve la boca
  del avatar con esa voz
#### Scenario: Sin video previo
- WHEN se intenta grabar encima de un video nunca generado
- THEN falla con SOCIAL_VIDEO_INVALID_STATE
#### Scenario: El texto cambia
- WHEN se edita una escena, se graba una escena o se cambia el tipo de voz
- THEN la voz encima se borra, porque ya no calza con el guion
