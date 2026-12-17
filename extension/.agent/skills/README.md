# Skills techniques LogiFlow / logisphere — catégorie 1

Skills Claude Code (un dossier par skill, fichier `SKILL.md` avec `name` et `description`).
Chaque skill donne les étapes, les règles techniques non négociables et une checklist, en s'appuyant sur
`extension/specifications/` (surtout `00_regles_transverses.md`), `extension/conception_bdd/` et `logisphere/docs/ARCHITECTURE.md`.

Pour que Claude Code les charge automatiquement, copier (ou lier) les dossiers de skills dans
`<racine du dépôt>/.claude/skills/<nom>/SKILL.md` (ou `~/.claude/skills/` pour tous les projets).

## Backend (`backend/`)

| Skill | Quand l'utiliser |
|---|---|
| `spring-module` | Créer/compléter un module Spring Modulith (couches, DTO, entités, dépendances) |
| `transactions-concurrence` | `@Transactional`, propagation, `@Version`, verrous, UPDATE conditionnel, idempotence, retry |
| `outbox-inbox` | Outbox transactionnelle, inbox idempotente, webhooks PSP et sortants, correlation_id |
| `multi-tenant-isolation` | `tenant_id`, repositories filtrés, 404 cross-tenant, RLS PostgreSQL |
| `securite-authentification` | Spring Security, JWT/refresh, MFA TOTP, RBAC par tenant, débit, secrets, audit |
| `flyway-migration` | Nouvelle migration, conventions de types, expand/contract |
| `api-contract` | Endpoint REST contract-first OpenAPI, codes, ProblemDetail, Idempotency-Key |
| `machine-etats` | Statuts et transitions (réservation, expédition, mission…) |
| `tests-backend` | Tests unitaires, architecture, Testcontainers, sécurité, concurrence |

## Frontend (`frontend/`)

| Skill | Quand l'utiliser |
|---|---|
| `ui-feature` | Écran/feature React-TS (Marketplace, Business) |
| `api-client` | Client TS généré depuis OpenAPI, jetons, refresh, MFA, erreurs |
| `i18n-rtl` | Textes fr/ar/en, formats, fuseaux, mise en page RTL |
| `driver-mobile-offline` | App chauffeur React Native hors connexion, GPS, POD, COD |

## DevOps (`devops/`)

| Skill | Quand l'utiliser |
|---|---|
| `docker-local` | Compose local (PostGIS 5433, Odoo), Dockerfile backend |
| `ci-pipeline` | GitHub Actions : Maven + Testcontainers, web, contrat, sécurité |
| `release-deploiement` | Version, migrations compatibles, prérequis production, retour arrière |
| `observabilite` | correlation_id, logs JSON sans PII, Actuator, métriques, alertes |

## Transverse (`transverse/`)

| Skill | Quand l'utiliser |
|---|---|
| `spec-to-plan` | Transformer une spec acteur en plan et tâches |
| `review-against-spec` | Relire un changement contre la spec et les skills |

## Ordre type pour une fonctionnalité

`spec-to-plan` → `flyway-migration` → `machine-etats` / `spring-module` (+ `transactions-concurrence`,
`multi-tenant-isolation`, `securite-authentification`, `outbox-inbox`) → `api-contract` → `tests-backend` →
`api-client` → `ui-feature` + `i18n-rtl` → `review-against-spec`.
