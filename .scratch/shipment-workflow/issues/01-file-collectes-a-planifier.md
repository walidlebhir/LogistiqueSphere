# 01: Afficher les collectes à planifier

**What to build:** Le dispatcher global ou l'administrateur voit les expéditions standard nationales à domicile issues de réservations confirmées, qui attendent une mission PICKUP, dans une file Business distincte de la liste des missions existantes.

**Blocked by:** None (can start immediately)

**Status:** needs-triage

- [x] Une réservation confirmée admissible produit une seule expédition et un seul colis ; un rejeu de BookingConfirmed ne crée aucun doublon et la publication critique est fiabilisée selon les contraintes de la spec.
- [x] La file paginée présente les expéditions admissibles CREATED ou READY_FOR_PICKUP sans mission de collecte active, avec numéro de suivi, état, informations minimales de planification et indication d'agence non affectée.
- [x] Les expéditions non confirmées, annulées, déjà collectées ou explicitement hors périmètre (international, dépôt, COD, OTP requis, données d'admissibilité insuffisantes) ne sont pas proposées pour ce parcours.
- [x] La file ne mélange pas des missions autonomes existantes avec des expéditions à collecter ; la liste actuelle des missions reste accessible.
- [x] Un ADMIN ou DISPATCHER global autorisé voit son transporteur seulement ; un dispatcher limité à une agence ne voit pas les expéditions non affectées ; 401/403/404 selon les règles d'accès.
- [x] L'écran gère chargement, erreur, vide et données, et les textes fr/ar/en.
- [ ] TDD via API REST et PostgreSQL/Testcontainers : éligibilité, rejeu, pagination, absence de fuite cross-tenant, architecture sans cycle. Contrat OpenAPI aligné.

## Comments

### 2026-12-26 — Implémentation et revue

- Ticket 01 uniquement. Cycle RED (test domaine non compilable avant l'ajout de l'admissibilité) → GREEN, puis tests REST et revue.
- Décision métier/technique validée par le mainteneur : le traitement critique de `BookingConfirmed` est exécuté avant commit dans la même transaction que la confirmation ; échec de création = rollback. Le registre durable global Spring Modulith reste un prérequis séparé avant production.
- V38 fige l'admissibilité et les informations nécessaires ; l'historique insuffisant est exclu sans backfill. Faute de seuil OTP configuré, une valeur déclarée positive reste exclue par précaution.
- La file est distincte des missions, filtrée avant pagination. Lecture cohérente tenant/agence, projection en base sans N+1 et exclusions transmises dans un tableau PostgreSQL.
- 9 scénarios REST réussis sur PostgreSQL 18.6 isolé, avec les 38 migrations : acceptation réelle B2B automatique, idempotence et réparation au rejeu, rollback, exclusions, missions, accès et pagination. La classe permanente utilise Testcontainers ; Docker est inaccessible depuis la session (permission refusée), donc la même suite a été exécutée avec une copie temporaire connectée à PostgreSQL local et sans les listeners de test Mockito. Copie et base temporaire supprimées après exécution.
- Frontend : compilation réussie, contrôle des 1 362 clés fr/ar/en réussi, lint sans erreur (deux avertissements préexistants). Les quatre états de l'écran sont implémentés ; pas de vérification visuelle automatique.
- Revue : correction du contrat OpenAPI, cohérence transactionnelle, fuseau tenant, mock et requête paginée. Le dernier critère reste non coché tant que l'exécution via Testcontainers n'a pas été possible.
- Validation globale Maven `verify` : BUILD SUCCESS, 247 tests recensés (210 réussis, 0 échec, 0 erreur, 37 ignorés par Testcontainers faute d'accès Docker), dont les 6 tests d'architecture Modulith. JAR Spring Boot généré. Agent Mockito chargé explicitement et MockMaker subclass temporaire dans `target` pour contourner le blocage local ; aucun changement au POM ni aux tests existants, configuration temporaire supprimée.
- Aucun commit effectué : le répertoire `.git` est en lecture seule dans l'environnement de travail. Les modifications préexistantes restent intactes.
