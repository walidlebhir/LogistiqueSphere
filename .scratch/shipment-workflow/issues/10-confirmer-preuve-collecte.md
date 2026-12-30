# 10: Enregistrer la preuve et confirmer la collecte

**What to build:** Le chauffeur confirme une collecte réelle après scan du colis correct, contrôle d'état et preuve privée de récupération (signature ou photo).

**Blocked by:** 09 — Scanner et vérifier l'identité du colis

**Status:** needs-triage

- [x] Le scan doit correspondre au colis, la mission est IN_PROGRESS et l'affectation acceptée ; preuve de récupération valide obligatoire ; en cas de dommage, photo obligatoire.
- [x] La confirmation valide enregistre SCAN_PICKUP, met le colis et l'expédition PICKED_UP, démarre le segment si nécessaire et termine la mission PICKUP.
- [x] La preuve est stockée de manière privée et vérifiée ; aucune URL arbitraire ne vaut preuve. Une fin générique de mission liée sans scan/preuve est interdite.
- [x] Même intention rejouée avec même clé/contenu : résultat initial, un seul effet et événement ; contenu différent : 422 ; concurrence/transition invalide : 409.
- [x] L'événement append-only contient les références, l'acteur, les horodatages ; notification de collecte fiable et audit lorsqu'applicables, sans fuite de données.
- [x] Le dispatcher et le chauffeur voient la collecte terminée ; le colis ne réapparaît pas à planifier.
- [ ] Tests API/intégration : preuve manquante, autorisations, idempotence, transaction/cohérence, états, interface et architecture.


## Comments

**Validation TDD (29/12/2026)** : RED: fin générique acceptée sans preuve. GREEN: preuves privées JPEG/PNG, garde et segment, événement unique, confirmation concurrente, rejeu et notification dispatcher.

29 tests d’intégration PostgreSQL + 6 tests d’architecture : 35 réussis. Workflow mock, lint, i18n (1436 clés FR/EN/AR), build Vite réussis. Reste validation manuelle navigateur/caméra/signature/photo et CI Docker.
