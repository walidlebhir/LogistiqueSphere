---
name: driver-mobile-offline
description: Développer l'application chauffeur LogiFlow en React Native avec fonctionnement hors connexion — file d'actions locale idempotente (scans, POD, échecs, COD), synchronisation ordonnée par occurred_at, conflits et états finaux, GPS uniquement pendant une mission active, stockage sécurisé et minimisation des données. À utiliser pour toute fonctionnalité de l'app Driver.
---

# Application chauffeur (React Native, hors connexion)

Références : `extension/specifications/08_chauffeur.md`, règles RG-TR-20, 21, 40, 61, 63
(`00_regles_transverses.md`), `LogiFlow_Specifications_Fonctionnelles.md` §5 (DRV-01 … DRV-11).

## Principes

1. **Le chauffeur ne voit que ses missions affectées** (contrôle serveur ; l'app ne fait que refléter).
2. **Hors connexion d'abord** : toute action terrain (scan collecte/chargement/remise, POD, échec motivé, encaissement COD,
   incident) est enregistrée localement puis envoyée quand le réseau revient.
3. Chaque action locale reçoit **à sa création** :
   - `idempotencyKey` (UUID v4/v7) → `tracking_event.idempotency_key` UNIQUE côté serveur (RG-TR-40) ;
   - `occurredAt` (heure terrain, horloge de l'appareil + décalage serveur mesuré au dernier sync) → ordre RG-TR-21 ;
   - `missionId`, `parcelId`, position si mission active.
4. Le serveur fait foi : un événement tardif sur une expédition finale est **accepté mais sans effet** (RG-TR-20) ;
   l'app affiche l'état renvoyé par le serveur après synchronisation.

## Architecture locale

```text
apps/driver/src/
  offline/outbox.ts       file persistante (SQLite : expo-sqlite / op-sqlite ou WatermelonDB)
  offline/sync.ts         envoi FIFO, backoff, reprise, statut par action (PENDING/SENT/REJECTED)
  features/missions/      liste du jour, détail, ordre de tournée
  features/scan/          caméra code-barres, validation du colis attendu
  features/pod/           signature, photo, OTP destinataire
  features/cod/           montant attendu vs encaissé
  location/tracking.ts    GPS en tâche de fond limité à la mission active
```

### Synchronisation

- Envoi **dans l'ordre de création**, une action à la fois ou par lot (`POST …/sync` avec liste) ; réponse par action.
- Réseau/5xx → backoff exponentiel (2 s → 5 min) ; 409/422 → action `REJECTED`, affichée au chauffeur avec le motif
  traduit et signalée au dispatcher ; 401 → refresh puis reprise ; jamais de suppression silencieuse.
- Photos/signatures : upload séparé via URL signée (RG-TR-62), puis action qui référence le document ; reprise possible.
- Pull : missions du jour + modifications (`since=<horodatage>`) au démarrage, au retour réseau et périodiquement ;
  notification push « mission modifiée/annulée » déclenche un pull.

## Données personnelles et sécurité

- Nom, téléphone, adresse du destinataire visibles **seulement pendant la mission** ; purgés localement après
  clôture (RG-TR-63).
- Base locale chiffrée (SQLCipher ou équivalent) ; jetons dans Keychain/Keystore (skill `api-client`).
- GPS **uniquement pendant une mission `IN_PROGRESS`**, fréquence configurable reçue du serveur, avec information
  visible du chauffeur (notification permanente Android) ; arrêt automatique à la fin (RG-TR-61).
- Verrouillage de l'app (biométrie/PIN) recommandé ; déconnexion à distance via révocation du refresh token.

## Parcours à respecter (extraits)

| Action | Règle |
|---|---|
| Scan collecte | le colis doit appartenir à la mission ; sinon alerte « colis inattendu », pas d'action envoyée |
| POD | signature ou OTP ou photo selon l'offre ; nom du réceptionnaire ; position et heure |
| Échec de livraison | motif normalisé obligatoire (absent, adresse erronée, refus…), preuve, statut `DELIVERY_FAILED` |
| COD | montant encaissé saisi, écart signalé ; jamais modifiable après envoi |
| Incident | type (panne, accident, dommage, retard), photo, alerte au responsable |

## Étapes

1. Lire `08_chauffeur.md` pour la fonctionnalité ; vérifier l'endpoint et sa clé d'idempotence (skill `api-contract`).
2. Modéliser l'action locale (type, payload, `idempotencyKey`, `occurredAt`) et l'ajouter à l'outbox locale.
3. Écran avec états : hors ligne (bandeau), en attente de synchro (compteur), rejeté (motif).
4. Tests : unitaires de la file (ordre, retry, rejet), test « mode avion » sur émulateur, rejeu double → effet unique côté serveur.
5. Traductions fr/ar/en, RTL (skill `i18n-rtl`).

## Checklist

- [ ] Chaque action terrain a `idempotencyKey` + `occurredAt` créés hors ligne.
- [ ] Aucune action perdue ou dupliquée après coupure réseau / fermeture de l'app.
- [ ] GPS arrêté hors mission active ; données destinataire purgées après la mission.
- [ ] Compatibilité avec les versions d'app déjà installées (contrat d'API rétrocompatible).
