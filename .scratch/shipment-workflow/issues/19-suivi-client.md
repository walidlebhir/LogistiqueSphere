# 19: Afficher le suivi des expéditions du client

**What to build:** Le client authentifié consulte l'avancement et l'historique de transport de ses propres expéditions depuis Marketplace.

**Blocked by:** 18 — Afficher l'historique opérationnel du dispatcher

**Status:** needs-triage

- [x] L'écran client affiche les événements de transport autorisés, le statut, le transporteur et l'ETA si connue pour la réservation/expédition du client.
- [x] L'accès utilise la règle de propriété de réservation ou le périmètre organisationnel existant ; une expédition d'un autre client est introuvable.
- [x] Les détails internes de missions, affectations et données privées du transporteur ne sont pas exposés au client inutilement ; preuve/document soumis à contrôle d'accès.
- [x] Les statuts et événements sont ordonnés et traduits, avec états chargement/vide/erreur et rendu responsive.
- [x] Un événement valide de collecte apparaît ; les événements des autres étapes alimentent automatiquement le suivi quand ces tickets sont livrés.
- [x] Tests API autorisation/filtrage et parcours client, i18n/RTL.

## Comments

**TDD 30/12/2026** : RED (404 sur l'historique client), GREEN (parcours réel de réservation jusqu'à livraison, 7/7 avec architecture), puis autorisation propriétaire individuel, organisation active, membre retiré, liste paginée, événements tardifs ordonnés sans changement du statut, GPS et charges utiles exclus. Les API GET `/api/v1/customers/me/bookings` et `/api/v1/customers/me/bookings/{bookingId}/history` vérifient la propriété avant résolution de l'expédition. La preuve est limitée à la méthode et à l'heure après livraison, sans signature brute. UI Marketplace « Mes expéditions », lien depuis les réservations B2B et historique client FR/EN/AR, état courant et statut par colis, ETA enregistrée seulement, dates locales, chargement/vide/erreur. Le parcours de création de réservation B2C reste hors du périmètre ; propriété individuelle validée par fixture de réservation confirmée.

Validation : 42 tests PostgreSQL + 6 architecture (48/48), Maven verify BUILD SUCCESS (280 tests, 210 réussis, 70 ignorés en absence de Docker), build React, lint sans erreur (deux avertissements préexistants), workflow mock complet et 1603 clés i18n FR/EN/AR. Navigateur en mode mock : liste et détail avec authentification, état sans événement, affichage mobile 390 px RTL et traduction; absence de débordement horizontal détectée. OpenAPI valide.
