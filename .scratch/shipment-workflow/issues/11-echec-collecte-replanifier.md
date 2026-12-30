# 11: Déclarer un échec de collecte et permettre la replanification

**What to build:** Le chauffeur signale un expéditeur absent ou un colis manquant sans simuler de collecte ; le dispatcher retrouve le travail à planifier.

**Blocked by:** 06 — Annuler une mission et remettre le colis à planifier ; 10 — Enregistrer la preuve et confirmer la collecte

**Status:** needs-triage

- [x] Depuis une mission de collecte acceptée et en cours, le chauffeur déclare un échec de collecte motivé ; le système refuse une déclaration non autorisée.
- [x] Mission FAILED, historique d'échec et alerte dispatcher ; aucune transition vers PICKED_UP et aucune preuve de collecte réussie créée.
- [x] Tant que le colis n'a pas été collecté, la file le rend de nouveau planifiable ; nouvelle mission sans duplication possible.
- [x] Une collecte achevée ne peut pas être convertie en échec par un rejeu ; événement/clé idempotents et états cohérents.
- [x] Le dispatcher consulte le motif ; l'UI Driver/Business présente les états et erreurs appropriés.
- [x] Tests d'intégration : absence, rejeu, replanification, conflit et accès/tenant.


## Comments

**TDD 29/12/2026 (validation automatisée réussie)** : RED PostgreSQL, alerte PICKUP_FAILED absente ; RED MISSING_PARCEL (400) ; RED mock, alerte absente. Implémentation transactionnelle du POST /fail (clé d’idempotence optionnelle pour compatibilité), événement FAILED sans changement de garde/segment, alerte privée avec motif, nouvelle mission sur le même segment. Interface chauffeur/dispatcher, mock complet, contrat OpenAPI et architecture actualisés. Build Vite et lint sans erreur (avertissements préexistants), i18n 1441 clés FR/EN/AR, workflow mock réussi. Validation finale : 31 tests PostgreSQL locaux + 6 tests architecture, 37 réussis / 0 échec. Cas couverts : absence, colis manquant même CREATED, motif/rejeu, nouvelle clé, autre chauffeur/tenant, replanification sur même segment et refus après collecte réussie. Test UI manuel et suite Docker restent à effectuer.

Vérification Maven globale récupérée : BUILD SUCCESS, 269 tests, 210 réussis, 59 ignorés (Docker indisponible).
