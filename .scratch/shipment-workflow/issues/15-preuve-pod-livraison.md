# 15: Enregistrer la preuve POD et confirmer la livraison

**What to build:** Le chauffeur remet le colis standard au destinataire et confirme la livraison avec un scan correct, nom du réceptionnaire, signature, heure et position de preuve.

**Blocked by:** 14 — Confirmer le départ en livraison

**Status:** needs-triage

- [x] La mission DELIVERY est active et acceptée, le colis est OUT_FOR_DELIVERY et correspond au scan ; nom et signature privée valides obligatoires.
- [x] Horodatage et position GPS de preuve sont enregistrés ; seuil de 500 m avec justification en cas de dépassement/mesure indisponible, selon la spec validée ; ne pas inventer de coordonnées.
- [x] Confirmation réussie : POD unique, colis/expédition DELIVERED, segment et mission COMPLETED ; événement et notification de livraison fiables.
- [x] Une offre OTP/COD exclue, preuve manquante, mauvaise signature/référence ou acteur non habilité ne peut déclarer DELIVERED.
- [x] Aucun rejeu/collision ni événement tardif ne crée de deuxième POD ou ne fait régresser un état final.
- [x] Documents privés et droits d'accès ; signature brute et GPS privés, jamais affichés au suivi public/destinataire invité.
- [x] Tests d'intégration du flux et des gardes, preuve privée, idempotence, état final, notification et UI Driver/Business.


## Comments

**TDD 29/12/2026** : POD atomique : barcode exact, nom, signature JPEG/PNG privée liée au tenant/mission/affectation/colis, GPS et seuil 500 m calculé côté serveur, justification si GPS/adresse géocodée indisponible ou seuil dépassé, POD unique, DELIVERED, mission et segment COMPLETED. Rejeu stable sans seconde preuve ni second événement; état Business sans données privées. UI Driver scan, signature dessinée, géolocalisation volontaire et justification, FR/EN/AR.

Validation PostgreSQL : 34 tests métier + 6 tests d’architecture = 40 réussis. Workflow mock, build Vite, lint et parité i18n réussis. Revue manuelle navigateur (caméra, GPS, signature tactile), CI Docker et intégration du fournisseur de notifications externes restent à vérifier/compléter.

Validation finale : 40/40 tests PostgreSQL/architecture, Maven verify BUILD SUCCESS (272 tests, 210 réussis, 62 ignorés faute de Docker), build/lint/mock réussis et 1481 clés i18n FR/EN/AR. Agent Mockito préchargé localement pour contourner l’attachement dynamique Windows, sans modification du POM.
