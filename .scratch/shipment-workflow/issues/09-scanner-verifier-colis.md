# 09: Scanner et vérifier l'identité du colis

**What to build:** Durant une collecte acceptée et démarrée, le chauffeur scanne le QR/code-barres et voit si le colis attendu correspond avant de confirmer la prise en charge.

**Blocked by:** 04 — Générer et télécharger l'étiquette PDF ; 08 — Accepter, refuser et démarrer une mission

**Status:** needs-triage

- [x] Le scan lit l'identifiant stable réel de l'étiquette ; la mission active attend ce colis et l'interface indique correctement le résultat du contrôle.
- [x] Colis incorrect, non autorisé, mission non active ou colis non prêt : contrôle refusé sans transition de garde.
- [x] Le chauffeur peut renseigner l'état constaté du colis ; dommage signalé exige une photo avant la confirmation finale.
- [x] Le simple contrôle du scan ne déclare pas la collecte réalisée ni ne termine la mission ; la preuve de récupération est encore requise.
- [x] Le contrôle est côté serveur et les erreurs/états Driver sont traduits ; un acteur non affecté ne peut vérifier un colis hors périmètre.
- [ ] Tests comportementaux du scan, mauvais code, accès, absence de transition, contrat et interface.


## Comments

**Validation TDD (29/12/2026)** : RED: endpoint scan absent (404). GREEN: code stable, code incorrect, état non prêt, accès hors périmètre, aucune transition.

29 tests d’intégration PostgreSQL + 6 tests d’architecture : 35 réussis. Workflow mock, lint, i18n (1436 clés FR/EN/AR), build Vite réussis. Reste validation manuelle navigateur/caméra/signature/photo et CI Docker.
