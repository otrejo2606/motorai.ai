# Portal del cliente o backoffice de Motoria: Vite construye, nginx sirve la SPA y reenvía /api al backend.
# Uso: docker build --build-arg APP=portal-cliente -t motoria-portal frontend/
# Vite 7 y Vitest 5 piden Node >= 20.19 (o >= 22.12). La etiqueta 20-alpine apunta hoy a una 20.x que lo cumple; si se
# fija una versión exacta, que no sea anterior. En desarrollo se usa Node 22.
FROM node:20-alpine AS build
WORKDIR /src
COPY package.json package-lock.json tsconfig.base.json ./
COPY packages ./packages
COPY apps ./apps
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
ARG APP=portal-cliente
ARG VITE_API_BASE_URL=/api
ARG VITE_OIDC_AUTHORITY
ARG VITE_OIDC_CLIENT_ID
ARG VITE_DEFAULT_LANGUAGE=es
ARG VITE_DEFAULT_COUNTRY=CR
ARG VITE_CURRENCY=CRC
ARG VITE_ENVIRONMENT_LABEL=
ARG VITE_MOTORIA_WHATSAPP=
ARG VITE_SPONSORS_ENABLED=false
ARG VITE_MOTORIA_PRIVACY_EMAIL=
# El portal necesita un canal para pedir la eliminación de datos (/eliminar-mis-datos): VITE_MOTORIA_PRIVACY_EMAIL o
# VITE_MOTORIA_WHATSAPP. Sin ninguno, el build del portal falla (apps/portal-cliente/vite.config.ts). El backoffice no
# lo usa. Solo para una imagen que no se va a publicar se puede pasar --build-arg MOTORIA_REQUIRE_PRIVACY_CHANNEL=false.
ARG MOTORIA_REQUIRE_PRIVACY_CHANNEL=true
# Destinos de pago permitidos por la SPA (orígenes https separados por espacios; vacíos = valores por defecto de
# apps/portal-cliente/src/config.ts). VITE_PAYMENT_FORM_ORIGINS debe ser la misma lista que MOTORIA_CSP_PAYMENT_ORIGINS.
ARG VITE_PAYMENT_FORM_ORIGINS=
ARG VITE_PAYMENT_CHECKOUT_ORIGINS=
ARG VITE_PAYMENT_DOCUMENT_ORIGINS=
# Reporte de errores de la interfaz: endpoint propio (vacío = apagado) y versión de despliegue de cada reporte.
ARG VITE_ERROR_REPORT_URL=
ARG VITE_APP_VERSION=
ENV VITE_API_BASE_URL=$VITE_API_BASE_URL VITE_OIDC_AUTHORITY=$VITE_OIDC_AUTHORITY VITE_OIDC_CLIENT_ID=$VITE_OIDC_CLIENT_ID \
    VITE_DEFAULT_LANGUAGE=$VITE_DEFAULT_LANGUAGE VITE_DEFAULT_COUNTRY=$VITE_DEFAULT_COUNTRY VITE_CURRENCY=$VITE_CURRENCY \
    VITE_ENVIRONMENT_LABEL=$VITE_ENVIRONMENT_LABEL VITE_MOTORIA_WHATSAPP=$VITE_MOTORIA_WHATSAPP \
    VITE_SPONSORS_ENABLED=$VITE_SPONSORS_ENABLED VITE_MOTORIA_PRIVACY_EMAIL=$VITE_MOTORIA_PRIVACY_EMAIL \
    MOTORIA_REQUIRE_PRIVACY_CHANNEL=$MOTORIA_REQUIRE_PRIVACY_CHANNEL \
    VITE_PAYMENT_FORM_ORIGINS=$VITE_PAYMENT_FORM_ORIGINS VITE_PAYMENT_CHECKOUT_ORIGINS=$VITE_PAYMENT_CHECKOUT_ORIGINS \
    VITE_PAYMENT_DOCUMENT_ORIGINS=$VITE_PAYMENT_DOCUMENT_ORIGINS \
    VITE_ERROR_REPORT_URL=$VITE_ERROR_REPORT_URL VITE_APP_VERSION=$VITE_APP_VERSION
RUN npm run build --workspace @motoria/$APP && mv apps/$APP/dist /dist
# Copias .gz de los archivos de texto para gzip_static (nginx/default.conf): se comprimen una vez, al máximo.
RUN find /dist -type f \( -name '*.js' -o -name '*.mjs' -o -name '*.css' -o -name '*.svg' -o -name '*.wasm' -o -name '*.json' \) \
      -size +1k -exec gzip -9 -k {} \;

# nginx sin privilegios (usuario nginx, uid 101; mismo nginx 1.27.5): escucha en 8080 (nginx/default.conf).
FROM nginxinc/nginx-unprivileged:1.27.5-alpine
ARG APP=portal-cliente
ARG VITE_OIDC_AUTHORITY
# La CSP se arma al arrancar (nginx/18-motoria-csp.envsh) con estas variables y las MOTORIA_CSP_* del entorno;
# envsubst solo sustituye variables MOTORIA_* (no toca $host, $uri... de nginx).
ENV MOTORIA_APP=$APP MOTORIA_OIDC_AUTHORITY=$VITE_OIDC_AUTHORITY NGINX_ENVSUBST_FILTER=^MOTORIA_
COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY nginx/security-headers.inc.template nginx/realip.inc.template /etc/nginx/templates/
# --chmod: el entrypoint de nginx ignora los .envsh sin permiso de ejecución (en un clon de Linux sin el bit, la CSP
# no se calcularía y nginx no arrancaría).
COPY --chmod=0755 nginx/18-motoria-csp.envsh /docker-entrypoint.d/
COPY --from=build /dist /usr/share/nginx/html
EXPOSE 8080
