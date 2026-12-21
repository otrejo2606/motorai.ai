# syntax=docker/dockerfile:1
# Generador de videos para redes de Motoria (add-videos-redes): Node + Chromium (Playwright) + ffmpeg + voz Piper.
# Imagen oficial de Playwright: trae Node y Chromium con sus dependencias.
#
#   docker build -t motoria-video-worker .
# Detrás de un proxy con su propio certificado (opcional):
#   docker build --secret id=extra_ca,src=/ruta/ca.crt -t motoria-video-worker .
FROM mcr.microsoft.com/playwright:v1.63.0-noble

RUN apt-get update \
    && apt-get install -y --no-install-recommends bzip2 ffmpeg python3-pip fonts-inter fonts-noto-color-emoji \
    && rm -rf /var/lib/apt/lists/*

# Usa el certificado extra solo durante la descarga, si se pasó; no queda en la imagen.
RUN --mount=type=secret,id=extra_ca,required=false \
    if [ -s /run/secrets/extra_ca ]; then export PIP_CERT=/run/secrets/extra_ca; fi \
    && pip3 install --no-cache-dir --break-system-packages "sherpa-onnx<2" soundfile numpy

# Voces neuronales con licencia libre (Apache 2.0 y Unlicense), descargadas al construir la imagen.
RUN --mount=type=secret,id=extra_ca,required=false \
    if [ -s /run/secrets/extra_ca ]; then export CURL_CA_BUNDLE=/run/secrets/extra_ca; fi \
    && mkdir -p /voces && cd /voces \
    && for m in vits-piper-es_MX-claude-high vits-piper-es_MX-ald-medium; do \
         curl -fsSL "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$m.tar.bz2" | tar -xj; \
       done

WORKDIR /app
RUN --mount=type=secret,id=extra_ca,required=false \
    if [ -s /run/secrets/extra_ca ]; then export npm_config_cafile=/run/secrets/extra_ca; fi \
    && npm init -y >/dev/null && npm install --omit=dev playwright@1.63.0 && npm cache clean --force
COPY tts.cjs ./
COPY avatar ./avatar
COPY fonts ./fonts
COPY template.html render.cjs voz.py worker.cjs ./

ENV MOTORIA_VOCES=/voces
USER pwuser
CMD ["node", "worker.cjs"]
