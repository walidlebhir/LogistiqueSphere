# 08: Accepter, refuser et démarrer une mission

**What to build:** Le chauffeur proposé accepte ou refuse sa mission ; une mission acceptée peut ensuite être démarrée par lui seul lorsqu'il est en service.

**Blocked by:** 07 — Affecter un chauffeur et un véhicule

**Status:** needs-triage

- [x] Le chauffeur proposé voit sa proposition et peut l'accepter ; affectation ACCEPTED et mission ASSIGNED sont cohérentes.
- [x] Refus avec motif → DECLINED, mission PLANNED, alerte dispatcher et possibilité de réaffectation ; historique conservé.
- [x] Le démarrage exige une affectation ACCEPTED pour ce chauffeur et un état/service compatible ; mission IN_PROGRESS au démarrage valide.
- [x] Un autre chauffeur, une affectation proposée/non acceptée ou révoquée, une mission hors tenant ou non démarrable ne permet pas une action non autorisée.
- [x] Les données personnelles nécessaires ne deviennent accessibles que pendant la mission active, avec masquage hors exécution.
- [ ] La vue Driver web affiche les actions et états cohérents ; tests transitions, accès et réaffectation.


## Comments

**Validation TDD (29/12/2026)** : RED: alerte dispatcher absente (404). GREEN: refus/alerte, réaffectation, démarrage et confidentialité du contact réel.

29 tests d’intégration PostgreSQL + 6 tests d’architecture : 35 réussis. Workflow mock, lint, i18n (1436 clés FR/EN/AR), build Vite réussis. Reste validation manuelle navigateur/caméra/signature/photo et CI Docker.
