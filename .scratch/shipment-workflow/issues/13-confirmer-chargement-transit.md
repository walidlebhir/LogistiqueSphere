# 13: Confirmer le chargement et passer à IN_TRANSIT

**What to build:** Le chauffeur exécute une mission DELIVERY acceptée et démarrée, puis enregistre le chargement du colis collecté pour rendre le transit observable.

**Blocked by:** 12 — Planifier la mission de livraison directe

**Status:** needs-triage

- [x] SCAN_LOAD valide appartient au colis et à la mission du chauffeur autorisé ; colis/expédition passent de PICKED_UP à IN_TRANSIT.
- [x] Chargement avant collecte, mauvais colis, mission non active ou état interdit sont refusés sans modification.
- [x] Le scan rejoué avec même clé n'ajoute aucun effet ni événement ; contenu différent avec même clé refusé conformément au contrat.
- [x] L'événement de suivi conserve le temps terrain et serveur ; l'état est cohérent avec le segment et la mission.
- [x] Les vues Driver/Business reflètent le transit ; tests API, transitions, sécurité, événement et idempotence.


## Comments

**TDD 29/12/2026** : RED API scan-load absente (404). Implémentation transactionnelle acceptation et mission active, identité colis et véhicule, transition IN_TRANSIT et événement SCAN_LOAD unique, rejeu et dates, aucun OUT_FOR_DELIVERY. UI Driver scanner caméra/saisie, Business compteur de colis scannés. Validation GREEN ciblée : 1 test intégration + 6 architecture réussis. Workflow mock complet, lint, build Vite, 1458 clés FR/EN/AR. Suite PostgreSQL complète réussie ; vérification manuelle navigateur et CI Docker restent à effectuer.

Validation commune finale : 33 tests d’intégration PostgreSQL + 6 tests d’architecture = 39 tests réussis.

Maven verify : BUILD SUCCESS, 271 tests, 210 réussis, 61 ignorés faute de Docker. Les 33 tests métier concernés ont été exécutés séparément sur PostgreSQL local.
