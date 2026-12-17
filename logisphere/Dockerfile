# syntax=docker/dockerfile:1
# Backend Spring Boot logisphere (Java 21) : build Maven puis image JRE légère.

# --- Étape 1 : compilation ---
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# Dépendances d'abord (couche mise en cache tant que pom.xml ne change pas)
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests \
    && cp target/*.jar /app/app.jar

# --- Étape 2 : exécution ---
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system spring && useradd --system --gid spring spring
COPY --from=build /app/app.jar app.jar
USER spring
EXPOSE 8081
# Secrets (JWT_SECRET, INTERNAL_API_KEY >= 32 caractères) et base (DB_URL, DB_USERNAME, DB_PASSWORD)
# sont fournis par variables d'environnement au lancement, jamais dans l'image.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
