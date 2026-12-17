---
name: ci-pipeline
description: Mettre en place ou modifier la chaîne d'intégration continue de LogiFlow (GitHub Actions) — build et tests Maven avec Testcontainers, tests d'architecture, lint/typecheck/tests des apps React et React Native, vérification du contrat OpenAPI et du client généré, clés i18n, analyse de dépendances et de secrets, build d'image Docker. À utiliser pour créer un workflow, corriger une CI rouge ou ajouter une étape de qualité.
---

# Pipeline CI

Projet : `logisphere/` (Maven wrapper, Java 21, tests Testcontainers qui exigent Docker), futur `web/`
(React/TS, React Native), `erp/` (Odoo addons Python). Fichiers : `.github/workflows/*.yml` à la racine du dépôt.

## Principes

1. La CI exécute **exactement** ce qu'un développeur lance en local (`./mvnw verify`, `pnpm lint typecheck test build`).
2. Une PR ne fusionne que si tous les jobs requis sont verts ; jamais de test désactivé pour passer.
3. Jobs déclenchés par chemin (`paths:`) pour ne pas tout reconstruire à chaque changement.
4. Permissions minimales (`permissions: contents: read`), actions épinglées sur une version (idéalement un SHA).
5. Aucun secret dans les logs ; secrets via `secrets.*`, jamais en clair dans le YAML.

## Workflow backend (`.github/workflows/backend.yml`)

```yaml
name: backend
on:
  pull_request:
    paths: ["logisphere/**", ".github/workflows/backend.yml"]
  push:
    branches: [main]
    paths: ["logisphere/**"]
permissions:
  contents: read
jobs:
  verify:
    runs-on: ubuntu-latest           # Docker disponible → Testcontainers s'exécutent réellement
    defaults: { run: { working-directory: logisphere } }
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: "21", cache: maven }
      - run: chmod +x mvnw && ./mvnw -B verify
        env:
          JWT_SECRET: ${{ secrets.CI_JWT_SECRET }}           # valeurs de test ≥ 32 octets
          INTERNAL_API_KEY: ${{ secrets.CI_INTERNAL_API_KEY }}
      - name: Vérifier que les tests d'intégration ont tourné
        # échoue si une suite *IntegrationTests a été ignorée (Docker absent)
        run: "! grep -l 'skipped=\"[1-9]' target/surefire-reports/TEST-*IntegrationTests.xml"
      - uses: actions/upload-artifact@v4
        if: always()
        with: { name: backend-reports, path: "logisphere/target/surefire-reports" }
```

Étapes à ajouter ensuite :
- **Contrat OpenAPI** : démarrer l'app (profil test) ou un test qui écrit `/v3/api-docs.yaml`, puis
  `git diff --exit-code docs/openapi.yaml` ; détecter les changements cassants (ex. `oasdiff breaking`).
- **Analyse de dépendances** : OWASP Dependency-Check ou Dependabot / `actions/dependency-review-action` sur PR.
- **Couverture** : JaCoCo, seuil sur les modules métier (entités et services).

## Workflow web (`.github/workflows/web.yml`)

```yaml
on: { pull_request: { paths: ["web/**"] } }
jobs:
  web:
    runs-on: ubuntu-latest
    defaults: { run: { working-directory: web } }
    steps:
      - uses: actions/checkout@v4
      - uses: pnpm/action-setup@v4
      - uses: actions/setup-node@v4
        with: { node-version: 22, cache: pnpm, cache-dependency-path: web/pnpm-lock.yaml }
      - run: pnpm install --frozen-lockfile
      - run: pnpm -r lint && pnpm -r typecheck && pnpm -r test -- --run
      - run: pnpm --filter api-client generate && git diff --exit-code   # client à jour avec le contrat
      - run: pnpm i18n:check                                             # clés fr/ar/en identiques
      - run: pnpm -r build
```
Playwright (parcours principaux) dans un job séparé, sur `main` ou avec étiquette de PR, contre le backend lancé en service.

## Sécurité de la chaîne

- **Secrets** : `gitleaks` (ou la détection de secrets GitHub) sur chaque PR — le dépôt a déjà contenu des valeurs par
  défaut de secrets dans `application.yaml`.
- **Image** : build de l'image backend + scan (Trivy) sur `main` ; échec sur vulnérabilité critique corrigeable.
- **SAST** : CodeQL Java/TypeScript (hebdomadaire + PR).

## Corriger une CI rouge

1. Lire le premier job en échec et le premier message d'erreur (pas le dernier).
2. Reproduire en local avec la même commande ; ne relancer que le test en échec (`-Dtest=...`).
3. Tests instables (concurrence, temps) : corriger la cause (horloge fixe, attente explicite), ne pas relancer en boucle.
4. Ne jamais pousser de commit vide ni désactiver un test pour obtenir du vert.

## Checklist

- [ ] Jobs backend et web requis dans la protection de branche `main`.
- [ ] Testcontainers effectivement exécutés en CI (pas ignorés).
- [ ] Contrat OpenAPI, client généré et clés i18n vérifiés.
- [ ] Analyse de secrets et de dépendances active.
