# 20: Permettre le suivi public par numéro

**What to build:** Un visiteur saisit un numéro de suivi valide pour voir un résumé public minimal, sans accéder aux informations privées.

**Blocked by:** 10 — Enregistrer la preuve et confirmer la collecte

**Status:** needs-triage

- [x] Par numéro de suivi valide : seulement statut courant, ville de la dernière étape et ETA si connue ; ne pas fabriquer de ville/date.
- [x] Ne pas exposer nom, téléphone, adresses complètes, signature, GPS, missions, prix, paiement ou données privées.
- [x] Un numéro inconnu ne révèle pas de données ; limitation de débit configurable (20 recherches/min/IP par défaut selon spec), avec 429 et Retry-After.
- [x] L'écran public valide la saisie et affiche résultat, état vide ou erreur traduite et responsive.
- [x] Le résumé reflète les événements réels et n'affiche pas un état final fictif.
- [x] Tests d'intégration API publique, filtrage des champs, numéro invalide/inconnu, débit, UI et accessibilité.

## Comments

**TDD 30/12/2026** : RED (401 sur le nouveau suivi public), GREEN (8/8 avec architecture), puis régression complète. GET `/api/v1/public/tracking?trackingNumber=LS...` ne renvoie que `status`, `lastCity`, `estimatedDeliveryAt`. Statut réel de l'agrégat; ville de la dernière étape de collecte/livraison attestée, ETA enregistrée uniquement, jamais d'adresse ni document, aucune position GPS. Numéro LS + 12 chiffres, 400 invalide, 404 inconnu, 429 avec Retry-After. Fenêtre glissante 60 s par adresse IP du pair, 20 appels/min par défaut configurable via `TRACKING_PUBLIC_REQUESTS_PER_MINUTE`, recherches invalides/inconnues comptées. Les en-têtes X-Forwarded-For non fiables ne contournent pas la limite. Limiteur borné en mémoire par instance ; un déploiement horizontal nécessite un limiteur distribué et un proxy correctement configuré. UI accessible sur Marketplace et formulaire d'accueil relié à la page de suivi, FR/EN/AR, états résultat/vide/erreur, aucune donnée privée.

Validation : 42 tests PostgreSQL + 6 architecture (48/48), Maven verify BUILD SUCCESS (280 tests, 210 réussis, 70 ignorés en absence de Docker), build React, lint sans erreur (deux avertissements préexistants), workflow mock (20 recherches puis 429), 1603 clés i18n, OpenAPI valide. Navigateur en mode mock : validation du format, numéro inconnu, numéro valide, résultat minimal, FR/EN/AR et RTL mobile 390 px sans débordement horizontal. Le lien invité du ticket 21 reste hors périmètre.
