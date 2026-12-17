---
name: docker-local
description: Monter et maintenir l'environnement de développement local LogiFlow avec Docker Compose (PostgreSQL/PostGIS du backend sur 5433, Odoo 19 et sa base, futur conteneur logisphere), image Docker du backend Spring Boot (multi-étapes, utilisateur non root), variables .env et secrets. À utiliser pour démarrer l'environnement, ajouter un service ou dockeriser une application.
---

# Environnement Docker local

Existant : `erp/docker-compose.yaml` (projet `logisphere`) avec `odoo-db` (postgres:17), `odoo` (odoo:19.0, port 8069,
addons `./addons`), `logisphere-db` (postgis/postgis:17-3.5, **port 5433** car un PostgreSQL local occupe 5432).
Mots de passe dans `erp/.env` ; secrets du backend dans `logisphere/.env` (modèle `logisphere/.env.example`).

## Démarrer

```bash
cd erp && docker compose up -d logisphere-db          # base backend seule
docker compose up -d                                   # + Odoo (http://localhost:8069)
cd ../logisphere
# logisphere/.env : JWT_SECRET, INTERNAL_API_KEY (≥ 32 octets), DB_URL=jdbc:postgresql://localhost:5433/logisphere,
# DB_USERNAME / DB_PASSWORD = valeurs de erp/.env
./mvnw spring-boot:run                                 # Windows : mvnw.cmd spring-boot:run  → http://localhost:8081
```
Vérifier : `curl localhost:8081/actuator/health` → `UP` ; Swagger : `http://localhost:8081/swagger-ui.html`.

## Règles

1. **Aucun secret** dans `docker-compose.yaml` ni dans les images : uniquement `${VAR}` lues dans `.env`
   (non commité) ; fournir un `.env.example` à jour pour chaque nouveau paramètre.
2. Valeurs par défaut `${VAR:-valeur}` acceptables **en dev uniquement** ; jamais réutilisées en prod.
3. Bases séparées : Odoo a sa propre base ; le backend n'y accède jamais directement (RG-TR-37).
4. Chaque service a un `healthcheck` et les dépendances utilisent `condition: service_healthy`.
5. Volumes nommés pour les données ; `docker compose down -v` efface tout (prévenir avant de l'utiliser).
6. Ports exposés en local seulement si nécessaire (`127.0.0.1:5433:5432` pour éviter l'exposition réseau).

## Dockeriser le backend (`logisphere/Dockerfile`)

```dockerfile
# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline
COPY src src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -DskipTests \
 && java -Djarmode=tools -jar target/logisphere-*.jar extract --layers --launcher --destination /layers

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 app
WORKDIR /app
COPY --from=build /layers/dependencies/ ./
COPY --from=build /layers/spring-boot-loader/ ./
COPY --from=build /layers/snapshot-dependencies/ ./
COPY --from=build /layers/application/ ./
USER 10001
EXPOSE 8081
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
```
- Les tests tournent en CI, pas dans le build d'image (`-DskipTests` ici seulement).
- Vérifier la commande d'extraction des couches avec la doc Spring Boot 4 (`jarmode=tools`) ; alternative :
  `./mvnw spring-boot:build-image` (Buildpacks, sans Dockerfile).
- Ajouter `.dockerignore` : `target/`, `.idea/`, `.env`, `*.iml`.

Service compose correspondant (profil `app` pour ne pas le lancer par défaut) :

```yaml
  logisphere:
    build: ../logisphere
    profiles: ["app"]
    depends_on:
      logisphere-db: { condition: service_healthy }
    env_file: ../logisphere/.env
    environment:
      DB_URL: jdbc:postgresql://logisphere-db:5432/logisphere
    ports: ["8081:8081"]
    healthcheck:
      test: ["CMD-SHELL", "wget -qO- localhost:8081/actuator/health || exit 1"]
```
(l'image JRE Temurin n'a pas toujours `wget`/`curl` : sinon s'appuyer sur la sonde de l'orchestrateur.)

## Services à ajouter plus tard (selon besoin)

| Service | Usage | Image |
|---|---|---|
| MinIO | stockage objet privé des documents (étiquettes, POD) — URL signées | `minio/minio` |
| Mailpit | capturer les emails d'activation en dev (remplace les logs) | `axllent/mailpit` |
| Redis | limitation de débit multi-instances, cache | `redis:7` |
| Front Marketplace/Business | `vite dev` en local hors Docker (plus rapide) | — |

## Dépannage

- Port 5433 pris → changer le port hôte, et `DB_URL`.
- `Validate failed: Migrations have failed validation` → une migration appliquée a été modifiée : la restaurer et
  créer une nouvelle version (skill `flyway-migration`) ; en dev seulement, repartir d'une base vide.
- L'application refuse de démarrer : `JWT_SECRET`/`INTERNAL_API_KEY` absents ou < 32 octets.

## Checklist

- [ ] `.env.example` à jour, `.env` ignoré par git.
- [ ] Healthchecks et `depends_on: service_healthy`.
- [ ] Image backend non root, sans secret, multi-étapes.
