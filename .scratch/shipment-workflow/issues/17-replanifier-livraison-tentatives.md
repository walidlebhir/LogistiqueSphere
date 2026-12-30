# 17: Replanifier une livraison et contrôler les tentatives

**What to build:** Le dispatcher prévoit une nouvelle livraison après échec tant que le nombre de tentatives autorisé n'est pas atteint.

**Blocked by:** 16 — Déclarer un échec de livraison

**Status:** needs-triage

- [x] Pour une expédition DELIVERY_FAILED, un dispatcher habilité planifie une nouvelle mission datée, liée au même colis/segment, avec une affectation manuelle valide.
- [x] Le colis reste DELIVERY_FAILED jusqu'au départ réellement confirmé de la nouvelle tentative ; OUT_FOR_DELIVERY uniquement par action autorisée.
- [x] La limite de l'offre s'applique si définie, sinon 3 tentatives au total ; compter les tentatives exécutées seulement, pas les brouillons, annulations ou rejeux.
- [x] Une seule mission DELIVERY active par colis ; planifications concurrentes protégées, aucune nouvelle tentative standard au plafond.
- [x] Au plafond, le dispatcher voit une décision nécessaire ; aucun retour à l'expéditeur, relais, changement final ou frais automatiquement inventé.
- [x] Tests API/intégration des tentatives 1–3, blocage 4e, concurrence, sécurité, et UI de replanification.


## Comments

**TDD 29/12/2026** : limite optionnelle sur l'offre figee dans le snapshot et l'expedition (3 par defaut). Nouvelle mission liee au meme colis/segment et a l'echec precedent avec affectation manuelle valide. Le chargement et l'acceptation ne changent pas DELIVERY_FAILED; seuls les departs comptes, y compris les notifications durables par depart. Tests : tentatives 1-3, quatrieme refusee, plafond personnalise 1, annulation neutre, deux planifications concurrentes (201/409), dernier echec obligatoire, pas de decision finale automatique. UI React de replanification date/creneau/chauffeur/vehicule avec etat decision requise, FR/EN/AR.

Validation : 37 tests PostgreSQL + 6 architecture (43/43), Maven verify BUILD SUCCESS (275 tests, 210 reussis et 65 ignores en absence de Docker), build React, lint sans erreur, workflow mock et 1507 cles i18n FR/EN/AR. OpenAPI mis a jour et references resolues. Revue navigateur/camera sur appareil et fournisseur externe de SMS restent a verifier.
