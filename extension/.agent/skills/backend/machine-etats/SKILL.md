---
name: machine-etats
description: Implémenter une machine à états métier dans une entité logisphere (réservation, expédition, segment, mission, affectation, paiement, règlement, ticket) — transitions autorisées, 409 sinon, états finaux sans régression, horodatages, événements et audit. À utiliser dès qu'on ajoute ou modifie un statut ou une transition.
---

# Machines à états

Référence unique : `00_regles_transverses.md` §3 (diagrammes booking, shipment ; segment, mission, affectation,
paiement, règlement, ticket) + RG-TR-20 à 24. Toute transition non listée est refusée (**409 Conflict**).

## Règles

1. La transition est une **méthode métier de l'entité** (`booking.accept(now)`), jamais un `setStatus`.
2. La table des transitions est déclarée **une seule fois**, dans l'enum :
   ```java
   public enum BookingStatus {
       DRAFT, QUOTED, PENDING_PAYMENT, PENDING_ACCEPTANCE, CONFIRMED, REJECTED, CANCELLED;

       private static final Map<BookingStatus, Set<BookingStatus>> NEXT = Map.of(
           DRAFT, EnumSet.of(QUOTED),
           QUOTED, EnumSet.of(PENDING_PAYMENT, CANCELLED),
           PENDING_PAYMENT, EnumSet.of(PENDING_ACCEPTANCE, CANCELLED),
           PENDING_ACCEPTANCE, EnumSet.of(CONFIRMED, REJECTED, CANCELLED),
           CONFIRMED, EnumSet.of(CANCELLED),
           REJECTED, EnumSet.noneOf(BookingStatus.class),
           CANCELLED, EnumSet.noneOf(BookingStatus.class));

       public boolean canMoveTo(BookingStatus target) { return NEXT.get(this).contains(target); }
       public boolean isFinal() { return NEXT.get(this).isEmpty(); }
   }
   ```
3. Méthode d'entité : vérifier `canMoveTo` → sinon `InvalidStateTransitionException` (→ 409) ; vérifier les
   **gardes métier** (devis non expiré RG-TR-34, motif obligatoire pour un refus, POD valide pour `DELIVERED`…) →
   `DomainException` (→ 422) ; renseigner les horodatages (`confirmedAt`, `cancelledAt`) avec l'`Instant` fourni.
4. Le `CHECK (status IN (...))` SQL contient exactement les valeurs de l'enum.
5. **États finaux sans régression** (RG-TR-20) : pour `shipment`, un événement tardif (scan hors ligne rejoué) est
   enregistré dans `tracking_event` mais **ne change pas** un état `DELIVERED/RETURNED/LOST/CANCELLED`. Ce n'est pas
   une erreur pour le client mobile : répondre 200 « enregistré, sans effet sur le statut ».
6. Ordre des événements terrain par `occurred_at`, pas `received_at` (RG-TR-21) : n'appliquer une transition que si
   l'événement est plus récent que le dernier appliqué.
7. Agrégats : `shipment` = agrégat de ses colis (RG-TR-22) ; `LOST` réservé à ADMIN/DISPATCHER après incident ≥ 72 h (RG-TR-23).
8. La facturation n'est pas un statut de transport (RG-TR-24).
9. Chaque transition significative : événement de domaine (`BookingConfirmed`) + audit (RG-TR-60) + notification
   (tableau §8 des règles transverses).
10. Entité avec `@Version` : deux transitions concurrentes → une seule gagne (409 pour l'autre).

## Étapes

1. Recopier le diagramme de la spec dans un test paramétré : toutes les paires (de, vers) autorisées réussissent,
   **toutes les autres** lèvent `InvalidStateTransitionException`.
2. Implémenter l'enum + méthodes d'entité.
3. Vérifier/aligner le `CHECK` SQL (nouvelle migration si changement).
4. Service : une méthode par action utilisateur (`accept`, `reject`, `cancel`), contrôle de rôle, publication d'événement.
5. Endpoint d'action `POST /…/{id}/{action}` (skill `api-contract`).

## Checklist

- [ ] Test exhaustif de la matrice de transitions (cf. `BookingTest`, `ShipmentTest`, `MissionTest` existants).
- [ ] États finaux testés contre la régression (événement tardif).
- [ ] Gardes métier testées avec une `Clock`/`Instant` fixe.
- [ ] Enum Java = `CHECK` SQL = diagramme de la spec.
