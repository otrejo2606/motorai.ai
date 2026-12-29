# Dependencias del backend: estado de seguridad

Hallazgo A1 de la auditoría (componentes vulnerables del backend). Última revisión: 2026-12-22 (parsson: 2026-12-29).

## Método

1. `mvn dependency:list` sobre `backend/pom.xml` (ámbitos compile, runtime y test: 417 artefactos).
2. Consulta de cada `grupo:artefacto@versión` en la API de OSV (`https://api.osv.dev/v1/querybatch`, ecosistema Maven).
3. `DependencySecurityVersionsTest` (src/test/java/ai/motoria/common/security) falla si alguna de las
   bibliotecas de la tabla vuelve a una versión inferior a la parcheada.

Para repetirlo tras cualquier cambio de dependencias: generar la lista con
`mvn -q dependency:list -DoutputFile=deps.txt` y consultar OSV con ella; actualizar este documento.

## Cambios aplicados

| Componente | Antes | Ahora | Cómo | Avisos cerrados (principales) |
|---|---|---|---|---|
| Plataforma Quarkus (BOM) | 3.15.1 | **3.27.6.1** (LTS) | `quarkus.platform.version` | CVE-2026-50559, CVE-2026-39852 (bypass de autenticación/autorización en quarkus-vertx-http), CVE-2025-1247, CVE-2025-66560 (quarkus-rest), CVE-2025-49574 (quarkus-vertx) |
| netty (codec, codec-http, codec-http2, handler, dns, haproxy…) | 4.1.111.Final | 4.1.139.Final | BOM de Quarkus | 47 avisos (contados por artefacto), uno CRÍTICO en netty-handler (corregido en 4.1.137) |
| jackson-core / jackson-databind | 2.17.2 | 2.21.7 | BOM de Quarkus | 16 avisos (altos corregidos en 2.21.7) |
| vert.x core / web | 4.5.10 | 4.5.35 | BOM de Quarkus | 4 avisos |
| PostgreSQL JDBC | 42.7.4 | 42.7.13 | BOM de Quarkus | 3 avisos altos (corregidos en 42.7.12) |
| Hibernate ORM / Flyway | 6.6.0 / 10.17.3 | 7.1.36 / 11.11.2 | BOM de Quarkus | (actualización arrastrada por la plataforma) |
| micrometer (core, commons, observation, registry) | 1.13.3 (1.14.7 en el BOM 3.27) | **1.15.12** | `micrometer-bom` forzado en `dependencyManagement` | CVE-2026-40984 (alto, DoS) |
| guava | 33.2.1-jre (33.4.8 en el BOM 3.27) | **33.7.2-jre** | forzado en `dependencyManagement` | CVE-2026-102554 (alto) |
| amqp-client (RabbitMQ) | 5.20.0 (5.35.0 en el BOM 3.27) | **5.39.0** | forzado en `dependencyManagement` | 10 avisos (4 altos; los últimos se corrigen en 5.36.1) |
| parsson (JSON-P) | 1.1.7 en el BOM 3.27 | **1.1.8** | forzado en `dependencyManagement` (2026-12-29) | CVE-2026-9563 / GHSA-q86x-4w7f-8hrm (alto, DoS al analizar JSON muy grande) |
| owasp-java-html-sanitizer | 20240325.1 | **20261110.1** | propiedad `owasp.html.sanitizer.version` | CVE-2025-66021 (alto, XSS) |
| Imagen base (Dockerfile) | `eclipse-temurin:17-jre-alpine` (flotante) | `eclipse-temurin:17.0.21.1_2-jre-alpine-3.24` | `backend/Dockerfile` | JRE 17.0.21.1 (parches de noviembre de 2026) |

Los forzados están declarados antes del BOM de Quarkus en `dependencyManagement` (en Maven gana la primera
declaración). Cada uno debe eliminarse cuando el BOM de la plataforma traiga una versión igual o mayor.

Cambios de configuración que exige la migración (sin cambio de comportamiento):

- `quarkus.http.cors` → `quarkus.http.cors.enabled`; `quarkus.hibernate-orm.database.generation` →
  `quarkus.hibernate-orm.schema-management.strategy`; `quarkus.swagger-ui.enable` → `quarkus.swagger-ui.enabled`.
- `quarkus.hibernate-orm.mapping.format.global=warn`: desde Quarkus 3.2x la aplicación no arranca si las columnas
  JSON se serializan con el `ObjectMapper` de REST personalizado (`write-dates-as-timestamps=false`). `warn`
  mantiene el comportamiento de 3.15 (mismo `ObjectMapper`, mismo formato del JSON ya guardado) y solo deja un
  aviso al arrancar. Si en el futuro se quiere separar ambos mapeadores, hay que definir un `FormatMapper` propio
  (`@JsonFormat @PersistenceUnitExtension`) con la misma configuración, para no cambiar el formato almacenado.

## Vulnerabilidades residuales (resultado OSV final)

Ningún aviso ALTO ni CRÍTICO. Quedan dos avisos MODERADOS en `io.opentelemetry:opentelemetry-api` 1.44.1:

| Aviso | Severidad | Corregido en | Aplicabilidad y mitigación |
|---|---|---|---|
| GHSA-rcgg-9c38-7xpx / CVE-2026-45292 — memoria sin límite al analizar la cabecera `baggage` | Moderada | 1.62.0 | **No aplicable**: el backend no usa baggage y se configura `quarkus.otel.propagators=tracecontext`, de modo que el propagador W3C de baggage no se ejecuta y la cabecera se ignora. |
| GHSA-ccrj-gw8r-854m / CVE-2026-118259 — coste de CPU cuadrático al analizar `tracestate` | Moderada | 1.67.0 | **Aplicable con impacto acotado**: el análisis solo ocurre con un `traceparent` válido y la cabecera está limitada por `quarkus.http.limits.max-header-size` (20 KiB por defecto). Mitigación recomendada en el proxy de entrada: eliminar `traceparent`/`tracestate` de las peticiones que vienen de Internet (no hay trazas distribuidas con clientes externos). |

Por qué no se fuerza OpenTelemetry: ninguna versión de Quarkus publicada (incluidas 3.33.x y 3.39.x) trae
opentelemetry ≥ 1.67, y `quarkus-opentelemetry` 3.27 usa clases internas del SDK 1.44:

- forzar todo el SDK a 1.6x hace fallar el arranque (`NoSuchMethodError:
  io.opentelemetry.exporter.internal.ExporterBuilderUtil.validateEndpoint`, y en pruebas `NoClassDefFoundError:
  io/opentelemetry/api/incubator/events/GlobalEventLoggerProvider`);
- forzar solo `opentelemetry-api`/`context` también lo hace fallar (`NoClassDefFoundError:
  io/opentelemetry/api/internal/ConfigUtil`, que usa el SDK 1.44).

Se revisará al subir de plataforma cuando el BOM de Quarkus incluya opentelemetry ≥ 1.67.

## Fuera del alcance de esta lista

- Plugins de Maven y artefactos `-deployment` de Quarkus (solo en tiempo de compilación; no van en la imagen).
- La etapa de construcción del Dockerfile (`maven:3.9.9-eclipse-temurin-17`) no forma parte de la imagen final.
- Frontend (npm): se trata en su propio documento.
