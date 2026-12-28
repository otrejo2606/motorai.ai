# Tareas · add-videos-redes

- [x] V64 `promotion.social_video` con estados DRAFT, QUEUED, RENDERING, READY, FAILED
- [x] Guion por escenas desde el anuncio y de consejos; textos por red (TikTok, Instagram, Facebook, YouTube)
- [x] API del backoffice: crear, listar, editar escena, cambiar avatar y voz, subir grabación, generar, URLs firmadas
- [x] API interna del worker con secreto compartido: tomar trabajo, bajar foto y grabaciones, subir MP4 y portada
- [x] Recuperar trabajos trabados (15 min) con máximo 3 intentos
- [x] Worker Node (Playwright + ffmpeg + sherpa-onnx/Piper) y su imagen Docker
- [x] Backoffice: lista, detalle, teleprompter con MediaRecorder, vista previa, descarga y copia de textos
- [x] i18n es/en y cobertura de enums
- [x] Pruebas: dominio y servicio, recursos (roles y token), hooks del frontend
- [x] Demo: servicio `video-worker` y secreto generado
- [x] Voz encima del video terminado (V65): una toma sobre el video, mismos tiempos, boca con la nueva voz
