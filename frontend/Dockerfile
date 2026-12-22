# Portal del cliente o backoffice de Motoria: Vite construye, nginx sirve la SPA y reenvía /api al backend.
# Uso: docker build --build-arg APP=portal-cliente -t motoria-portal frontend/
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
ENV VITE_API_BASE_URL=$VITE_API_BASE_URL VITE_OIDC_AUTHORITY=$VITE_OIDC_AUTHORITY VITE_OIDC_CLIENT_ID=$VITE_OIDC_CLIENT_ID \
    VITE_DEFAULT_LANGUAGE=$VITE_DEFAULT_LANGUAGE VITE_DEFAULT_COUNTRY=$VITE_DEFAULT_COUNTRY VITE_CURRENCY=$VITE_CURRENCY \
    VITE_ENVIRONMENT_LABEL=$VITE_ENVIRONMENT_LABEL VITE_MOTORIA_WHATSAPP=$VITE_MOTORIA_WHATSAPP \
    VITE_SPONSORS_ENABLED=$VITE_SPONSORS_ENABLED
RUN npm run build --workspace @motoria/$APP && mv apps/$APP/dist /dist

FROM nginx:1.27.5-alpine
ARG APP=portal-cliente
ARG VITE_OIDC_AUTHORITY
# La CSP se arma al arrancar (nginx/18-motoria-csp.envsh) con estas variables y las MOTORIA_CSP_* del entorno;
# envsubst solo sustituye variables MOTORIA_* (no toca $host, $uri... de nginx).
ENV MOTORIA_APP=$APP MOTORIA_OIDC_AUTHORITY=$VITE_OIDC_AUTHORITY NGINX_ENVSUBST_FILTER=^MOTORIA_
COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY nginx/security-headers.inc.template nginx/realip.inc.template /etc/nginx/templates/
COPY nginx/18-motoria-csp.envsh /docker-entrypoint.d/
COPY --from=build /dist /usr/share/nginx/html
EXPOSE 80
