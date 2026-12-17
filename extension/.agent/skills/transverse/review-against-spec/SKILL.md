---
name: review-against-spec
description: Relire une modification (diff, branche ou PR) de LogiFlow contre la spécification métier et les règles techniques — chaque règle RG-* couverte et testée, isolation tenant, sécurité, transactions, contrat d'API, migrations, i18n. À utiliser avant de déclarer une fonctionnalité terminée ou de fusionner.
---

# Revue contre la spécification

Entrées : le diff (`git diff main...HEAD`), le plan (`extension/plans/…`, skill `spec-to-plan`), le fichier acteur,
`00_regles_transverses.md`, `ARCHITECTURE.md`.

## Étapes

1. **Traçabilité** : construire le tableau règle → code → test.

   | Règle / critère | Implémenté où (fichier:ligne) | Testé par | Statut |
   |---|---|---|---|
   | RG-TR-34 devis expiré | `Quote.accept` | `QuoteTest.expiredQuote…` | OK / Manquant / Écart |

   Toute règle du plan sans test = **Manquant**. Tout comportement du code non prévu par la spec = **Écart** à justifier.
2. **Grille technique** (s'appuyer sur la checklist de chaque skill) :
   - Architecture : couches respectées, aucune entité hors module, `allowedDependencies` sans cycle (`spring-module`).
   - Isolation : repositories filtrés par `tenant_id`, 404 cross-tenant, pas de `tenantId` du corps, vues partenaire
     sans prix ni commission (`multi-tenant-isolation`).
   - Sécurité : endpoint authentifié, `requireRole` dans le service, MFA pour ADMIN/ACCOUNTANT, rien de sensible
     dans logs/JWT/erreurs (`securite-authentification`).
   - Transactions : pas d'I/O externe dans une transaction, `@Version` sur les agrégats concurrents, idempotence des
     opérations rejouables, outbox pour l'externe (`transactions-concurrence`, `outbox-inbox`).
   - États : transitions = diagramme de la spec, états finaux sans régression (`machine-etats`).
   - Migrations : nouvelle version, aucune modifiée, compatibles N-1 (`flyway-migration`).
   - Contrat : codes d'erreur, validation, pagination, `openapi.yaml` régénéré, pas de changement cassant (`api-contract`).
   - Front : 4 états, gardes de rôle, i18n fr/ar/en + RTL (`ui-feature`, `i18n-rtl`).
   - Tests : réellement exécutés (Testcontainers non ignorés) (`tests-backend`).
3. **Vérifier en exécutant** : `./mvnw verify`, tests front ; ne pas se contenter de lire.
4. **Rapport** : lister les constats par gravité — Bloquant (règle métier ou sécurité violée), Important
   (test manquant, écart non justifié), Mineur (lisibilité). Chaque constat : fichier:ligne, règle, correction proposée.
5. Mettre à jour `ARCHITECTURE.md` (§6 choix, §7 limites) si la modification change l'architecture ou ajoute une limite.

## Règles

- Ne pas approuver avec un constat Bloquant ouvert.
- Ne pas réécrire la spec pour coller au code : signaler l'écart et demander la décision.
- Pour une revue de sécurité approfondie, lancer aussi `/security-review` ; pour les bugs, `/code-review`.
