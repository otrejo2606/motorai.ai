# Backend de Motoria (Quarkus, fast-jar). Construcción en dos etapas: Maven compila, la imagen final solo lleva el JRE.
# Uso: docker build -t motoria-backend backend/
FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline -DskipTests
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests

FROM eclipse-temurin:17.0.21.1_2-jre-alpine-3.24
RUN addgroup -S motoria && adduser -S -G motoria motoria
WORKDIR /app
COPY --from=build --chown=motoria:motoria /src/target/quarkus-app/lib/ ./lib/
COPY --from=build --chown=motoria:motoria /src/target/quarkus-app/*.jar ./
COPY --from=build --chown=motoria:motoria /src/target/quarkus-app/app/ ./app/
COPY --from=build --chown=motoria:motoria /src/target/quarkus-app/quarkus/ ./quarkus/
USER motoria
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -Djava.util.logging.manager=org.jboss.logmanager.LogManager"
# Interfaz de administración (métricas) en 9000: no se publica; solo la usan este chequeo y la red interna.
EXPOSE 9000
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=12 CMD wget -q -O /dev/null http://127.0.0.1:9000/q/metrics || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/quarkus-run.jar"]
