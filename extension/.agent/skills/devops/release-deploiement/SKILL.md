---
name: release-deploiement
description: Préparer et livrer une version de LogiFlow — numéro de version, notes de version, image Docker taguée, migrations Flyway compatibles (expand/contract), configuration par environnement et secrets, rôles PostgreSQL séparés, déploiement progressif, vérifications après déploiement et retour arrière. À utiliser avant toute mise en recette ou en production.
---

# Release et déploiement

Références : `ARCHITECTURE.md` §5 et §7 (limites à lever avant la production), skills `flyway-migration`,
`securite-authentification`, `multi-tenant-isolation`, `ci-pipeline`.

## Pré-requis « production » (bloquants tant qu'ils ne sont pas faits)

| Sujet | État actuel | Exigence |
|---|---|---|
| RLS PostgreSQL | absent | politiques sur les tables privées, rôle applicatif sans `BYPASSRLS` |
| Rôles DB | un seul utilisateur | `logisphere_owner` (Flyway) ≠ `logisphere_app` (runtime) |
| Secrets | valeurs par défaut dans `application.yaml` | aucune valeur par défaut, coffre/variables d'env, rotation |
| Emails | lien d'activation dans les logs | envoi réel via outbox, jeton jamais journalisé |
| MFA | absente | obligatoire ADMIN/ACCOUNTANT (RG-TR-04) |
| Événements | sans registre de publication | `event_publication` Spring Modulith |
| Limitation de débit | absente | sur `/auth/**` |
| Swagger UI | public | désactivé ou protégé |

## Versionnement

- SemVer `MAJEUR.MINEUR.CORRECTIF` ; version Maven (`pom.xml`) et tag git `vX.Y.Z` identiques.
- Image : `ghcr.io/<org>/logisphere:X.Y.Z` + `:sha-<commit>` ; jamais déployer `latest`.
- Notes de version : fonctionnalités (avec IDs de spec), migrations (numéros V…), changements de contrat API,
  actions manuelles, risques.

## Étapes d'une release

1. Geler `main` : CI verte (backend, web, sécurité).
2. Vérifier les migrations de la release : **compatibles avec la version N-1 du code** (expand/contract), pas de
   verrou long, index `CONCURRENTLY` séparés.
3. Contrat API : aucun changement cassant sur `/api/v1` (app chauffeur installée en anciennes versions).
4. Mettre la version, tag, construire l'image (CI), scanner l'image.
5. **Recette** : déployer, `flyway info` puis migrate (job séparé avec l'utilisateur owner), smoke tests :
   `/actuator/health`, login, parcours principal (devis → réservation), test d'isolation tenant.
6. **Production** : sauvegarde/point de restauration de la base vérifié → migrations → déploiement progressif
   (rolling ou canary) → surveillance 30 min (erreurs 5xx, latence, outbox `DEAD`, échecs de login).
7. Publier les notes de version ; informer Odoo/partenaires si un contrat d'intégration change.

## Configuration par environnement

- Profils Spring `dev`, `test`, `prod` ; en prod : `springdoc.swagger-ui.enabled=false`,
  `management.endpoints.web.exposure.include=health,info,prometheus`, logs JSON.
- Toutes les valeurs sensibles par variables d'environnement injectées par l'orchestrateur/coffre ;
  `JWT_SECRET` et `INTERNAL_API_KEY` différents par environnement.
- Sondes : `/actuator/health/liveness` et `/actuator/health/readiness`.

## Retour arrière

- Le code se redéploie à la version précédente (image taguée) ; **les migrations ne se défont pas** : c'est pourquoi
  elles doivent rester compatibles N-1. Une correction de schéma = nouvelle migration.
- Données corrompues : restauration ponctuelle (PITR) uniquement après décision explicite — action irréversible.

## Checklist

- [ ] Tous les bloquants « production » levés ou acceptés par écrit.
- [ ] Migrations relues, compatibles N-1, testées sur une copie anonymisée de la prod.
- [ ] Image taguée, scannée, sans secret.
- [ ] Smoke tests recette verts ; plan de retour arrière écrit.
- [ ] Notes de version publiées.
