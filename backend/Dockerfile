# Contexto de build: raiz do repositório (as migrações ficam em database/migrations).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace/backend

COPY backend/pom.xml .
RUN mvn -B -q dependency:go-offline

COPY backend/src ./src
COPY database/migrations ../database/migrations
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 app

COPY --from=build /workspace/backend/target/bim-inspector-backend-*.jar app.jar

USER app
EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --start-period=40s --retries=5 \
  CMD curl -fsS http://localhost:8080/actuator/health/liveness || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
