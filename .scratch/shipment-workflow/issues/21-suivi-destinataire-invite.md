# 21: Permettre le suivi sécurisé du destinataire invité

**What to build:** Le destinataire utilise un lien de suivi sécurisé et consulte uniquement l'historique autorisé de son colis, y compris le récapitulatif de preuve de livraison.

**Blocked by:** 15 — Enregistrer la preuve POD et confirmer la livraison ; 19 — Afficher le suivi des expéditions du client

**Status:** needs-triage

- [x] Un jeton unique imprévisible d'au moins 128 bits d'entropie donne accès uniquement à l'expédition prévue ; lien délivré par canal transactionnel adapté, token absent des logs.
- [x] Le destinataire voit les événements autorisés, l'ETA si connue, le nom transporteur et, après DELIVERED, date/heure/méthode de preuve.
- [x] Aucun prix, moyen de paiement, autre expédition, signature brute, GPS live ou détail privé du transporteur n'est exposé.
- [x] Le lien expire 30 jours après livraison et peut être révoqué par l'expéditeur autorisé ; jetons invalides/expirés/révoqués n'exposent rien.
- [x] Vérifier l'autorisation de révocation, les frontières objet par objet et les protections d'accès public ; les notifications sont dédupliquées.
- [x] L'UI invitée existante ou intégrée au Marketplace affiche l'historique, la preuve minimale et les erreurs localisées.
- [x] Tests API/rest, expiration avec Clock fixe, révocation, confidentialité, preuve et UI fr/ar/en/RTL.

## Comments

**TDD 30/12/2026** : RED (401 sur le nouveau suivi invité), GREEN (parcours réel de réservation jusqu'à livraison), puis régression. Le jeton existant 256 bits, unique, est transmis par fragment URL et en-tête X-Guest-Tracking-Token (jamais en paramètre HTTP). GET `/api/v1/public/tracking/guest` retourne une projection dédiée minimale (transporteur, statut, ETA, événements autorisés, méthode/date POD uniquement après DELIVERED), 404 uniforme pour jeton manquant/invalide/expiré/révoqué, même limite IP que le suivi public. L'expéditeur authentifié B2B/B2C peut consulter, copier, prévisualiser et révoquer son lien (idempotent). V46 fixe la date terminale et la révocation. Expiration exacte à 30 jours ; les anciens états finaux sans date fiable sont fermés par défaut. Le jeton n'apparaît pas dans les événements ni le journal applicatif. Les logs de proxy/APM et le suivi SQL doivent également masquer les secrets en exploitation.

Notification : outbox SMS transactionnelle dédupliquée à la création de Shipment, PENDING/MISSING_CONTACT, relais HTTPS optionnel avec clé d'idempotence stable, SKIP LOCKED, reprise avec backoff, arrêt des liens inutilisables. Aucun SMS réel envoyé ou réception confirmée : configurer un prestataire compatible (GUEST_SMS_ENABLED, GUEST_SMS_WEBHOOK_URL, GUEST_SMS_WEBHOOK_KEY, GUEST_TRACKING_BASE_URL), et valider son contrat avant production. Pas de notification rétroactive ; copie manuelle disponible. Limiteur distribué, proxy de confiance et prérequis de sécurité globaux restent hors incrément.

Validation : 42 tests d'intégration PostgreSQL (incluant expiration à l'horloge fixe, déduplication et POD), puis 2/2 ciblés (propriétaire individuel et quota public partagé), 6/6 architecture. Maven verify BUILD SUCCESS : 281 tests, 211 réussis, 70 ignorés faute de Docker. Build React, lint sans erreur (deux avertissements préexistants), i18n 1618 clés FR/EN/AR, workflow mock complet, OpenAPI YAML valide. Navigateur en mode mock : lien invalide FR/EN/AR (dir=rtl), écran expéditeur, aperçu valide et révocation confirmée ; retour sur le lien révoqué refusé. L'envoi SMS auprès d'un prestataire réel reste à valider en environnement configuré.