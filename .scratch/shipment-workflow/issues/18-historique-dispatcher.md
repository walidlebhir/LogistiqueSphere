# 18: Afficher l'historique opérationnel du dispatcher

**What to build:** Le dispatcher consulte une chronologie d'expédition dans son périmètre, permettant de superviser les opérations réellement réalisées.

**Blocked by:** 10 — Enregistrer la preuve et confirmer la collecte

**Status:** needs-triage

- [x] Sur le détail d'une expédition autorisée, afficher les tracking events disponibles, missions, affectations, état et preuves accessibles.
- [x] Les événements append-only sont ordonnés par occurred_at et conservent le temps reçu ; événements tardifs autorisés restent visibles sans régression d'état.
- [x] La collecte confirmée introduite au ticket 10 est visible ; les événements futurs de transit/livraison/échec sont présentés selon le journal, sans statuts inventés.
- [x] Une expédition ou preuve hors tenant/agence n'est pas révélée ; accès document privé contrôlé.
- [x] Gérer état vide, erreurs, horodatages localisés, statut traduit et expérience RTL.
- [x] Tests API intégrés de chronologie, tri, accès et UI Business.

## Comments

**TDD 29/12/2026** : RED (API absente, 404), GREEN (lecture historique), puis tests de contrat de chronologie et de securite. Deux routes GET dans le perimetre du dispatcher : liste paginee/recherche tracking et historique par expedition. Le statut actuel provient de l'agregat ; le journal reste append-only, trie par occurredAt, receivedAt, id, sans recalcul d'etat. Les preuves disponibles et rattachees aux faits sont autorisees par tenant/agence et telechargees via les routes privees existantes, sans URL de stockage ni payload brut. UI Business Suivi : historique, segments, colis, missions, affectations, source/acteur, dates terrain et serveur avec fuseau tenant, erreurs et etats vides, traductions FR/EN/AR et RTL.

Validation : 39 tests PostgreSQL + 6 architecture (45/45), Maven verify BUILD SUCCESS (277 tests, 210 reussis et 67 ignores en absence de Docker), build React, lint sans erreur (2 avertissements preexistants), workflow mock et 1569 cles i18n FR/EN/AR. OpenAPI valide, toutes les references resolues. Verification visuelle sur navigateur non finalisee ; tests du workflow simule reussis.
