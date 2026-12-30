# 14: Confirmer le départ en livraison

**What to build:** Le chauffeur confirme le départ vers le destinataire après le chargement valide et le client peut constater la mise en livraison.

**Blocked by:** 13 — Confirmer le chargement et passer à IN_TRANSIT

**Status:** needs-triage

- [x] Un colis IN_TRANSIT avec mission DELIVERY appropriée et acceptée passe OUT_FOR_DELIVERY lorsque le départ est confirmé.
- [x] Un départ sans chargement valide, par une autre personne ou depuis un état interdit est refusé ; aucun saut depuis PICKED_UP dans ce parcours.
- [x] Un événement de suivi de départ et une notification transactionnelle du destinataire sont déclenchés de manière fiable et dédupliquée.
- [x] Rejeu de la même intention ne crée ni deuxième événement ni deuxième notification logique ; audit/horodatage cohérents.
- [x] L'UI Driver et Business affiche l'état ; tests d'intégration des transitions, portée, idempotence et notification.


## Comments

**TDD 29/12/2026** : RED : API de départ inexistante (404 au lieu du conflit attendu). GREEN : commande transactionnelle depart-delivery sur chargement IN_TRANSIT et affectation autorisée; mission active, OUT_FOR_DELIVERY, timestamp de départ, historique unique et audit. Demande notification destinataire durable et dédupliquée (PENDING si téléphone disponible, MISSING_CONTACT sinon). Driver, Dispatch et statut Business authentifié implémentés; aucun envoi SMS réel car le client fournisseur est un squelette et aucun fournisseur n'est configuré.

Validation PostgreSQL : 34 tests métier + 6 tests d’architecture = 40 réussis. Workflow mock, build Vite, lint et parité i18n réussis. Revue manuelle navigateur (caméra, GPS, signature tactile), CI Docker et intégration du fournisseur de notifications externes restent à vérifier/compléter.

Validation finale : 40/40 tests PostgreSQL/architecture, Maven verify BUILD SUCCESS (272 tests, 210 réussis, 62 ignorés faute de Docker), build/lint/mock réussis et 1481 clés i18n FR/EN/AR. Agent Mockito préchargé localement pour contourner l’attachement dynamique Windows, sans modification du POM.
