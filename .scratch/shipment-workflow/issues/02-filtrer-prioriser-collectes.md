# 02: Filtrer et prioriser les collectes

**What to build:** Le dispatcher utilise les filtres métiers de la file pour repérer rapidement une expédition et traiter les offres prioritaires.

**Blocked by:** 01 — Afficher les collectes à planifier

**Status:** needs-triage

- [x] Les filtres date, agence (y compris non affectée), zone, offre et état sont utilisables sur la file autorisée ; les filtres compatibles se combinent.
- [x] Les offres express sont identifiables et prioritaires ; le tri et l'ordre des pages restent stables.
- [x] Filtres invalides refusés avec réponse et message traduits ; une recherche sans résultat présente un état vide.
- [x] Le filtrage ne révèle jamais une agence ou une expédition hors tenant/périmètre et fonctionne avant/après le rattachement agence selon l'état réel des données.
- [ ] Tests API : filtres seuls et combinés, pagination, priorité, isolation ; vérification UI fr/ar/en et RTL.

## Comments

### 2026-12-26 - Implémentation et revue

- TDD REST : statut, filtres combinés avant pagination, priorité EXPRESS et périmètre agence ; les journaux RED/GREEN sont conservés dans target. Les 15 scénarios REST passent sur PostgreSQL local isolé (39 migrations), dont les scénarios du ticket 01.
- Les dates utilisent le jour de collecte au fuseau du tenant (date de création si aucun créneau) ; zone = ville de collecte et offre = nom figé, recherche littérale insensible à la casse. Tri EXPRESS, date de création, identifiant. V39 ajoute le type figé sans réactiver les historiques non admissibles.
- Maven verify : BUILD SUCCESS, 253 tests recensés, 210 réussis, 0 échec/erreur, 43 ignorés (Docker indisponible). Tests d'architecture réussis. Front : build, lint sans erreur (2 avertissements préexistants), 1372 clés fr/en/ar alignées.
- Dernier critère non coché : exécution Testcontainers et revue visuelle desktop/RTL/mobile non réalisées. Le test de rattachement utilise encore une fixture SQL à ce stade ; il sera remplacé/complété via la commande réelle du ticket 03.
- Aucun commit : .git en lecture seule. Le développeur peut poursuivre le ticket suivant approuvé ; validation de livraison à compléter.

- Suite au ticket 03 : le test de filtrage avant/après rattachement passe désormais par la vraie commande HTTP, sans fixture SQL de rattachement. 18 tests REST locaux verts, dont les cas des tickets 01-03.
