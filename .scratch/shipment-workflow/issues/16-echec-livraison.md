# 16: Déclarer un échec de livraison

**What to build:** Le chauffeur déclare une livraison impossible avec motif et preuve requise ; le dispatcher dispose d'un échec exploitable.

**Blocked by:** 14 — Confirmer le départ en livraison

**Status:** needs-triage

- [x] Pour une mission DELIVERY active, motifs ABSENT, WRONG_ADDRESS, REFUSED, ACCESS_DENIED, DAMAGED, OTHER ; justification/commentaire et preuve selon le motif, photo obligatoire si ABSENT.
- [x] L'échec valide produit mission FAILED, expédition DELIVERY_FAILED, événement horodaté et alerte au dispatcher, sans POD de succès.
- [x] Le dispatcher autorisé voit la file des échecs, le motif, les preuves filtrées et le nombre de tentatives observées.
- [x] Un chauffeur hors affectation/périmètre, état invalide ou photo obligatoire absente ne peut enregistrer l'échec.
- [x] Rejeu et concurrence n'augmentent pas artificiellement le compteur ; aucune régression de DELIVERED.
- [x] Tests API/intégration de l'échec, motif, preuve, confidentialité, déduplication et parcours UI.


## Comments

**TDD 29/12/2026** : POST fail-delivery reserve au chauffeur affecte apres depart, motifs normalises, photo privee obligatoire pour ABSENT et DAMAGED, commentaire obligatoire pour OTHER. Mission FAILED, expedition/colis DELIVERY_FAILED, segment STARTED, evenement unique, audit et alerte interne au dispatcher, aucun POD. File privee paginee avec motif, preuve et compteur; rejeu identique et deux requetes concurrentes dedupliquees, acces hors affectation refuse, DELIVERED non regressif. UI React chauffeur et dispatcher, FR/EN/AR.

Validation : 37 tests PostgreSQL + 6 architecture (43/43), Maven verify BUILD SUCCESS (275 tests, 210 reussis et 65 ignores en absence de Docker), build React, lint sans erreur, workflow mock et 1507 cles i18n FR/EN/AR. OpenAPI mis a jour et references resolues. Revue navigateur/camera sur appareil et fournisseur externe de SMS restent a verifier.
